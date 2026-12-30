package com.minimydocs.document;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.minimydocs.auth.User;
import com.minimydocs.category.Category;
import com.minimydocs.common.AuditedEntity;
import com.minimydocs.tag.Tag;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
// Chỉ ghi cột đã đổi: sửa tên không được ghi đè trạng thái mà tác vụ nền vừa cập nhật
@DynamicUpdate
@Table(name = "documents")
public class Document extends AuditedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
    private String title;
    private boolean favorite;
    @ManyToMany
    @JoinTable(name = "document_tags", joinColumns = @JoinColumn(name = "document_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    @BatchSize(size = 100) // danh sách tài liệu: một truy vấn cho cả trang
    private Set<Tag> tags = new HashSet<>();
    private String originalName;
    private String storagePath;
    private long sizeBytes;
    @JdbcTypeCode(SqlTypes.CHAR)
    private String checksumSha256;
    private Integer pageCount;
    /** PDF scan, chữ do máy nhận dạng nên có thể sai. */
    private boolean ocr;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private DocumentStatus status = DocumentStatus.UPLOADED;
    private String errorCode;
    private String errorMessage;
    private Instant processingStartedAt;
    private Instant processedAt;
    private int reprocessCount;
    private Instant reprocessWindowStart;
}
