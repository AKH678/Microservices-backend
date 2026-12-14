-- notification_db: in-app notifications per user.
-- The flag column is "is_read" because READ is a reserved word in MySQL.
CREATE TABLE notifications (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NOT NULL,
    title       VARCHAR(255)  NULL,
    message     VARCHAR(1000) NULL,
    type        VARCHAR(40)   NULL,
    is_read     BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at  DATETIME(6)   NULL,
    PRIMARY KEY (id),
    -- GET /api/notifications: WHERE user_id = ? ORDER BY created_at DESC
    INDEX idx_notifications_user_created (user_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
