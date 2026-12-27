package com.minimydocs.wiki;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Mọi truy vấn kèm userId; trang của người khác coi như không có (FR-WIKI-06). */
public interface WikiPageRepository extends JpaRepository<WikiPage, Long> {

    @EntityGraph(attributePaths = "document")
    List<WikiPage> findByUserIdOrderById(Long userId);

    @EntityGraph(attributePaths = "document")
    Optional<WikiPage> findByUserIdAndSlug(Long userId, String slug);

    Optional<WikiPage> findByUserIdAndDocumentId(Long userId, Long documentId);

    Optional<WikiPage> findByUserIdAndDocumentIsNull(Long userId);
}
