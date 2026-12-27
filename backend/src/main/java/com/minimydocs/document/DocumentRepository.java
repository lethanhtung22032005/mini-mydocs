package com.minimydocs.document;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DocumentRepository extends JpaRepository<Document, Long>, JpaSpecificationExecutor<Document> {
    Optional<Document> findByIdAndUserId(Long id, Long userId);

    Optional<Document> findFirstByUserIdAndChecksumSha256(Long userId, String checksumSha256);

    /** Mỗi dòng: [categoryId, số tài liệu] của các danh mục có tài liệu. */
    @Query("select d.category.id, count(d) from Document d "
            + "where d.user.id = :userId and d.category is not null group by d.category.id")
    List<Object[]> countByCategory(Long userId);

    List<Document> findByUserIdAndStatusOrderById(Long userId, DocumentStatus status);

    List<Document> findByCategoryIdAndUserIdAndStatusOrderById(Long categoryId, Long userId, DocumentStatus status);

    long countByUserIdAndCategoryIsNull(Long userId);

    long countByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, DocumentStatus status);

    @Query("select coalesce(sum(d.sizeBytes), 0) from Document d where d.user.id = :userId")
    long tongDungLuong(Long userId);

    // Các truy vấn dưới đây cho tác vụ xử lý nền (không gắn với request của người dùng nào)

    @Query("select d.user.id from Document d where d.id = :id")
    Optional<Long> findOwnerId(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Document d where d.id = :id")
    Optional<Document> lockById(Long id);

    @Query("select d.id from Document d where d.status = :status")
    List<Long> findIdsByStatus(DocumentStatus status);

    @Query("select d.id from Document d where d.status = com.minimydocs.document.DocumentStatus.PROCESSING "
            + "and (d.processingStartedAt is null or d.processingStartedAt < :before)")
    List<Long> findStaleProcessing(Instant before);

    /** UPLOADED → PROCESSING; trả 0 nếu tài liệu đã bị xóa hoặc người khác nhận rồi. */
    @Transactional
    @Modifying
    @Query("update Document d set d.status = com.minimydocs.document.DocumentStatus.PROCESSING, "
            + "d.processingStartedAt = :now, d.updatedAt = :now "
            + "where d.id = :id and d.status = com.minimydocs.document.DocumentStatus.UPLOADED")
    int claim(Long id, Instant now);

    /** Tiêu đề các tài liệu của người dùng, theo id. */
    @Query("select d.id, d.title from Document d where d.user.id = :userId and d.id in :ids")
    List<Object[]> findTitles(Long userId, java.util.Collection<Long> ids);
}
