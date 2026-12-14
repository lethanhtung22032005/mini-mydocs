package com.minimydocs.chat;

import com.minimydocs.common.BaseEntity;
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
@Table(name = "message_citations")
public class MessageCitation extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ChatMessage message;
    private int sourceNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Document document;
    private int pageNumber;
    private String excerpt;
    private double score;
}
