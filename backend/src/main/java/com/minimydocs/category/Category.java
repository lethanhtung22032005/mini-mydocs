package com.minimydocs.category;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.minimydocs.auth.User;
import com.minimydocs.common.AuditedEntity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "categories")
public class Category extends AuditedEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private User user;
    private String name;
    @JdbcTypeCode(SqlTypes.CHAR)
    private String color;
}
