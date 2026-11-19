CREATE TABLE IF NOT EXISTS notifications (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    notice_id VARCHAR(255) NOT NULL,
    notice_version VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    read_at TIMESTAMP,
    reason VARCHAR(2000),
    CONSTRAINT uq_notifications_user_notice_version
        UNIQUE (user_id, notice_id, notice_version)
);

CREATE TABLE IF NOT EXISTS guest_sessions (
    token_hash VARCHAR(64) NOT NULL PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL,
    csrf_token VARCHAR(43) NOT NULL,
    expires_at TIMESTAMP NOT NULL
);
