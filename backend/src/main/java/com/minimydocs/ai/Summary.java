package com.minimydocs.ai;

import java.util.List;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.minimydocs.common.CreatedEntity;
import com.minimydocs.document.Document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "summaries")
public class Summary extends CreatedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Document document;
    @Enumerated(EnumType.STRING)
    private SummaryStyle style = SummaryStyle.KEY_POINTS;
    /** 0 và 0 là cả tài liệu. */
    private int pageFrom;
    private int pageTo;
    private String language;
    @Column(columnDefinition = "text")
    private String overview;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<KeyPoint> keyPoints;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> keywords;
    private String model;
    private String promptVersion;
}
