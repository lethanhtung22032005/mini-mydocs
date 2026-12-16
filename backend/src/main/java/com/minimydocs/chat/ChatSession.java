package com.minimydocs.chat;

import com.minimydocs.auth.User;
import com.minimydocs.common.AuditedEntity;
import com.minimydocs.document.Document;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "chat_sessions")
public class ChatSession extends AuditedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Document document;
    /** Null cho đến khi có câu hỏi đầu tiên (FR-CHAT-10). */
    private String title;
}
