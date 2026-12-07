CREATE TABLE news (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    title VARCHAR(255) NOT NULL,
    slug VARCHAR(255) NOT NULL,
    category VARCHAR(32) NOT NULL,
    summary VARCHAR(500) NULL,
    content LONGTEXT NOT NULL,
    cover_image_url VARCHAR(2048) NULL,
    external_link VARCHAR(2048) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PUBLISHED',
    author_id BIGINT UNSIGNED NOT NULL,
    updated_by BIGINT UNSIGNED NULL,
    published_at DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
        ON UPDATE CURRENT_TIMESTAMP(6),

    PRIMARY KEY (id),
    CONSTRAINT uq_news_slug UNIQUE (slug),
    CONSTRAINT fk_news_author
        FOREIGN KEY (author_id)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_news_updated_by
        FOREIGN KEY (updated_by)
        REFERENCES users (id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_news_category
        CHECK (category IN ('QUEST', 'EVENT', 'LOCATION')),
    CONSTRAINT chk_news_status
        CHECK (status IN ('PUBLISHED', 'UNPUBLISHED')),
    INDEX idx_news_status_published_id (status, published_at, id),
    INDEX idx_news_status_category_published_id (
        status, category, published_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
