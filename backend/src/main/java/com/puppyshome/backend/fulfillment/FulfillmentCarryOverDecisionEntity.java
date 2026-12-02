package com.puppyshome.backend.fulfillment;

import com.puppyshome.backend.auth.UserEntity;
import com.puppyshome.backend.servicerequest.ServiceRequestEntity;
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
@Table(name = "fulfillment_carry_over_decisions")
public class FulfillmentCarryOverDecisionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_request_id", nullable = false)
    private ServiceRequestEntity serviceRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_id", nullable = false)
    private UserEntity admin;

    @Column(name = "days_compensated", nullable = false)
    private int daysCompensated;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "decided_at", nullable = false)
    private LocalDateTime decidedAt;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected FulfillmentCarryOverDecisionEntity() {
    }

    FulfillmentCarryOverDecisionEntity(
            ServiceRequestEntity serviceRequest,
            UserEntity admin,
            int daysCompensated,
            String reason,
            LocalDateTime decidedAt) {
        this.serviceRequest = serviceRequest;
        this.admin = admin;
        this.daysCompensated = daysCompensated;
        this.reason = reason;
        this.decidedAt = decidedAt;
    }

    public Long getId() {
        return id;
    }

    public ServiceRequestEntity getServiceRequest() {
        return serviceRequest;
    }

    public Long getServiceRequestId() {
        return serviceRequest.getId();
    }

    public UserEntity getAdmin() {
        return admin;
    }

    public Long getAdminId() {
        return admin.getId();
    }

    public int getDaysCompensated() {
        return daysCompensated;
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
