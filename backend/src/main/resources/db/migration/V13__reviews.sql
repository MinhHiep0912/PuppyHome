CREATE TABLE reviews (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    user_id BIGINT UNSIGNED NOT NULL,
    service_request_id BIGINT UNSIGNED NOT NULL,
    rating TINYINT NOT NULL,
    content TEXT NULL,
    moderation_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT uq_reviews_user_request UNIQUE (user_id, service_request_id),
    CONSTRAINT fk_reviews_user
        FOREIGN KEY (user_id) REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_service_request
        FOREIGN KEY (service_request_id) REFERENCES service_requests (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT chk_reviews_moderation_status
        CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    INDEX idx_reviews_service_request_status (service_request_id, moderation_status),
    INDEX idx_reviews_user_status (user_id, moderation_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE review_moderations (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    review_id BIGINT UNSIGNED NOT NULL,
    actor_id BIGINT UNSIGNED NOT NULL,
    from_status VARCHAR(16) NULL,
    to_status VARCHAR(16) NOT NULL,
    reason VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT fk_review_moderations_review
        FOREIGN KEY (review_id) REFERENCES reviews (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_review_moderations_actor
        FOREIGN KEY (actor_id) REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_review_moderations_from_status
        CHECK (from_status IS NULL OR from_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_review_moderations_to_status
        CHECK (to_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    INDEX idx_review_moderations_review_created (review_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
