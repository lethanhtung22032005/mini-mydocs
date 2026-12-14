package com.minimydocs.common;

import java.time.Instant;

import org.springframework.data.annotation.LastModifiedDate;

import jakarta.persistence.MappedSuperclass;
import lombok.Getter;

@Getter
@MappedSuperclass
public abstract class AuditedEntity extends CreatedEntity {
    @LastModifiedDate
    private Instant updatedAt;
}
