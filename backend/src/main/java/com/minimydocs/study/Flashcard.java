package com.minimydocs.study;

import com.minimydocs.auth.User;
import com.minimydocs.common.CreatedEntity;
import com.minimydocs.document.Document;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/** Thẻ ôn tập: một câu hỏi và đáp án lấy từ một tài liệu, kèm lịch ôn. */
@Getter
@Setter
@Entity
@Table(name = "flashcards")
public class Flashcard extends CreatedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Document document;
    private String question;
    private String answer;
    private Integer pageNumber;
    private int ease = Schedule.NEW.ease();
    private int intervalDays = Schedule.NEW.intervalDays();
    /** Số lần đã chấm, cũng là số phiên bản để không chấm một lượt hai lần. */
    private int reviews;
    private LocalDate dueOn;

    Schedule schedule() {
        return new Schedule(ease, intervalDays);
    }
}
