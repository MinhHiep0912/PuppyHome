CREATE TABLE complaints (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    service_request_id BIGINT UNSIGNED NOT NULL,
    customer_id BIGINT UNSIGNED NOT NULL,
    related_date DATE NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(24) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT fk_complaints_service_request
        FOREIGN KEY (service_request_id)
        REFERENCES service_requests (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_complaints_customer
        FOREIGN KEY (customer_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_complaints_status
        CHECK (status IN (
            'OPEN', 'REVIEWING', 'WAITING_CUSTOMER', 'RESOLVED', 'REJECTED')),
    INDEX idx_complaints_request_related_date (service_request_id, related_date),
    INDEX idx_complaints_customer_created (customer_id, created_at),
    INDEX idx_complaints_status_created (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE complaint_evidence (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    complaint_id BIGINT UNSIGNED NOT NULL,
    type VARCHAR(16) NOT NULL,
    storage_key VARCHAR(255) NULL,
    url VARCHAR(1000) NULL,
    mime_type VARCHAR(100) NULL,
    size_bytes BIGINT UNSIGNED NULL,
    note VARCHAR(500) NULL,
    uploaded_by BIGINT UNSIGNED NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    deleted_at DATETIME(6) NULL,
    deleted_by BIGINT UNSIGNED NULL,

    PRIMARY KEY (id),
    CONSTRAINT fk_complaint_evidence_complaint
        FOREIGN KEY (complaint_id)
        REFERENCES complaints (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_complaint_evidence_uploaded_by
        FOREIGN KEY (uploaded_by)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_complaint_evidence_deleted_by
        FOREIGN KEY (deleted_by)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_complaint_evidence_type
        CHECK (type IN ('IMAGE', 'LINK')),
    CONSTRAINT chk_complaint_evidence_shape
        CHECK (
            (type = 'IMAGE'
                AND storage_key IS NOT NULL
                AND url IS NULL
                AND mime_type IS NOT NULL
                AND mime_type IN ('image/jpeg', 'image/png', 'image/webp')
                AND size_bytes IS NOT NULL
                AND size_bytes <= 100000000)
            OR
            (type = 'LINK'
                AND storage_key IS NULL
                AND url IS NOT NULL
                AND mime_type IS NULL
                AND size_bytes IS NULL)
        ),
    CONSTRAINT chk_complaint_evidence_deletion
        CHECK ((deleted_at IS NULL AND deleted_by IS NULL)
            OR (deleted_at IS NOT NULL AND deleted_by IS NOT NULL)),
    INDEX idx_complaint_evidence_complaint (complaint_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE complaint_messages (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    complaint_id BIGINT UNSIGNED NOT NULL,
    sender_id BIGINT UNSIGNED NOT NULL,
    kind VARCHAR(24) NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT fk_complaint_messages_complaint
        FOREIGN KEY (complaint_id)
        REFERENCES complaints (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_complaint_messages_sender
        FOREIGN KEY (sender_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_complaint_messages_kind
        CHECK (kind IN ('MESSAGE', 'INFO_REQUEST')),
    INDEX idx_complaint_messages_complaint (complaint_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE complaint_resolutions (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    complaint_id BIGINT UNSIGNED NOT NULL,
    admin_id BIGINT UNSIGNED NOT NULL,
    decision VARCHAR(16) NOT NULL,
    reason VARCHAR(500) NULL,
    decided_at DATETIME(6) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT uq_complaint_resolutions_complaint UNIQUE (complaint_id),
    CONSTRAINT fk_complaint_resolutions_complaint
        FOREIGN KEY (complaint_id)
        REFERENCES complaints (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_complaint_resolutions_admin
        FOREIGN KEY (admin_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_complaint_resolutions_decision
        CHECK (decision IN ('ACCEPT', 'REJECT')),
    CONSTRAINT chk_complaint_resolutions_reason
        CHECK (decision <> 'REJECT'
            OR (reason IS NOT NULL AND LENGTH(TRIM(reason)) > 0)),
    INDEX idx_complaint_resolutions_admin (admin_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
