package com.sahith.incidentplatform.service;

import com.sahith.incidentplatform.domain.Incident.Impact;
import com.sahith.incidentplatform.domain.Incident.Priority;
import com.sahith.incidentplatform.domain.Incident.Urgency;
import java.time.Duration;
import java.time.Instant;

/**
 * Pure priority logic: impact x urgency matrix.
 *
 * <pre>
 *               Urgency
 * Impact     CRITICAL  HIGH  MEDIUM  LOW
 * CRITICAL      P1      P1      P2    P2
 * HIGH          P1      P2      P2    P3
 * MEDIUM        P2      P2      P3    P3
 * LOW           P3      P3      P4    P4
 * </pre>
 *
 * Kept free of Spring/JPA so it can be unit-tested in isolation
 * (see PriorityCalculatorTest).
 */
public final class PriorityCalculator {

    private PriorityCalculator() {
    }

    public static Priority calculate(Impact impact, Urgency urgency) {
        return switch (impact) {
            case CRITICAL -> switch (urgency) {
                case CRITICAL, HIGH -> Priority.P1;
                case MEDIUM, LOW -> Priority.P2;
            };
            case HIGH -> switch (urgency) {
                case CRITICAL -> Priority.P1;
                case HIGH, MEDIUM -> Priority.P2;
                case LOW -> Priority.P3;
            };
            case MEDIUM -> switch (urgency) {
                case CRITICAL, HIGH -> Priority.P2;
                case MEDIUM, LOW -> Priority.P3;
            };
            case LOW -> switch (urgency) {
                case CRITICAL, HIGH -> Priority.P3;
                case MEDIUM, LOW -> Priority.P4;
            };
        };
    }
}

/**
 * Pure SLA policy: deadline per priority, breach detection, and the
 * escalation ladder. Package-private; used by IncidentService and tests
 * in this package.
 */
final class SlaPolicy {

    private SlaPolicy() {
    }

    /** Resolution window per priority. */
    static Duration windowFor(Priority priority) {
        return switch (priority) {
            case P1 -> Duration.ofHours(4);
            case P2 -> Duration.ofHours(8);
            case P3 -> Duration.ofHours(24);
            case P4 -> Duration.ofHours(72);
        };
    }

    static Instant deadline(Instant createdAt, Priority priority) {
        return createdAt.plus(windowFor(priority));
    }

    static boolean isBreached(Instant now, Instant slaDeadline) {
        return now.isAfter(slaDeadline);
    }

    /**
     * Escalation ladder for an open incident:
     * 0 = within 75% of the SLA window,
     * 1 = 75-100% consumed (warn team lead),
     * 2 = breached (page manager),
     * 3 = at least 2x the window elapsed (director / on-call).
     */
    static int escalationLevel(Instant createdAt, Instant slaDeadline, Instant now) {
        Duration window = Duration.between(createdAt, slaDeadline);
        Duration elapsed = Duration.between(createdAt, now);
        if (elapsed.isNegative() || window.isZero() || window.isNegative()) {
            return 0;
        }
        double fraction = (double) elapsed.toMillis() / (double) window.toMillis();
        if (fraction >= 2.0) {
            return 3;
        }
        if (fraction >= 1.0) {
            return 2;
        }
        if (fraction >= 0.75) {
            return 1;
        }
        return 0;
    }
}
