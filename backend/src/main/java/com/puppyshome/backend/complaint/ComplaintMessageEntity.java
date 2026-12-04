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
@Table(name = "complaint_messages")
public class ComplaintMessageEntity {

    public static final String KIND_MESSAGE = "MESSAGE";
    public static final String KIND_INFO_REQUEST = "INFO_REQUEST";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "complaint_id", nullable = false)
    private ComplaintEntity complaint;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private UserEntity sender;

    @Column(name = "kind", nullable = false, length = 24)
    private String kind;

    @Column(name = "content", nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ComplaintMessageEntity() {
    }

    ComplaintMessageEntity(
            ComplaintEntity complaint,
            UserEntity sender,
            String kind,
            String content) {
        this.complaint = complaint;
        this.sender = sender;
        this.kind = kind;
        this.content = content;
    }

    public Long getId() {
        return id;
    }

    public Long getComplaintId() {
        return complaint.getId();
    }

    public Long getSenderId() {
        return sender.getId();
    }

    public String getSenderDisplayName() {
        return sender.getDisplayName();
    }

    public String getKind() {
        return kind;
    }

    public String getContent() {
        return content;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
