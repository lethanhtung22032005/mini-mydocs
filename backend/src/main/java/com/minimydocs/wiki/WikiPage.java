package com.minimydocs.wiki;

import com.minimydocs.auth.User;
import com.minimydocs.common.AuditedEntity;
import com.minimydocs.document.Document;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "wiki_pages")
public class WikiPage extends AuditedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    /** null là trang mục lục. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Document document;
    private String slug;
    private String title;
    @Column(columnDefinition = "mediumtext")
    private String body;
    @Enumerated(EnumType.STRING)
    private WikiStatus status = WikiStatus.READY;
    private String errorCode;
    private String language;
    private String model;
    private String promptVersion;
    private Instant sourceProcessedAt;
    private Instant generatedAt;
}
