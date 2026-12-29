package com.minimydocs.chat;

import com.minimydocs.ai.AiLanguage;
import com.minimydocs.ai.AiOperation;
import com.minimydocs.ai.AiQuota;
import com.minimydocs.ai.AiUnavailableException;
import com.minimydocs.ai.AiUsage;
import com.minimydocs.ai.AnswerGenerator;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.document.Document;
import com.minimydocs.document.DocumentRepository;
import com.minimydocs.document.DocumentStatus;
import com.minimydocs.rag.Excerpts;
import com.minimydocs.rag.Match;
import com.minimydocs.rag.RetrievalService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    /** Ký hiệu nguồn có thể đứng sau dấu chấm ("... 30 ngày. [1]") nên không cắt trước dấu ngoặc. */
    private static final Pattern SENTENCES = Pattern.compile("(?<=[.!?…\\]])\\s++(?!\\[)|(?<!\\n)\\n++(?!\\s*\\[)");
    /** Câu tiếng Nhật, Trung (không có dấu cách theo sau), gồm cả dấu đóng và các ký hiệu nguồn đi kèm: "。」[1][2]". */
    private static final Pattern CJK_END = Pattern
            .compile("[。！？][」』）】)”\"*_]*+(?:\\s*+\\[[^\\]]{1,9}])*+");
    private static final int TITLE_CHARS = 100;
    /** Ký hiệu nguồn: [1], và cả dạng gộp [1, 2] hay [1-3], dấu toàn góc kiểu Nhật 【1】, ［1、2］. */
    private static final Pattern MARKER = Pattern
            .compile(" ?[\\[［【]\\s*(\\p{Nd}{1,3}(?:\\s*[,;、，；・\\-–〜～]\\s*\\p{Nd}{1,3}){0,50})\\s*[\\]］】]");
    private static final Pattern MARKER_PART = Pattern.compile("(\\p{Nd}+)(?:\\s*[\\-–〜～]\\s*(\\p{Nd}+))?");
    private final OwnershipService ownership;
    private final UserRepository users;
    private final ChatSessionRepository sessions;
    private final MessageCitationRepository citations;
    private final ChatMessageRepository messages;
    private final RetrievalService retrieval;
    private final AnswerGenerator generator;
    private final TransactionTemplate transaction;
    private final DocumentRepository documents;
    private final AiQuota quota;

    private static final int MAX_DOCUMENTS = 20;

    /**
     * @param documentId tài liệu của phiên một tài liệu, null nếu phiên nhiều tài liệu, danh mục hoặc thư viện
     * @param library phiên "Toàn bộ thư viện": truy xuất trên mọi tài liệu READY, bỏ qua {@code documentIds}
     */
    private record Context(Long documentId, List<Long> documentIds, boolean library, String language,
            List<AnswerGenerator.Turn> history) {}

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

    @Transactional
    public ChatDtos.ChatResponse createScoped(long userId, ChatDtos.ScopeRequest request) {
        var ids = request.documentIds();
        boolean library = Boolean.TRUE.equals(request.library());
        long chosen = Stream.of(ids != null, request.categoryId() != null, request.library() != null)
                .filter(b -> b).count();
        if (chosen != 1 || request.library() != null && !library) {
            throw invalidScope("Chọn danh sách tài liệu, một danh mục hoặc toàn bộ thư viện");
        }
        if (ids != null && (ids.isEmpty() || ids.size() > MAX_DOCUMENTS || ids.stream().anyMatch(Objects::isNull))) {
            throw invalidScope("Chọn từ 1 đến " + MAX_DOCUMENTS + " tài liệu");
        }
        var user = users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        var session = new ChatSession();
        session.setUser(user);
        if (library) {
            if (documents.countByUserIdAndStatus(userId, DocumentStatus.READY) == 0) {
                throw new ApiException(ErrorCode.SCOPE_EMPTY);
            }
            session.setScope(ChatScope.LIBRARY);
        } else if (ids != null) {
            session.setScope(ChatScope.MULTI);
            ids.stream().distinct().forEach(id -> session.getDocuments().add(requireReady(userId, id)));
        } else {
            session.setScope(ChatScope.CATEGORY);
            session.setCategory(ownership.category(request.categoryId(), userId));
        }
        return new ChatDtos.ChatResponse(sessions.save(session).getId(), List.of());
    }

    private static ApiException invalidScope(String message) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("documentIds", message));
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
        var ticket = quota.reserve(userId, AiOperation.CHAT);
        return reply(userId, sessionId, question, context, ticket,
                texts -> generator.answer(question, texts, context.history(), context.language()), () -> false);
    }

    /**
     * Như {@link #ask} nhưng trả lời dần (FR-CHAT-09). Kiểm tra quyền, trạng thái và trừ hạn mức ngay; việc còn lại nằm trong
     * {@code Supplier} để người gọi chạy ở luồng khác. {@code onDelta} ném lỗi hoặc {@code cancelled} trả true
     * (người dùng đã dừng) thì ném {@link CancellationException} hay chính lỗi đó, và không lưu gì.
     */
    public Supplier<ChatDtos.Message> askStream(long userId, long sessionId, String question,
            Consumer<String> onDelta, BooleanSupplier cancelled) {
        var context = transaction.execute(status -> context(userId, sessionId));
        var ticket = quota.reserve(userId, AiOperation.CHAT);
        return () -> reply(userId, sessionId, question, context, ticket, texts -> {
            stopIfCancelled(cancelled);
            return generator.stream(question, texts, context.history(), context.language(), onDelta);
        }, cancelled);
    }

    private ChatDtos.Message reply(long userId, long sessionId, String question, Context context,
            AiQuota.Ticket ticket, Function<List<String>, AnswerGenerator.Answer> generate, BooleanSupplier cancelled) {
        List<Match> matches;
        AnswerGenerator.Answer answer = null;
        try {
            matches = context.documentId() != null
                    ? retrieval.retrieve(userId, context.documentId().longValue(), question)
                    : context.library() ? retrieval.retrieveLibrary(userId, question)
                    : retrieval.retrieve(userId, context.documentIds(), question);
        } catch (RuntimeException e) { // chưa hỏi Gemini: tài liệu vừa bị xóa, lỗi CSDL hay AI bận đều không mất lượt
            quota.refund(ticket);
            throw e instanceof AiUnavailableException ? new ApiException(ErrorCode.AI_UNAVAILABLE) : e;
        }
        try {
            if (!matches.isEmpty()) {
                var texts = matches.stream().map(Match::content).toList();
                answer = AiUsage.in(userId, context.documentId(), () -> generate.apply(texts));
            }
        } catch (AiUnavailableException e) {
            quota.refund(ticket);
            throw new ApiException(ErrorCode.AI_UNAVAILABLE);
        }
        var sources = answer == null || answer.notFound() ? List.<Integer>of() : validSources(answer, matches.size());
        var text = sources.isEmpty() ? notFoundText(context.language(), context.library()) : withoutUnknownMarkers(answer.answer(), sources);
        var found = matches;
        stopIfCancelled(cancelled);
        return transaction.execute(status -> save(userId, sessionId, question, text, sources, found));
    }

    private static void stopIfCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean()) throw new CancellationException("Người dùng đã dừng");
    }

    private Context context(long userId, long sessionId) {
        var session = ownership.chatSession(sessionId, userId);
        Long documentId = null;
        List<Long> documentIds = List.of();
        boolean library = session.getScope() == ChatScope.LIBRARY;
        if (session.getScope() == ChatScope.DOCUMENT) {
            documentId = session.getDocument().getId();
            requireReady(userId, documentId);
        } else if (library) {
            if (documents.countByUserIdAndStatus(userId, DocumentStatus.READY) == 0) {
                throw new ApiException(ErrorCode.SCOPE_EMPTY);
            }
        } else {
            documentIds = readyInScope(userId, session);
            if (documentIds.isEmpty()) throw new ApiException(ErrorCode.SCOPE_EMPTY);
        }
        var language = users.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)).getAiLanguage();
        var all = ownership.messages(sessionId, userId);
        var history = all.subList(Math.max(0, all.size() - HISTORY_MESSAGES), all.size()).stream()
                .map(m -> new AnswerGenerator.Turn(m.getRole() == MessageRole.USER, m.getContent()))
                .toList();
        return new Context(documentId, documentIds, library, language, history);
    }

    /** Tài liệu sẵn sàng trong phạm vi tại thời điểm hỏi. */
    private List<Long> readyInScope(long userId, ChatSession session) {
        if (session.getScope() == ChatScope.MULTI) {
            return session.getDocuments().stream()
                    .filter(d -> d.getStatus() == DocumentStatus.READY)
                    .map(Document::getId)
                    .sorted()
                    .toList();
        }
        if (session.getCategory() == null) return List.of();
        return documents
                .findByCategoryIdAndUserIdAndStatusOrderById(session.getCategory().getId(), userId,
                        DocumentStatus.READY)
                .stream()
                .map(Document::getId)
                .toList();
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

    private static String notFoundText(String language, boolean library) {
        return switch (AiLanguage.of(language)) {
            case VI -> library ? "Không tìm thấy thông tin này trong thư viện."
                    : "Không tìm thấy thông tin này trong tài liệu.";
            case EN -> library ? "This information was not found in your library."
                    : "This information was not found in the document.";
            case JA -> library ? "ライブラリ内にこの情報は見つかりませんでした。"
                    : "ドキュメント内にこの情報は見つかりませんでした。";
        };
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
            // tài liệu được trích có thể vừa bị xóa trong lúc chờ Gemini: 404 thay vì lỗi khóa ngoại
            citation.setDocument(ownership.document(match.documentId(), userId));
            citation.setPageNumber(match.pageNumber());
            citation.setExcerpt(excerpt(match, question, text, n));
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

    /** Phần đoạn khớp nhất với câu hỏi và những câu trả lời mang ký hiệu [n]. Chữ luôn lấy từ CSDL. */
    private static String excerpt(Match match, String question, String answer, int sourceNo) {
        var cited = SENTENCES.splitAsStream(CJK_END.matcher(answer).replaceAll("$0\n")).filter(s -> s.contains("[" + sourceNo + "]"))
                .collect(Collectors.joining(" "));
        var withoutMarkers = MARKER.matcher(cited).replaceAll(" "); // số 1 trong [1] không phải từ cần tìm
        return Excerpts.best(match.content(), question, withoutMarkers, EXCERPT_CHARS);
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
