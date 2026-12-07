package com.puppyshome.backend.news;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;

import java.sql.Types;
import java.time.LocalDateTime;

@Entity
@Table(name = "news")
public class NewsEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "slug", nullable = false, length = 255, unique = true)
    private String slug;

    @Column(name = "category", nullable = false, length = 32)
    private String category;

    @Column(name = "summary", length = 500)
    private String summary;

    @JdbcTypeCode(Types.LONGVARCHAR)
    @Column(name = "content", nullable = false)
    private String content;

    @Column(name = "cover_image_url", length = 2048)
    private String coverImageUrl;

    @Column(name = "external_link", length = 2048)
    private String externalLink;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(name = "updated_by")
    private Long updatedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected NewsEntity() {
    }

    NewsEntity(
            String title,
            String slug,
            String category,
            String summary,
            String content,
            String coverImageUrl,
            String externalLink,
            String status,
            Long authorId,
            LocalDateTime publishedAt) {
        this.title = title;
        this.slug = slug;
        this.category = category;
        this.summary = summary;
        this.content = content;
        this.coverImageUrl = coverImageUrl;
        this.externalLink = externalLink;
        this.status = status;
        this.authorId = authorId;
        this.updatedBy = authorId;
        this.publishedAt = publishedAt;
    }

    void update(
            String title,
            String slug,
            String category,
            String summary,
            String content,
            String coverImageUrl,
            String externalLink,
            String status,
            Long updatedBy,
            LocalDateTime publishedAt) {
        this.title = title;
        this.slug = slug;
        this.category = category;
        this.summary = summary;
        this.content = content;
        this.coverImageUrl = coverImageUrl;
        this.externalLink = externalLink;
        this.status = status;
        this.updatedBy = updatedBy;
        this.publishedAt = publishedAt;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSlug() {
        return slug;
    }

    public String getCategory() {
        return category;
    }

    public String getSummary() {
        return summary;
    }

    public String getContent() {
        return content;
    }

    public String getCoverImageUrl() {
        return coverImageUrl;
    }

    public String getExternalLink() {
        return externalLink;
    }

    public String getStatus() {
        return status;
    }

    public Long getAuthorId() {
        return authorId;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
