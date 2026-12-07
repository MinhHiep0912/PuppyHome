package com.puppyshome.backend.news.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class NewsUpdateRequest {

    @Size(max = 255)
    private String title;

    @Size(max = 255)
    @Pattern(regexp = "[a-z0-9-]*")
    private String slug;

    @Pattern(regexp = "QUEST|EVENT|LOCATION")
    private String category;

    @Size(max = 500)
    private String summary;

    private String content;

    @Size(max = 2048)
    private String coverImageUrl;

    @Size(max = 2048)
    private String externalLink;

    @Pattern(regexp = "PUBLISHED|UNPUBLISHED")
    private String status;

    private boolean titleProvided;
    private boolean slugProvided;
    private boolean categoryProvided;
    private boolean summaryProvided;
    private boolean contentProvided;
    private boolean coverImageUrlProvided;
    private boolean externalLinkProvided;
    private boolean statusProvided;

    @JsonSetter("title")
    public void setTitle(String title) {
        this.titleProvided = true;
        this.title = title;
    }

    @JsonSetter("slug")
    public void setSlug(String slug) {
        this.slugProvided = true;
        this.slug = slug;
    }

    @JsonSetter("category")
    public void setCategory(String category) {
        this.categoryProvided = true;
        this.category = category;
    }

    @JsonSetter("summary")
    public void setSummary(String summary) {
        this.summaryProvided = true;
        this.summary = summary;
    }

    @JsonSetter("content")
    public void setContent(String content) {
        this.contentProvided = true;
        this.content = content;
    }

    @JsonSetter("coverImageUrl")
    public void setCoverImageUrl(String coverImageUrl) {
        this.coverImageUrlProvided = true;
        this.coverImageUrl = coverImageUrl;
    }

    @JsonSetter("externalLink")
    public void setExternalLink(String externalLink) {
        this.externalLinkProvided = true;
        this.externalLink = externalLink;
    }

    @JsonSetter("status")
    public void setStatus(String status) {
        this.statusProvided = true;
        this.status = status;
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

    public boolean isTitleProvided() {
        return titleProvided;
    }

    public boolean isSlugProvided() {
        return slugProvided;
    }

    public boolean isCategoryProvided() {
        return categoryProvided;
    }

    public boolean isSummaryProvided() {
        return summaryProvided;
    }

    public boolean isContentProvided() {
        return contentProvided;
    }

    public boolean isCoverImageUrlProvided() {
        return coverImageUrlProvided;
    }

    public boolean isExternalLinkProvided() {
        return externalLinkProvided;
    }

    public boolean isStatusProvided() {
        return statusProvided;
    }
}
