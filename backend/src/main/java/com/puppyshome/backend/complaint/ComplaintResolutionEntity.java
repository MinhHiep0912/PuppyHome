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
@Table(name = "complaint_resolutions")
public class ComplaintResolutionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "complaint_id", nullable = false, unique = true)
    private ComplaintEntity complaint;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false)
    private UserEntity admin;

    @Column(name = "decision", nullable = false, length = 16)
    private String decision;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "decided_at", nullable = false)
    private LocalDateTime decidedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ComplaintResolutionEntity() {
    }

    ComplaintResolutionEntity(
            ComplaintEntity complaint,
            UserEntity admin,
            String decision,
            String reason,
            LocalDateTime decidedAt) {
        this.complaint = complaint;
        this.admin = admin;
        this.decision = decision;
        this.reason = reason;
        this.decidedAt = decidedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getComplaintId() {
        return complaint.getId();
    }

    public Long getAdminId() {
        return admin.getId();
    }

    public String getDecision() {
        return decision;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getDecidedAt() {
        return decidedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
