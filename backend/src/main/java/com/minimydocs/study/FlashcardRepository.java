package com.minimydocs.study;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FlashcardRepository extends JpaRepository<Flashcard, Long> {

    record Deck(long documentId, String title, long total, long due) {}

    Optional<Flashcard> findByIdAndUserId(long id, long userId);

    List<Flashcard> findByDocumentIdAndUserIdOrderByIdDesc(long documentId, long userId);

    /** Thẻ đến hạn, quá hạn lâu nhất trước; {@code documentId} null là mọi tài liệu. */
    @Query("""
            select c from Flashcard c join fetch c.document d
            where c.user.id = :userId and c.dueOn <= :today and (:documentId is null or d.id = :documentId)
            order by c.dueOn, c.id""")
    List<Flashcard> due(@Param("userId") long userId, @Param("documentId") Long documentId,
            @Param("today") LocalDate today, Limit limit);

    @Query("""
            select new com.minimydocs.study.FlashcardRepository$Deck(d.id, d.title, count(c),
                sum(case when c.dueOn <= :today then 1L else 0L end))
            from Flashcard c join c.document d where c.user.id = :userId
            group by d.id, d.title order by d.title, d.id""")
    List<Deck> decks(@Param("userId") long userId, @Param("today") LocalDate today);
}
