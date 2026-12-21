package com.sahith.incidentplatform.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A production change request.
 *
 * <p>Risk level is derived from the submitted risk factors by the service
 * layer, and the approval policy (how many approvals, and from which
 * roles) depends on that risk level. Deployment and rollback timestamps
 * are recorded so a change's full lifecycle can be audited after the fact.
 */
@Entity
@Table(name = "change_requests")
public class ChangeRequest {

    public enum Status {
        DRAFT, PENDING_APPROVAL, APPROVED, SCHEDULED,
        DEPLOYED, ROLLED_BACK, REJECTED, CANCELLED
    }

    public enum RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

    public enum Decision { APPROVED, REJECTED }

    /** One recorded approval/rejection decision. Stored in change_approvals. */
    @Embeddable
    public static class ApprovalRecord {
        @Column(length = 100)
        private String approver;

        @Enumerated(EnumType.STRING)
        @Column(name = "approver_role", length = 20)
        private Role approverRole;

        @Enumerated(EnumType.STRING)
        @Column(length = 20)
        private Decision decision;

        @Column(name = "decided_at")
        private Instant decidedAt;

        protected ApprovalRecord() {
            // JPA
        }

        public ApprovalRecord(String approver, Role approverRole,
                              Decision decision, Instant decidedAt) {
            this.approver = approver;
            this.approverRole = approverRole;
            this.decision = decision;
            this.decidedAt = decidedAt;
        }

        public String getApprover() { return approver; }
        public Role getApproverRole() { return approverRole; }
        public Decision getDecision() { return decision; }
        public Instant getDecidedAt() { return decidedAt; }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false, length = 100)
    private String serviceName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING_APPROVAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RiskLevel riskLevel;

    @Column(length = 100)
    private String requestedBy;

    // --- Risk assessment inputs (1 = minimal, 5 = maximal) ---
    @Column(nullable = false)
    private int impactScore;

    @Column(nullable = false)
    private int complexityScore;

    @Column(nullable = false)
    private boolean reversible;

    @Column(nullable = false)
    private boolean touchesProductionData;

    @Column(columnDefinition = "text")
    private String rollbackPlan;

    // --- Scheduling / deployment / rollback tracking ---
    private Instant scheduledStart;
    private Instant scheduledEnd;
    private Instant deployedAt;
    private Instant rolledBackAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "change_approvals",
            joinColumns = @JoinColumn(name = "change_request_id"))
    private List<ApprovalRecord> approvals = new ArrayList<>();

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    protected ChangeRequest() {
        // JPA
    }

    public ChangeRequest(String title, String description, String serviceName,
                         RiskLevel riskLevel, String requestedBy,
                         int impactScore, int complexityScore,
                         boolean reversible, boolean touchesProductionData,
                         String rollbackPlan) {
        this.title = title;
        this.description = description;
        this.serviceName = serviceName;
        this.riskLevel = riskLevel;
        this.requestedBy = requestedBy;
        this.impactScore = impactScore;
        this.complexityScore = complexityScore;
        this.reversible = reversible;
        this.touchesProductionData = touchesProductionData;
        this.rollbackPlan = rollbackPlan;
        this.status = Status.PENDING_APPROVAL;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getServiceName() { return serviceName; }
    public Status getStatus() { return status; }
    public RiskLevel getRiskLevel() { return riskLevel; }
    public String getRequestedBy() { return requestedBy; }
    public int getImpactScore() { return impactScore; }
    public int getComplexityScore() { return complexityScore; }
    public boolean isReversible() { return reversible; }
    public boolean isTouchesProductionData() { return touchesProductionData; }
    public String getRollbackPlan() { return rollbackPlan; }
    public Instant getScheduledStart() { return scheduledStart; }
    public Instant getScheduledEnd() { return scheduledEnd; }
    public Instant getDeployedAt() { return deployedAt; }
    public Instant getRolledBackAt() { return rolledBackAt; }
    public List<ApprovalRecord> getApprovals() { return approvals; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setStatus(Status status) { this.status = status; }
    public void setScheduledStart(Instant scheduledStart) { this.scheduledStart = scheduledStart; }
    public void setScheduledEnd(Instant scheduledEnd) { this.scheduledEnd = scheduledEnd; }
    public void setDeployedAt(Instant deployedAt) { this.deployedAt = deployedAt; }
    public void setRolledBackAt(Instant rolledBackAt) { this.rolledBackAt = rolledBackAt; }
}
