package com.webox.user;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter @Setter
public class User {
    public static final String ROLE_USER = "USER";
    public static final String ROLE_ADMIN = "ADMIN";

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 200)
    private String email;

    /** BCrypt hash - passwords are never stored in plain text (PRD 3.1). */
    @Column(nullable = false, length = 100)
    private String passwordHash;

    /** USER or ADMIN; enforced on every request by the security chain. */
    @Column(nullable = false, length = 20)
    private String role;

    @Column(length = 50)
    private String displayName;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();
}
