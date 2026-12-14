package com.minimydocs.document;

import com.minimydocs.common.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "document_chunks")
public class DocumentChunk extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Document document;
    private int pageNumber;
    private int chunkIndex;
    @Column(columnDefinition = "text")
    private String content;
    private int tokenCount;
    @Convert(converter = EmbeddingConverter.class)
    @Column(columnDefinition = "blob")
    private float[] embedding;
    private String embeddingModel;
}
