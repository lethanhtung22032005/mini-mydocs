package com.minimydocs.study;

import com.minimydocs.ai.AiQuota;
import com.minimydocs.ai.KeyPoint;
import com.minimydocs.ai.SummaryService;
import com.minimydocs.ai.SummaryStyle;
import com.minimydocs.auth.User;
import com.minimydocs.auth.UserRepository;
import com.minimydocs.common.ApiException;
import com.minimydocs.common.ErrorCode;
import com.minimydocs.common.OwnershipService;
import com.minimydocs.common.Texts;
import com.minimydocs.document.Document;
import com.minimydocs.study.FlashcardRepository.Deck;
import com.minimydocs.study.StudyDtos.AddedResponse;
import com.minimydocs.study.StudyDtos.CardRequest;
import com.minimydocs.study.StudyDtos.CardResponse;
import com.minimydocs.study.StudyDtos.DayCount;
import com.minimydocs.study.StudyDtos.Overview;
import com.minimydocs.study.StudyDtos.PageRange;
import com.minimydocs.study.StudyDtos.ReviewRequest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Thẻ ôn tập lặp lại ngắt quãng (FR-STU). Thao tác ghi khóa dòng người dùng trước, như mọi nơi khác. */
@Service
public class StudyService {
    static final int MAX_CARDS_PER_DOCUMENT = 300;
    private static final int QUEUE_SIZE = 30;
    /** Số câu đã có gửi kèm để Gemini không hỏi lại. */
    private static final int MAX_AVOIDED = 100;
    /** Danh sách trên đi kèm mọi lời gọi của tài liệu dài, nên giữ ngắn. */
    private static final int MAX_AVOIDED_CHARS = 8000;
    private static final int FORECAST_DAYS = 7;

    private final FlashcardRepository cards;
    private final OwnershipService ownership;
    private final UserRepository users;
    private final SummaryService summaries;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    StudyService(FlashcardRepository cards, OwnershipService ownership, UserRepository users,
            SummaryService summaries, JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.cards = cards;
        this.ownership = ownership;
        this.users = users;
        this.summaries = summaries;
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public Overview overview(long userId) {
        var today = today();
        var decks = cards.decks(userId, today);
        var counts = new HashMap<LocalDate, Long>();
        jdbc.query("""
                select greatest(due_on, ?) as day, count(*) as n from flashcards
                where user_id = ? and due_on < ? group by day""",
                row -> {
                    counts.put(row.getObject("day", LocalDate.class), row.getLong("n"));
                }, today, userId, today.plusDays(FORECAST_DAYS));
        var upcoming = today.datesUntil(today.plusDays(FORECAST_DAYS))
                .map(day -> new DayCount(day, counts.getOrDefault(day, 0L))).toList();
        // cũ hơn một năm thì chuỗi ngày vẫn hiện 366, đủ dùng
        var studied = new HashMap<LocalDate, Long>();
        jdbc.query("select study_date, reviews from study_days where user_id = ? and study_date >= ?",
                row -> {
                    studied.put(row.getObject("study_date", LocalDate.class), row.getLong("reviews"));
                }, userId, today.minusDays(365));
        return new Overview(decks.stream().mapToLong(Deck::due).sum(), studied.getOrDefault(today, 0L),
                streak(studied.keySet(), today), upcoming, decks);
    }

    /** Số ngày học liên tiếp; hôm nay chưa học thì chuỗi tính tới hôm qua vẫn còn. */
    static int streak(Set<LocalDate> days, LocalDate today) {
        var day = days.contains(today) ? today : today.minusDays(1);
        int count = 0;
        for (; days.contains(day); day = day.minusDays(1)) count++;
        return count;
    }

    @Transactional(readOnly = true)
    public List<CardResponse> queue(long userId, Long documentId) {
        if (documentId != null) ownership.document(documentId, userId);
        return cards.due(userId, documentId, today(), Limit.of(QUEUE_SIZE)).stream().map(CardResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public List<CardResponse> list(long userId, long documentId) {
        ownership.document(documentId, userId);
        return cards.findByDocumentIdAndUserIdOrderByIdDesc(documentId, userId).stream().map(CardResponse::of).toList();
    }

    @Transactional
    public CardResponse create(long userId, long documentId, CardRequest request) {
        var owner = lockOwner(userId);
        var document = ownership.document(documentId, userId);
        checkPage(document, request.page());
        var existing = cards.findByDocumentIdAndUserIdOrderByIdDesc(documentId, userId);
        if (existing.size() >= MAX_CARDS_PER_DOCUMENT) throw new ApiException(ErrorCode.CARD_LIMIT_REACHED);
        return CardResponse.of(cards.saveAndFlush(
                card(owner, document, request.question(), request.answer(), request.page())));
    }

    /** Sửa nội dung, giữ nguyên lịch ôn. */
    @Transactional
    public CardResponse update(long userId, long id, CardRequest request) {
        lockOwner(userId);
        var card = own(id, userId);
        checkPage(card.getDocument(), request.page());
        card.setQuestion(request.question());
        card.setAnswer(request.answer());
        card.setPageNumber(request.page());
        return CardResponse.of(cards.saveAndFlush(card));
    }

    @Transactional
    public void delete(long userId, long id) {
        lockOwner(userId);
        cards.delete(own(id, userId));
    }

    /** Nhờ Gemini đặt câu hỏi mới; tính vào lượt tóm tắt trong ngày. Gọi Gemini ngoài giao dịch. */
    public AddedResponse generate(long userId, long documentId, PageRange range) {
        ownership.document(documentId, userId);
        var existing = cards.findByDocumentIdAndUserIdOrderByIdDesc(documentId, userId);
        // đầy rồi thì báo trước khi tốn một lượt AI
        if (existing.size() >= MAX_CARDS_PER_DOCUMENT) throw new ApiException(ErrorCode.CARD_LIMIT_REACHED);
        var avoid = avoided(existing);
        var quiz = summaries.generate(userId, documentId, quizOptions(range), avoid);
        return addAll(userId, documentId, quiz.result().keyPoints());
    }

    static List<String> avoided(List<Flashcard> newestFirst) {
        var questions = new ArrayList<String>();
        int left = MAX_AVOIDED_CHARS;
        for (var card : newestFirst) {
            left -= card.getQuestion().length();
            if (left < 0 || questions.size() == MAX_AVOIDED) break;
            questions.add(card.getQuestion());
        }
        return questions;
    }

    /** Biến bản "Câu hỏi ôn tập" đã lưu thành thẻ, không gọi Gemini. */
    public AddedResponse fromQuiz(long userId, long documentId, PageRange range) {
        return addAll(userId, documentId, summaries.show(userId, documentId, quizOptions(range)).keyPoints());
    }

    private AddedResponse addAll(long userId, long documentId, List<KeyPoint> questions) {
        return transaction.execute(status -> {
            var owner = lockOwner(userId);
            var document = ownership.document(documentId, userId); // có thể đã bị xóa trong lúc chờ Gemini
            var existing = cards.findByDocumentIdAndUserIdOrderByIdDesc(documentId, userId);
            var known = existing.stream().map(c -> key(c.getQuestion())).collect(Collectors.toCollection(HashSet::new));
            int room = MAX_CARDS_PER_DOCUMENT - existing.size();
            if (room <= 0) throw new ApiException(ErrorCode.CARD_LIMIT_REACHED);
            int added = 0;
            for (var item : questions) {
                var question = fit(item.point(), StudyDtos.MAX_QUESTION);
                var answer = fit(item.answer(), StudyDtos.MAX_ANSWER);
                if (added >= room || question.isEmpty() || answer.isEmpty() || !known.add(key(question))) continue;
                cards.save(card(owner, document, question, answer,
                        item.pages().isEmpty() ? null : item.pages().getFirst()));
                added++;
            }
            return new AddedResponse(added, questions.size() - added);
        });
    }

    @Transactional
    public CardResponse review(long userId, long id, ReviewRequest request) {
        lockOwner(userId);
        var card = own(id, userId);
        // bấm đúp hoặc tab khác đã chấm lượt này: trả trạng thái hiện tại, không chấm chồng
        if (card.getReviews() != request.reviews()) return CardResponse.of(card);
        var today = today();
        var next = card.schedule().after(request.grade());
        card.setEase(next.ease());
        card.setIntervalDays(next.intervalDays());
        card.setDueOn(today.plusDays(next.intervalDays()));
        card.setReviews(card.getReviews() + 1);
        cards.saveAndFlush(card);
        jdbc.update("""
                insert into study_days (user_id, study_date, reviews) values (?, ?, 1)
                on duplicate key update reviews = reviews + 1""", userId, today);
        return CardResponse.of(card);
    }

    private static Flashcard card(User owner, Document document, String question, String answer, Integer page) {
        var card = new Flashcard();
        card.setUser(owner);
        card.setDocument(document);
        card.setQuestion(question);
        card.setAnswer(answer);
        card.setPageNumber(page);
        card.setDueOn(today());
        return card;
    }

    private static SummaryService.Options quizOptions(PageRange range) {
        return new SummaryService.Options(SummaryStyle.QUIZ, range == null ? null : range.pageFrom(),
                range == null ? null : range.pageTo());
    }

    /** Hai câu chỉ khác hoa thường, khoảng trắng là một. */
    private static String key(String question) {
        return question.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    /** Câu của mô hình dài quá cột thì cắt, không xé đôi ký tự ngoài BMP. */
    private static String fit(String text, int max) {
        var clean = text == null ? "" : Texts.clean(text);
        if (clean.length() <= max) return clean;
        int end = max - 1;
        if (Character.isHighSurrogate(clean.charAt(end - 1))) end--;
        return clean.substring(0, end) + "…";
    }

    private static void checkPage(Document document, Integer page) {
        int last = document.getPageCount() == null ? 0 : document.getPageCount();
        if (page != null && page > last) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("page", "Số trang phải nằm trong 1–" + last));
        }
    }

    private Flashcard own(long id, long userId) {
        return cards.findByIdAndUserId(id, userId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    }

    private User lockOwner(long userId) {
        return users.findByIdForUpdate(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }

    private static LocalDate today() {
        return AiQuota.today(Instant.now());
    }
}
