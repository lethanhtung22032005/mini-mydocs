package com.minimydocs.study;

import com.minimydocs.common.Texts;
import com.minimydocs.study.FlashcardRepository.Deck;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Dữ liệu vào/ra của API ôn tập. */
public final class StudyDtos {
    static final int MAX_QUESTION = 500;
    static final int MAX_ANSWER = 2000;

    private StudyDtos() {}

    /** @param page trang nguồn, không bắt buộc */
    public record CardRequest(@NotBlank @Size(max = MAX_QUESTION) String question,
            @NotBlank @Size(max = MAX_ANSWER) String answer, @Min(1) Integer page) {
        public CardRequest {
            question = Texts.clean(question);
            answer = Texts.clean(answer);
        }
    }

    /** Thiếu cả hai là cả tài liệu. */
    public record PageRange(Integer pageFrom, Integer pageTo) {}

    /** @param reviews số lần đã chấm mà người dùng đang thấy; khác với hiện tại nghĩa là lượt này đã được chấm rồi */
    public record ReviewRequest(@NotNull Grade grade, @NotNull Integer reviews) {}

    /** @param next số ngày tới lần ôn sau ứng với từng mức chấm */
    public record CardResponse(long id, long documentId, String documentTitle, String question, String answer,
            Integer page, LocalDate dueOn, int reviews, Map<Grade, Integer> next) {
        static CardResponse of(Flashcard card) {
            var next = new EnumMap<Grade, Integer>(Grade.class);
            for (var grade : Grade.values()) next.put(grade, card.schedule().after(grade).intervalDays());
            var document = card.getDocument();
            return new CardResponse(card.getId(), document.getId(), document.getTitle(), card.getQuestion(),
                    card.getAnswer(), card.getPageNumber(), card.getDueOn(), card.getReviews(), next);
        }
    }

    /** @param skipped số câu bỏ qua vì đã có thẻ hoặc hết chỗ */
    public record AddedResponse(int added, int skipped) {}

    public record DayCount(LocalDate date, long count) {}

    /** @param upcoming 7 ngày kể từ hôm nay; thẻ quá hạn tính vào hôm nay */
    public record Overview(long due, long reviewedToday, int streak, List<DayCount> upcoming, List<Deck> decks) {}
}
