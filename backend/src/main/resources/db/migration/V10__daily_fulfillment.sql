-- V10: Daily Fulfillment (F09/E06) — daily_fulfillments + fulfillment_carry_over_decisions.
-- Quyết định MT21/MT22 (2026-12-01/02):
--   * PENDING chỉ suy ra khi không có row; không insert hàng chờ;
--   * kỳ ngày theo reset 15:00 Asia/Ho_Chi_Minh, kỳ đầu bắt đầu tại start_at;
--   * decision append-only, chỉ Admin, sau end_at khi request IN_PROGRESS;
--   * FK dùng ON DELETE RESTRICT; UNIQUE(request, service_date).

CREATE TABLE daily_fulfillments (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    service_request_id BIGINT UNSIGNED NOT NULL,
    service_date DATE NOT NULL,
    status VARCHAR(16) NOT NULL,
    result TEXT NULL,
    filled_by BIGINT UNSIGNED NOT NULL,
    updated_by BIGINT UNSIGNED NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT uq_daily_fulfillments_request_date
        UNIQUE (service_request_id, service_date),
    CONSTRAINT fk_daily_fulfillments_request
        FOREIGN KEY (service_request_id)
        REFERENCES service_requests (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_daily_fulfillments_filled_by
        FOREIGN KEY (filled_by)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_daily_fulfillments_updated_by
        FOREIGN KEY (updated_by)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_daily_fulfillments_status
        CHECK (status IN ('DONE', 'MISSED')),
    INDEX idx_daily_fulfillments_request (service_request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE fulfillment_carry_over_decisions (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    service_request_id BIGINT UNSIGNED NOT NULL,
    admin_id BIGINT UNSIGNED NOT NULL,
    days_compensated INT NOT NULL,
    reason VARCHAR(500) NOT NULL,
    decided_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT fk_fulfillment_decisions_request
        FOREIGN KEY (service_request_id)
        REFERENCES service_requests (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_fulfillment_decisions_admin
        FOREIGN KEY (admin_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_fulfillment_decisions_days
        CHECK (days_compensated >= 0),
    INDEX idx_fulfillment_decisions_request (service_request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
