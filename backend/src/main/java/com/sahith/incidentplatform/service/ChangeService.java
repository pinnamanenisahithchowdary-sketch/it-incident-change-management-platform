package com.sahith.incidentplatform.service;

import com.sahith.incidentplatform.domain.ChangeRequest;
import com.sahith.incidentplatform.domain.Role;
import com.sahith.incidentplatform.repository.ChangeRequestRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Production change workflow: risk assessment, approval policy,
 * deployment scheduling (with overlap checks), deployment, and rollback.
 *
 * <p>Approval policy by risk level:
 * <ul>
 *   <li>LOW / MEDIUM: 1 approval from APPROVER, MANAGER, or ADMIN.</li>
 *   <li>HIGH: 2 approvals, at least one from a MANAGER (or ADMIN).</li>
 *   <li>CRITICAL: 3 approvals, including a MANAGER and an ADMIN.</li>
 * </ul>
 * The requester can never approve their own change, and nobody can
 * approve the same change twice.
 */
@Service
public class ChangeService {

    private final ChangeRequestRepository repository;

    public ChangeService(ChangeRequestRepository repository) {
        this.repository = repository;
    }

    /**
     * Risk score = impact + complexity (each 1-5), +2 if the change
     * touches production data, +2 if it is not reversible.
     * Score 2-4 LOW, 5-7 MEDIUM, 8-10 HIGH, 11+ CRITICAL.
     */
    static ChangeRequest.RiskLevel assessRisk(int impactScore, int complexityScore,
                                              boolean reversible,
                                              boolean touchesProductionData) {
        int score = impactScore + complexityScore
                + (touchesProductionData ? 2 : 0)
                + (reversible ? 0 : 2);
        if (score >= 11) {
            return ChangeRequest.RiskLevel.CRITICAL;
        }
        if (score >= 8) {
            return ChangeRequest.RiskLevel.HIGH;
        }
        if (score >= 5) {
            return ChangeRequest.RiskLevel.MEDIUM;
        }
        return ChangeRequest.RiskLevel.LOW;
    }

    static int requiredApprovals(ChangeRequest.RiskLevel risk) {
        return switch (risk) {
            case LOW, MEDIUM -> 1;
            case HIGH -> 2;
            case CRITICAL -> 3;
        };
    }

    @Transactional
    public ChangeRequest create(String title, String description, String serviceName,
                                String requestedBy, int impactScore, int complexityScore,
                                boolean reversible, boolean touchesProductionData,
                                String rollbackPlan) {
        ChangeRequest.RiskLevel risk = assessRisk(
                impactScore, complexityScore, reversible, touchesProductionData);
        if ((risk == ChangeRequest.RiskLevel.HIGH
                || risk == ChangeRequest.RiskLevel.CRITICAL)
                && (rollbackPlan == null || rollbackPlan.isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A rollback plan is required for HIGH and CRITICAL risk changes");
        }
        return repository.save(new ChangeRequest(
                title, description, serviceName, risk, requestedBy,
                impactScore, complexityScore, reversible,
                touchesProductionData, rollbackPlan));
    }

    @Transactional(readOnly = true)
    public List<ChangeRequest> list(ChangeRequest.Status status) {
        if (status != null) {
            return repository.findByStatusOrderByCreatedAtDesc(status);
        }
        return repository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public ChangeRequest get(UUID id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Change request not found: " + id));
    }

    @Transactional
    public ChangeRequest approve(UUID id, String approver, Role approverRole) {
        ChangeRequest change = get(id);
        requirePending(change);
        if (approver.equals(change.getRequestedBy())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "The requester cannot approve their own change");
        }
        boolean alreadyDecided = change.getApprovals().stream()
                .anyMatch(a -> a.getApprover().equals(approver));
        if (alreadyDecided) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    approver + " has already recorded a decision on this change");
        }
        change.getApprovals().add(new ChangeRequest.ApprovalRecord(
                approver, approverRole, ChangeRequest.Decision.APPROVED, Instant.now()));
        if (approvalPolicySatisfied(change)) {
            change.setStatus(ChangeRequest.Status.APPROVED);
        }
        return repository.save(change);
    }

    @Transactional
    public ChangeRequest reject(UUID id, String approver, Role approverRole) {
        ChangeRequest change = get(id);
        requirePending(change);
        change.getApprovals().add(new ChangeRequest.ApprovalRecord(
                approver, approverRole, ChangeRequest.Decision.REJECTED, Instant.now()));
        change.setStatus(ChangeRequest.Status.REJECTED);
        return repository.save(change);
    }

    private void requirePending(ChangeRequest change) {
        if (change.getStatus() != ChangeRequest.Status.PENDING_APPROVAL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Change is " + change.getStatus() + ", not PENDING_APPROVAL");
        }
    }

    private boolean approvalPolicySatisfied(ChangeRequest change) {
        List<ChangeRequest.ApprovalRecord> approvals = change.getApprovals().stream()
                .filter(a -> a.getDecision() == ChangeRequest.Decision.APPROVED)
                .toList();
        if (approvals.size() < requiredApprovals(change.getRiskLevel())) {
            return false;
        }
        boolean hasManager = approvals.stream().anyMatch(a ->
                a.getApproverRole() == Role.MANAGER || a.getApproverRole() == Role.ADMIN);
        boolean hasAdmin = approvals.stream()
                .anyMatch(a -> a.getApproverRole() == Role.ADMIN);
        return switch (change.getRiskLevel()) {
            case LOW, MEDIUM -> true;
            case HIGH -> hasManager;
            case CRITICAL -> hasManager && hasAdmin;
        };
    }

    /**
     * Schedules an approved change. Rejects windows that overlap another
     * scheduled change for the same service, so two deployments never
     * land on one service at the same time.
     */
    @Transactional
    public ChangeRequest schedule(UUID id, Instant start, Instant end) {
        ChangeRequest change = get(id);
        if (change.getStatus() != ChangeRequest.Status.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only APPROVED changes can be scheduled; this one is "
                            + change.getStatus());
        }
        if (start == null || end == null || !end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "scheduledEnd must be after scheduledStart");
        }
        boolean overlaps = repository
                .findByServiceNameAndStatusIn(change.getServiceName(),
                        List.of(ChangeRequest.Status.SCHEDULED))
                .stream()
                .anyMatch(other -> other.getScheduledStart() != null
                        && other.getScheduledEnd() != null
                        && start.isBefore(other.getScheduledEnd())
                        && other.getScheduledStart().isBefore(end));
        if (overlaps) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Another change is already scheduled for "
                            + change.getServiceName() + " in that window");
        }
        change.setScheduledStart(start);
        change.setScheduledEnd(end);
        change.setStatus(ChangeRequest.Status.SCHEDULED);
        return repository.save(change);
    }

    @Transactional
    public ChangeRequest deploy(UUID id) {
        ChangeRequest change = get(id);
        if (change.getStatus() != ChangeRequest.Status.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only SCHEDULED changes can be deployed; this one is "
                            + change.getStatus());
        }
        change.setDeployedAt(Instant.now());
        change.setStatus(ChangeRequest.Status.DEPLOYED);
        return repository.save(change);
    }

    @Transactional
    public ChangeRequest rollback(UUID id) {
        ChangeRequest change = get(id);
        if (change.getStatus() != ChangeRequest.Status.DEPLOYED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only DEPLOYED changes can be rolled back; this one is "
                            + change.getStatus());
        }
        change.setRolledBackAt(Instant.now());
        change.setStatus(ChangeRequest.Status.ROLLED_BACK);
        return repository.save(change);
    }
}
