package com.minimydocs.document;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface DocumentRepository extends JpaRepository<Document, Long>, JpaSpecificationExecutor<Document> {
    Optional<Document> findByIdAndUserId(Long id, Long userId);

    Optional<Document> findFirstByUserIdAndChecksumSha256(Long userId, String checksumSha256);

    @Query("select coalesce(sum(d.sizeBytes), 0) from Document d where d.user.id = :userId")
    long tongDungLuong(Long userId);
}
