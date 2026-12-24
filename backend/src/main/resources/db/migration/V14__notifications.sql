CREATE TABLE notifications (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    recipient_id BIGINT UNSIGNED NOT NULL,
    type VARCHAR(32) NOT NULL,
    message_ref VARCHAR(255) NULL,
    `read` BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_recipient
        FOREIGN KEY (recipient_id) REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_notifications_type
        CHECK (type IN ('SYSTEM', 'TASK', 'REQUEST', 'COMPLAINT', 'FULFILLMENT', 'NEWS')),
    INDEX idx_notifications_recipient_read_created (recipient_id, `read`, created_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
