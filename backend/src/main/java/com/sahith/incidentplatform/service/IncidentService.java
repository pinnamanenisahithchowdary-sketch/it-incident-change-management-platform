package com.sahith.incidentplatform.service;

import com.sahith.incidentplatform.domain.Incident;
import com.sahith.incidentplatform.repository.IncidentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Incident lifecycle: creation with derived priority/SLA/routing,
 * status transitions, and SLA breach escalation.
 */
@Service
public class IncidentService {

    /**
     * Service-based routing rules: if the affected service name contains
     * the keyword, the incident is routed to that team. First match wins;
     * anything unmatched goes to the Service Desk queue.
     */
    private static final List<Map.Entry<String, String>> ROUTING_RULES = List.of(
            Map.entry("payment", "Payments Platform"),
            Map.entry("billing", "Payments Platform"),
            Map.entry("identity", "Identity & Access"),
            Map.entry("auth", "Identity & Access"),
            Map.entry("database", "Data Platform"),
            Map.entry("data", "Data Platform"),
            Map.entry("network", "Network Operations"),
            Map.entry("vpn", "Network Operations"));

    private static final String DEFAULT_TEAM = "Service Desk";

    /** Allowed lifecycle transitions. CLOSED is terminal. */
    private static final Map<Incident.Status, List<Incident.Status>> TRANSITIONS = Map.of(
            Incident.Status.NEW,
                List.of(Incident.Status.ASSIGNED, Incident.Status.IN_PROGRESS),
            Incident.Status.ASSIGNED,
                List.of(Incident.Status.IN_PROGRESS, Incident.Status.ON_HOLD),
            Incident.Status.IN_PROGRESS,
                List.of(Incident.Status.ON_HOLD, Incident.Status.RESOLVED),
            Incident.Status.ON_HOLD,
                List.of(Incident.Status.IN_PROGRESS),
            Incident.Status.RESOLVED,
                List.of(Incident.Status.CLOSED, Incident.Status.IN_PROGRESS),
            Incident.Status.CLOSED,
                List.of());

    private final IncidentRepository repository;

    public IncidentService(IncidentRepository repository) {
        this.repository = repository;
    }

    static String routeForService(String serviceName) {
        String normalized = serviceName.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> rule : ROUTING_RULES) {
            if (normalized.contains(rule.getKey())) {
                return rule.getValue();
            }
        }
        return DEFAULT_TEAM;
    }

    @Transactional
    public Incident create(String title, String description, String serviceName,
                           Incident.Impact impact, Incident.Urgency urgency,
                           String reporter) {
        Instant now = Instant.now();
        Incident.Priority priority = PriorityCalculator.calculate(impact, urgency);
        Incident incident = new Incident(
                title, description, serviceName, impact, urgency, priority,
                routeForService(serviceName), reporter,
                now, SlaPolicy.deadline(now, priority));
        return repository.save(incident);
    }

    @Transactional(readOnly = true)
    public List<Incident> list(Incident.Status status, String assignedTeam) {
        if (status != null) {
            return repository.findByStatusOrderBySlaDeadlineAsc(status);
        }
        if (assignedTeam != null && !assignedTeam.isBlank()) {
            return repository.findByAssignedTeamOrderBySlaDeadlineAsc(assignedTeam);
        }
        return repository.findAllByOrderBySlaDeadlineAsc();
    }

    @Transactional(readOnly = true)
    public Incident get(UUID id) {
        return repository.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Incident not found: " + id));
    }

    @Transactional
    public Incident transition(UUID id, Incident.Status target) {
        Incident incident = get(id);
        List<Incident.Status> allowed = TRANSITIONS.getOrDefault(incident.getStatus(), List.of());
        if (!allowed.contains(target)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Cannot move incident from " + incident.getStatus() + " to " + target
                            + "; allowed: " + allowed);
        }
        incident.setStatus(target);
        if (target == Incident.Status.RESOLVED) {
            incident.setResolvedAt(Instant.now());
        } else if (target == Incident.Status.IN_PROGRESS
                && incident.getResolvedAt() != null) {
            // Reopened after resolution.
            incident.setResolvedAt(null);
        }
        return repository.save(incident);
    }

    /** True if the incident is still open past its SLA deadline. */
    public boolean isBreached(Incident incident, Instant now) {
        return incident.getStatus().isOpen()
                && SlaPolicy.isBreached(now, incident.getSlaDeadline());
    }

    /**
     * Automated escalation sweep: recomputes the escalation level of every
     * open incident from how much of its SLA window has elapsed and
     * persists any increase. Intended to be called on a schedule (cron /
     * Spring @Scheduled) or manually via the API; returns the incidents
     * whose level changed so callers can notify the right people.
     */
    @Transactional
    public List<Incident> runEscalationCheck() {
        Instant now = Instant.now();
        List<Incident> open = repository.findByStatusInOrderBySlaDeadlineAsc(List.of(
                Incident.Status.NEW, Incident.Status.ASSIGNED,
                Incident.Status.IN_PROGRESS, Incident.Status.ON_HOLD));
        List<Incident> escalated = open.stream()
                .filter(incident -> {
                    int level = SlaPolicy.escalationLevel(
                            incident.getCreatedAt(), incident.getSlaDeadline(), now);
                    if (level > incident.getEscalationLevel()) {
                        incident.setEscalationLevel(level);
                        return true;
                    }
                    return false;
                })
                .toList();
        repository.saveAll(escalated);
        return escalated;
    }
}
