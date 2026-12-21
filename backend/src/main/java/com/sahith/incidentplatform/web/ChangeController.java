package com.sahith.incidentplatform.web;

import com.sahith.incidentplatform.domain.ChangeRequest;
import com.sahith.incidentplatform.domain.Role;
import com.sahith.incidentplatform.service.ChangeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Change-request REST API: submit, approve/reject, schedule, deploy,
 * roll back. Uses the same header-based demo auth as
 * {@link IncidentController} — replace with real authentication before
 * any real deployment.
 */
@RestController
@RequestMapping("/api/changes")
@CrossOrigin(origins = "*") // Demo only; restrict origins in production.
public class ChangeController {

    private final ChangeService service;

    public ChangeController(ChangeService service) {
        this.service = service;
    }

    public record CreateChangeRequest(
            @NotBlank String title,
            String description,
            @NotBlank String serviceName,
            @Min(1) @Max(5) int impactScore,
            @Min(1) @Max(5) int complexityScore,
            boolean reversible,
            boolean touchesProductionData,
            String rollbackPlan) {
    }

    public record ScheduleRequest(
            @NotNull Instant scheduledStart,
            @NotNull Instant scheduledEnd) {
    }

    public record ApprovalResponse(
            String approver, Role approverRole,
            ChangeRequest.Decision decision, Instant decidedAt) {
    }

    public record ChangeResponse(
            UUID id, String title, String description, String serviceName,
            ChangeRequest.Status status, ChangeRequest.RiskLevel riskLevel,
            String requestedBy, int impactScore, int complexityScore,
            boolean reversible, boolean touchesProductionData,
            String rollbackPlan,
            Instant scheduledStart, Instant scheduledEnd,
            Instant deployedAt, Instant rolledBackAt,
            List<ApprovalResponse> approvals, Instant createdAt) {

        static ChangeResponse from(ChangeRequest change) {
            List<ApprovalResponse> approvals = change.getApprovals().stream()
                    .map(a -> new ApprovalResponse(a.getApprover(), a.getApproverRole(),
                            a.getDecision(), a.getDecidedAt()))
                    .toList();
            return new ChangeResponse(
                    change.getId(), change.getTitle(), change.getDescription(),
                    change.getServiceName(), change.getStatus(), change.getRiskLevel(),
                    change.getRequestedBy(), change.getImpactScore(),
                    change.getComplexityScore(), change.isReversible(),
                    change.isTouchesProductionData(), change.getRollbackPlan(),
                    change.getScheduledStart(), change.getScheduledEnd(),
                    change.getDeployedAt(), change.getRolledBackAt(),
                    approvals, change.getCreatedAt());
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ChangeResponse create(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @Valid @RequestBody CreateChangeRequest request) {
        DemoAuth.requireRole(userId, roleHeader,
                Role.REQUESTER, Role.AGENT, Role.MANAGER, Role.ADMIN);
        ChangeRequest change = service.create(request.title(), request.description(),
                request.serviceName(), userId, request.impactScore(),
                request.complexityScore(), request.reversible(),
                request.touchesProductionData(), request.rollbackPlan());
        return ChangeResponse.from(change);
    }

    @GetMapping
    public List<ChangeResponse> list(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @RequestParam(required = false) ChangeRequest.Status status) {
        DemoAuth.requireRole(userId, roleHeader,
                Role.REQUESTER, Role.AGENT, Role.APPROVER, Role.MANAGER, Role.ADMIN);
        return service.list(status).stream().map(ChangeResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ChangeResponse get(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id) {
        DemoAuth.requireRole(userId, roleHeader,
                Role.REQUESTER, Role.AGENT, Role.APPROVER, Role.MANAGER, Role.ADMIN);
        return ChangeResponse.from(service.get(id));
    }

    @PostMapping("/{id}/approve")
    public ChangeResponse approve(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id) {
        Role role = DemoAuth.requireRole(userId, roleHeader,
                Role.APPROVER, Role.MANAGER, Role.ADMIN);
        return ChangeResponse.from(service.approve(id, userId, role));
    }

    @PostMapping("/{id}/reject")
    public ChangeResponse reject(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id) {
        Role role = DemoAuth.requireRole(userId, roleHeader,
                Role.APPROVER, Role.MANAGER, Role.ADMIN);
        return ChangeResponse.from(service.reject(id, userId, role));
    }

    @PostMapping("/{id}/schedule")
    public ChangeResponse schedule(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id,
            @Valid @RequestBody ScheduleRequest request) {
        DemoAuth.requireRole(userId, roleHeader, Role.AGENT, Role.MANAGER, Role.ADMIN);
        return ChangeResponse.from(
                service.schedule(id, request.scheduledStart(), request.scheduledEnd()));
    }

    @PostMapping("/{id}/deploy")
    public ChangeResponse deploy(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id) {
        DemoAuth.requireRole(userId, roleHeader, Role.AGENT, Role.MANAGER, Role.ADMIN);
        return ChangeResponse.from(service.deploy(id));
    }

    @PostMapping("/{id}/rollback")
    public ChangeResponse rollback(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id) {
        DemoAuth.requireRole(userId, roleHeader, Role.AGENT, Role.MANAGER, Role.ADMIN);
        return ChangeResponse.from(service.rollback(id));
    }
}
