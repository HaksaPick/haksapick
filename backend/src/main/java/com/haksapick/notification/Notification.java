package com.haksapick.notification;

import com.haksapick.common.*;
import com.haksapick.auth.*;
import com.haksapick.notice.*;


import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "notifications", uniqueConstraints = @UniqueConstraint(
        name = "uq_notifications_user_notice_version",
        columnNames = {"user_id", "notice_id", "notice_version"}
))
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 36, nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private String userId;

    @Column(name = "notice_id", nullable = false, updatable = false)
    private String noticeId;

    @Column(name = "notice_version", nullable = false, updatable = false)
    private String noticeVersion;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "read_at")
    private Instant readAt;

    @Column(length = 2000, updatable = false)
    private String reason;

    protected Notification() {
    }

    public Notification(String userId, String noticeId, String noticeVersion, Instant createdAt) {
        this.userId = userId;
        this.noticeId = noticeId;
        this.noticeVersion = noticeVersion;
        this.createdAt = createdAt.truncatedTo(ChronoUnit.MILLIS);
    }

    public UUID getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public String getNoticeId() {
        return noticeId;
    }

    public String getNoticeVersion() {
        return noticeVersion;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getReadAt() {
        return readAt;
    }

    public String getReason() {
        return reason;
    }
}
