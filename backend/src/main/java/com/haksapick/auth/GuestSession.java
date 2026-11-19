package com.haksapick.auth;

import com.haksapick.common.*;
import com.haksapick.notice.*;
import com.haksapick.notification.*;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "guest_sessions")
public class GuestSession {
    @Id
    @Column(name = "token_hash", length = 64, nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "user_id", length = 36, nullable = false, updatable = false)
    private String userId;

    @Column(name = "csrf_token", length = 43, nullable = false, updatable = false)
    private String csrfToken;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    protected GuestSession() {}

    public GuestSession(String tokenHash, String userId, String csrfToken, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.csrfToken = csrfToken;
        this.expiresAt = expiresAt;
    }

    public String getUserId() { return userId; }
    public String getCsrfToken() { return csrfToken; }
    public Instant getExpiresAt() { return expiresAt; }
}
