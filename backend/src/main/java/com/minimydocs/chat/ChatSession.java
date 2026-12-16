package com.minimydocs.chat;

import com.minimydocs.auth.User;
import com.minimydocs.category.Category;
import com.minimydocs.common.AuditedEntity;
import com.minimydocs.document.Document;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "chat_sessions")
public class ChatSession extends AuditedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private ChatScope scope = ChatScope.DOCUMENT;
    /** Chỉ có ở phạm vi một tài liệu. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Document document;
    /** Chỉ có ở phạm vi danh mục; null nếu danh mục đã bị xóa. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Category category;
    /** Chỉ có ở phạm vi nhiều tài liệu. */
    @ManyToMany
    @JoinTable(name = "chat_session_documents", joinColumns = @JoinColumn(name = "session_id"),
            inverseJoinColumns = @JoinColumn(name = "document_id"))
    @BatchSize(size = 50)
    private Set<Document> documents = new HashSet<>();
    /** Null cho đến khi có câu hỏi đầu tiên (FR-CHAT-10). */
    private String title;
}
