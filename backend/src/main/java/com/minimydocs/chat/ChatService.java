package com.minimydocs.chat;

import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.AnswerGenerator;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.rag.Match;
import com.minimydocs.rag.RetrievalService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class ChatService {
    private static final int HISTORY_MESSAGES = 6;
    private static final int EXCERPT_CHARS = 300;
    private static final int TITLE_CHARS = 100;
    /** Ký hiệu nguồn: [1], và cả dạng gộp [1, 2] hay [1-3] mà mô hình thỉnh thoảng viết. */
    private static final Pattern MARKER = Pattern
            .compile(" ?\\[\\s*(\\d{1,3}(?:\\s*[,;\\-–]\\s*\\d{1,3})*)\\s*]");
    private static final Pattern MARKER_PART = Pattern.compile("(\\d+)(?:\\s*[\\-–]\\s*(\\d+))?");
    private final OwnershipService ownership;
    private final UserRepository users;
    private final ChatSessionRepository sessions;
    private final MessageCitationRepository citations;
    private final ChatMessageRepository messages;
    private final RetrievalService retrieval;
    private final AnswerGenerator generator;
    private final TransactionTemplate transaction;

    private record Context(long documentId, String language, List<AnswerGenerator.Turn> history) {}

    /** Phiên mặc định của tài liệu (tạo nếu chưa có) kèm lịch sử. */
    @Transactional
    public ChatDtos.ChatResponse open(long userId, long documentId) {
        // khóa người dùng: hai tab mở cùng lúc không tạo hai phiên
        var user = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var document = requireReady(userId, documentId);
        var session = sessions.findFirstByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(documentId, userId)
                .orElseGet(() -> newSession(user, document));
        return new ChatDtos.ChatResponse(session.getId(), history(session.getId(), userId));
    }

    /** Phiên mới (FR-CHAT-10); đang có phiên chưa hỏi gì thì dùng lại, không tạo thêm phiên rỗng. */
    @Transactional
    public ChatDtos.ChatResponse create(long userId, long documentId) {
        var user = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var document = requireReady(userId, documentId);
        var session = sessions.findUnused(documentId, userId, Limit.of(1)).stream()
                .findFirst()
                .orElseGet(() -> newSession(user, document));
        sessions.touch(session.getId(), Instant.now()); // mở lại tài liệu thì vào đúng phiên này
        return new ChatDtos.ChatResponse(session.getId(), history(session.getId(), userId));
    }

    /** @param documentId null là mọi phiên của người dùng */
    @Transactional(readOnly = true)
    public List<ChatDtos.SessionInfo> list(long userId, Long documentId) {
        if (documentId != null) ownership.document(documentId, userId);
        var found = documentId == null ? sessions.findByUserIdOrderByUpdatedAtDescIdDesc(userId)
                : sessions.findByDocumentIdAndUserIdOrderByUpdatedAtDescIdDesc(documentId, userId);
        return found.stream().map(ChatDtos.SessionInfo::of).toList();
    }

    @Transactional(readOnly = true)
    public ChatDtos.ChatResponse get(long userId, long sessionId) {
        return new ChatDtos.ChatResponse(sessionId, history(sessionId, userId));
    }

    @Transactional
    public ChatDtos.SessionInfo rename(long userId, long sessionId, String title) {
        users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        ownership.chatSession(sessionId, userId);
        var line = oneLine(title);
        // đếm theo ký tự nhìn thấy (một emoji là một), giống tên tự đặt
        if (title.codePointCount(0, title.length()) > TITLE_CHARS) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("title", "Tối đa 100 ký tự"));
        }
        sessions.rename(sessionId, line);
        return ChatDtos.SessionInfo.of(ownership.chatSession(sessionId, userId));
    }

    /** Tin nhắn và nguồn xóa theo khóa ngoại. */
    @Transactional
    public void delete(long userId, long sessionId) {
        users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        sessions.delete(ownership.chatSession(sessionId, userId));
    }

    private ChatSession newSession(User user, Document document) {
        var created = new ChatSession();
        created.setUser(user);
        created.setDocument(document);
        return sessions.save(created);
    }

    /**
     * Truy xuất → Gemini → lưu cả câu hỏi và câu trả lời kèm nguồn. Gọi AI ngoài giao dịch; lỗi AI thì không lưu gì.
     * Không có đoạn đạt ngưỡng thì không gọi Gemini (FR-CHAT-06).
     */
    public ChatDtos.Message ask(long userId, long sessionId, String question) {
        var context = transaction.execute(status -> context(userId, sessionId));
        return reply(userId, sessionId, question, context,
                texts -> generator.answer(question, texts, context.history(), context.language()), () -> false);
    }

    /**
     * Như {@link #ask} nhưng trả lời dần (FR-CHAT-09). Kiểm tra quyền và trạng thái ngay; việc còn lại nằm trong
     * {@code Supplier} để người gọi chạy ở luồng khác. {@code onDelta} ném lỗi hoặc {@code cancelled} trả true
     * (người dùng đã dừng) thì ném {@link CancellationException} hay chính lỗi đó, và không lưu gì.
     */
    public Supplier<ChatDtos.Message> askStream(long userId, long sessionId, String question,
            Consumer<String> onDelta, BooleanSupplier cancelled) {
        var context = transaction.execute(status -> context(userId, sessionId));
        return () -> reply(userId, sessionId, question, context, texts -> {
            stopIfCancelled(cancelled);
            return generator.stream(question, texts, context.history(), context.language(), onDelta);
        }, cancelled);
    }

    private ChatDtos.Message reply(long userId, long sessionId, String question, Context context,
            Function<List<String>, AnswerGenerator.Answer> generate, BooleanSupplier cancelled) {
        List<Match> matches;
        AnswerGenerator.Answer answer = null;
        try {
            matches = retrieval.retrieve(userId, context.documentId(), question);
            if (!matches.isEmpty()) {
                var texts = matches.stream().map(Match::content).toList();
                answer = AiUsage.in(userId, context.documentId(), () -> generate.apply(texts));
            }
        } catch (AiUnavailableException e) {
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        var sources = answer == null || answer.notFound() ? List.<Integer>of() : validSources(answer, matches.size());
        var text = sources.isEmpty() ? notFoundText(context.language()) : withoutUnknownMarkers(answer.answer(), sources);
        var found = matches;
        stopIfCancelled(cancelled);
        return transaction.execute(status -> save(userId, sessionId, question, text, sources, found));
    }

    private static void stopIfCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) throw new CancellationException("Người dùng đã dừng");
    }

    private Context context(long userId, long sessionId) {
        long documentId = ownership.chatSession(sessionId, userId).getDocument().getId();
        requireReady(userId, documentId);
        var language = users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)).getAiLanguage();
        var all = ownership.messages(sessionId, userId);
        var history = all.subList(Math.max(0, all.size() - HISTORY_MESSAGES), all.size()).stream()
                .map(m -> new AnswerGenerator.Turn(m.getRole() == MessageRole.USER, m.getContent()))
                .toList();
        return new Context(documentId, language, history);
    }

    /** Số nguồn mô hình nêu (trong danh sách hoặc trong câu trả lời) và thật sự có trong ngữ cảnh (AIR-04). */
    private static List<Integer> validSources(AnswerGenerator.Answer answer, int contexts) {
        var inText = MARKER.matcher(answer.answer()).results().flatMap(r -> numbers(r.group(1)));
        return Stream.concat(answer.usedSources().stream(), inText)
                .filter(n -> n >= 1 && n <= contexts)
                .distinct().sorted().toList();
    }

    private static String withoutUnknownMarkers(String text, List<Integer> sources) {
        return MARKER.matcher(text).replaceAll(r -> {
            var kept = numbers(r.group(1)).filter(sources::contains).distinct()
                    .map(n -> "[" + n + "]").collect(Collectors.joining());
            return kept.isEmpty() || !r.group().startsWith(" ") ? kept : " " + kept;
        });
    }

    private static Stream<Integer> numbers(String group) {
        return MARKER_PART.matcher(group).results().flatMap(r -> {
            int from = Integer.parseInt(r.group(1));
            int to = r.group(2) == null ? from : Integer.parseInt(r.group(2));
            return IntStream.rangeClosed(from, to).boxed();
        });
    }

    private static String notFoundText(String language) {
        return "en".equals(language) ? "This information was not found in the document."
                : "Không tìm thấy thông tin này trong tài liệu.";
    }

    private ChatDtos.Message save(long userId, long sessionId, String question, String text, List<Integer> sources,
            List<Match> matches) {
        users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var session = ownership.chatSession(sessionId, userId); // tài liệu có thể đã bị xóa trong lúc chờ Gemini
        if (session.getTitle() == null) session.setTitle(oneLine(question));
        sessions.touch(sessionId, Instant.now());
        message(session, MessageRole.USER, question, false);
        var reply = message(session, MessageRole.ASSISTANT, text, sources.isEmpty());
        var saved = sources.stream().map(n -> {
            var match = matches.get(n - 1);
            var citation = new MessageCitation();
            citation.setMessage(reply);
            citation.setSourceNo(n);
            citation.setDocument(session.getDocument());
            citation.setPageNumber(match.pageNumber());
            citation.setExcerpt(excerpt(match.content()));
            citation.setScore(match.score());
            return ChatDtos.Citation.of(citations.save(citation));
        }).toList();
        return ChatDtos.Message.of(reply, saved);
    }

    private ChatMessage message(ChatSession session, MessageRole role, String content, boolean notFound) {
        var message = new ChatMessage();
        message.setSession(session);
        message.setRole(role);
        message.setContent(content);
        message.setNotFound(notFound);
        return messages.save(message);
    }

    /** Tên phiên: một dòng, tối đa 100 ký tự. */
    private static String oneLine(String text) {
        var line = text.replaceAll("\\s+", " ").strip();
        return line.codePointCount(0, line.length()) <= TITLE_CHARS ? line
                : line.substring(0, line.offsetByCodePoints(0, TITLE_CHARS));
    }

    /** 300 ký tự đầu, không xé cặp surrogate. */
    private static String excerpt(String content) {
        return content.codePointCount(0, content.length()) <= EXCERPT_CHARS ? content
                : content.substring(0, content.offsetByCodePoints(0, EXCERPT_CHARS));
    }

    private Document requireReady(long userId, long documentId) {
        var document = ownership.document(documentId, userId);
        if (document.getStatus() != DocumentStatus.READY) {
            throw new ApiException(ErrorCode.DOCUMENT_NOT_READY);
        }
        return document;
    }

    private List<ChatDtos.Message> history(long sessionId, long userId) {
        var messages = ownership.messages(sessionId, userId);
        var sources = citations
                .findByMessageIdInAndMessageSessionUserIdOrderBySourceNo(
                        messages.stream().map(ChatMessage::getId).toList(), userId)
                .stream()
                .collect(Collectors.groupingBy(c -> c.getMessage().getId(),
                        Collectors.mapping(ChatDtos.Citation::of, Collectors.toList())));
        return messages.stream()
                .map(m -> ChatDtos.Message.of(m, sources.getOrDefault(m.getId(), List.of())))
                .toList();
    }
}
