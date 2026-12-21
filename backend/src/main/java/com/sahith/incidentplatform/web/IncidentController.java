package com.sahith.incidentplatform.web;

import com.sahith.incidentplatform.domain.Incident;
import com.sahith.incidentplatform.domain.Role;
import com.sahith.incidentplatform.service.IncidentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Incident REST API.
 *
 * <p>DEMO AUTH: identity comes from the {@code X-User-Id} and
 * {@code X-User-Role} headers. This is intentionally simple for a local
 * portfolio demo and must be replaced with real authentication
 * (e.g. Spring Security + OIDC) before any real deployment — a client
 * can claim any role by setting a header.
 */
@RestController
@RequestMapping("/api/incidents")
@CrossOrigin(origins = "*") // Demo only; restrict origins in production.
public class IncidentController {

    private final IncidentService service;

    public IncidentController(IncidentService service) {
        this.service = service;
    }

    public record CreateIncidentRequest(
            @NotBlank String title,
            String description,
            @NotBlank String serviceName,
            @NotNull Incident.Impact impact,
            @NotNull Incident.Urgency urgency) {
    }

    public record UpdateStatusRequest(@NotNull Incident.Status status) {
    }

    public record IncidentResponse(
            UUID id, String title, String description, String serviceName,
            Incident.Impact impact, Incident.Urgency urgency,
            Incident.Priority priority, Incident.Status status,
            String assignedTeam, String reporter,
            Instant createdAt, Instant slaDeadline, Instant resolvedAt,
            int escalationLevel, boolean slaBreached) {

        static IncidentResponse from(Incident incident, boolean slaBreached) {
            return new IncidentResponse(
                    incident.getId(), incident.getTitle(), incident.getDescription(),
                    incident.getServiceName(), incident.getImpact(), incident.getUrgency(),
                    incident.getPriority(), incident.getStatus(),
                    incident.getAssignedTeam(), incident.getReporter(),
                    incident.getCreatedAt(), incident.getSlaDeadline(),
                    incident.getResolvedAt(), incident.getEscalationLevel(), slaBreached);
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IncidentResponse create(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @Valid @RequestBody CreateIncidentRequest request) {
        DemoAuth.requireRole(userId, roleHeader,
                Role.REQUESTER, Role.AGENT, Role.APPROVER, Role.MANAGER, Role.ADMIN);
        Incident incident = service.create(request.title(), request.description(),
                request.serviceName(), request.impact(), request.urgency(), userId);
        return IncidentResponse.from(incident, service.isBreached(incident, Instant.now()));
    }

    @GetMapping
    public List<IncidentResponse> list(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @RequestParam(required = false) Incident.Status status,
            @RequestParam(required = false) String assignedTeam) {
        DemoAuth.requireRole(userId, roleHeader,
                Role.REQUESTER, Role.AGENT, Role.APPROVER, Role.MANAGER, Role.ADMIN);
        Instant now = Instant.now();
        return service.list(status, assignedTeam).stream()
                .map(i -> IncidentResponse.from(i, service.isBreached(i, now)))
                .toList();
    }

    @GetMapping("/{id}")
    public IncidentResponse get(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id) {
        DemoAuth.requireRole(userId, roleHeader,
                Role.REQUESTER, Role.AGENT, Role.APPROVER, Role.MANAGER, Role.ADMIN);
        Incident incident = service.get(id);
        return IncidentResponse.from(incident, service.isBreached(incident, Instant.now()));
    }

    @PatchMapping("/{id}/status")
    public IncidentResponse updateStatus(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateStatusRequest request) {
        DemoAuth.requireRole(userId, roleHeader, Role.AGENT, Role.MANAGER, Role.ADMIN);
        Incident incident = service.transition(id, request.status());
        return IncidentResponse.from(incident, service.isBreached(incident, Instant.now()));
    }

    /** Runs the SLA escalation sweep; returns incidents whose level rose. */
    @PostMapping("/escalation-check")
    public List<IncidentResponse> escalationCheck(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String roleHeader) {
        DemoAuth.requireRole(userId, roleHeader, Role.AGENT, Role.MANAGER, Role.ADMIN);
        Instant now = Instant.now();
        return service.runEscalationCheck().stream()
                .map(i -> IncidentResponse.from(i, service.isBreached(i, now)))
                .toList();
    }
}

/**
 * Header-based demo authentication shared by the controllers in this
 * package. See the warning on {@link IncidentController}: replace with
 * real auth (Spring Security + OIDC/JWT) for any real deployment.
 */
final class DemoAuth {

    private DemoAuth() {
    }

    /** Returns the caller's role, or throws 401/403. */
    static Role requireRole(String userId, String roleHeader, Role... allowed) {
        if (userId == null || userId.isBlank()
                || roleHeader == null || roleHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Missing X-User-Id / X-User-Role headers (demo auth)");
        }
        Role role;
        try {
            role = Role.valueOf(roleHeader.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Unknown role: " + roleHeader);
        }
        for (Role candidate : allowed) {
            if (candidate == role) {
                return role;
            }
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Role " + role + " may not perform this action");
    }
}
