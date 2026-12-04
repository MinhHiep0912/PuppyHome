package com.puppyshome.backend.complaint;

import com.puppyshome.backend.auth.UserEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "complaint_evidence")
public class ComplaintEvidenceEntity {

    public static final String TYPE_IMAGE = "IMAGE";
    public static final String TYPE_LINK = "LINK";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "complaint_id", nullable = false)
    private ComplaintEntity complaint;

    @Column(name = "type", nullable = false, length = 16)
    private String type;

    @Column(name = "storage_key", length = 255)
    private String storageKey;

    @Column(name = "url", length = 1000)
    private String url;

    @Column(name = "mime_type", length = 100)
    private String mimeType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(name = "note", length = 500)
    private String note;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private UserEntity uploadedBy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "deleted_by")
    private UserEntity deletedBy;

    protected ComplaintEvidenceEntity() {
    }

    private ComplaintEvidenceEntity(
            ComplaintEntity complaint,
            UserEntity uploadedBy,
            String type,
            String storageKey,
            String url,
            String mimeType,
            Long sizeBytes,
            String note) {
        this.complaint = complaint;
        this.uploadedBy = uploadedBy;
        this.type = type;
        this.storageKey = storageKey;
        this.url = url;
        this.mimeType = mimeType;
        this.sizeBytes = sizeBytes;
        this.note = note;
    }

    static ComplaintEvidenceEntity image(
            ComplaintEntity complaint,
            UserEntity uploadedBy,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String note) {
        return new ComplaintEvidenceEntity(
                complaint, uploadedBy, TYPE_IMAGE, storageKey, null,
                mimeType, sizeBytes, note);
    }

    static ComplaintEvidenceEntity link(
            ComplaintEntity complaint,
            UserEntity uploadedBy,
            String url,
            String note) {
        return new ComplaintEvidenceEntity(
                complaint, uploadedBy, TYPE_LINK, null, url, null, null, note);
    }

    void markDeleted(UserEntity admin, LocalDateTime deletedAt) {
        this.deletedBy = admin;
        this.deletedAt = deletedAt;
    }

    public Long getId() {
        return id;
    }

    public ComplaintEntity getComplaint() {
        return complaint;
    }

    public Long getComplaintId() {
        return complaint.getId();
    }

    public String getType() {
        return type;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getUrl() {
        return url;
    }

    public String getMimeType() {
        return mimeType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public String getNote() {
        return note;
    }

    public Long getUploadedById() {
        return uploadedBy.getId();
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getDeletedAt() {
        return deletedAt;
    }

    public Long getDeletedById() {
        return deletedBy == null ? null : deletedBy.getId();
    }
}
