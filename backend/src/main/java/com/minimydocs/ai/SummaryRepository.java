package com.minimydocs.ai;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SummaryRepository extends JpaRepository<Summary, Long> {
    Optional<Summary> findByDocumentIdAndDocumentUserId(Long documentId, Long userId);
}
