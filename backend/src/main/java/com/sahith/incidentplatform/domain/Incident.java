package com.sahith.incidentplatform.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * An incident against an internal service.
 *
 * <p>Priority is never set by the client: it is derived from impact and
 * urgency by {@code PriorityCalculator}, and the SLA deadline is derived
 * from the priority by {@code SlaPolicy}. The assigned team is derived
 * from the affected service by the routing rules in the service layer.
 */
@Entity
@Table(name = "incidents")
public class Incident {

    public enum Status {
        NEW, ASSIGNED, IN_PROGRESS, ON_HOLD, RESOLVED, CLOSED;

        public boolean isOpen() {
            return this != RESOLVED && this != CLOSED;
        }
    }

    /** P1 is most urgent. */
    public enum Priority { P1, P2, P3, P4 }

    /** How much of the business is affected. */
    public enum Impact { CRITICAL, HIGH, MEDIUM, LOW }

    /** How quickly the impact grows if nothing is done. */
    public enum Urgency { CRITICAL, HIGH, MEDIUM, LOW }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    /** Name of the affected internal service, e.g. "payments-api". */
    @Column(nullable = false, length = 100)
    private String serviceName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Impact impact;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Urgency urgency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.NEW;

    /** Team the incident was routed to, based on {@link #serviceName}. */
    @Column(length = 100)
    private String assignedTeam;

    @Column(length = 100)
    private String reporter;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** createdAt + SLA window for the priority. */
    @Column(nullable = false)
    private Instant slaDeadline;

    private Instant resolvedAt;

    /**
     * 0 = none, 1 = team lead warned (75% of SLA consumed),
     * 2 = manager paged (SLA breached), 3 = director/on-call (2x SLA).
     */
    @Column(nullable = false)
    private int escalationLevel = 0;

    protected Incident() {
        // JPA
    }

    public Incident(String title, String description, String serviceName,
                    Impact impact, Urgency urgency, Priority priority,
                    String assignedTeam, String reporter,
                    Instant createdAt, Instant slaDeadline) {
        this.title = title;
        this.description = description;
        this.serviceName = serviceName;
        this.impact = impact;
        this.urgency = urgency;
        this.priority = priority;
        this.status = Status.ASSIGNED;
        this.assignedTeam = assignedTeam;
        this.reporter = reporter;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.slaDeadline = slaDeadline;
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
    public Impact getImpact() { return impact; }
    public Urgency getUrgency() { return urgency; }
    public Priority getPriority() { return priority; }
    public Status getStatus() { return status; }
    public String getAssignedTeam() { return assignedTeam; }
    public String getReporter() { return reporter; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getSlaDeadline() { return slaDeadline; }
    public Instant getResolvedAt() { return resolvedAt; }
    public int getEscalationLevel() { return escalationLevel; }

    public void setStatus(Status status) { this.status = status; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
    public void setEscalationLevel(int escalationLevel) { this.escalationLevel = escalationLevel; }
}
