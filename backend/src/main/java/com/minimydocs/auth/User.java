package com.minimydocs.auth;

import com.minimydocs.common.AuditedEntity;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "users")
public class User extends AuditedEntity {
    private String email;
    private String fullName;
    private String passwordHash;
    private String avatarPath;
    private String aiLanguage = "vi";
}
