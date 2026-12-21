package com.sahith.incidentplatform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sahith.incidentplatform.domain.Incident.Impact;
import com.sahith.incidentplatform.domain.Incident.Priority;
import com.sahith.incidentplatform.domain.Incident.Urgency;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the pure priority/SLA logic. No Spring context or
 * database needed: run with {@code mvn test}.
 */
class PriorityCalculatorTest {

    @Test
    void criticalImpactAndUrgencyIsP1() {
        assertEquals(Priority.P1,
                PriorityCalculator.calculate(Impact.CRITICAL, Urgency.CRITICAL));
        assertEquals(Priority.P1,
                PriorityCalculator.calculate(Impact.CRITICAL, Urgency.HIGH));
        assertEquals(Priority.P1,
                PriorityCalculator.calculate(Impact.HIGH, Urgency.CRITICAL));
    }

    @Test
    void midRangeCombinationsAreP2AndP3() {
        assertEquals(Priority.P2,
                PriorityCalculator.calculate(Impact.CRITICAL, Urgency.MEDIUM));
        assertEquals(Priority.P2,
                PriorityCalculator.calculate(Impact.HIGH, Urgency.HIGH));
        assertEquals(Priority.P2,
                PriorityCalculator.calculate(Impact.MEDIUM, Urgency.CRITICAL));
        assertEquals(Priority.P3,
                PriorityCalculator.calculate(Impact.HIGH, Urgency.LOW));
        assertEquals(Priority.P3,
                PriorityCalculator.calculate(Impact.MEDIUM, Urgency.MEDIUM));
        assertEquals(Priority.P3,
                PriorityCalculator.calculate(Impact.LOW, Urgency.CRITICAL));
    }

    @Test
    void lowImpactAndUrgencyIsP4() {
        assertEquals(Priority.P4,
                PriorityCalculator.calculate(Impact.LOW, Urgency.LOW));
        assertEquals(Priority.P4,
                PriorityCalculator.calculate(Impact.LOW, Urgency.MEDIUM));
    }

    @Test
    void slaDeadlineAddsPriorityWindow() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        assertEquals(created.plus(Duration.ofHours(4)),
                SlaPolicy.deadline(created, Priority.P1));
        assertEquals(created.plus(Duration.ofHours(8)),
                SlaPolicy.deadline(created, Priority.P2));
        assertEquals(created.plus(Duration.ofHours(24)),
                SlaPolicy.deadline(created, Priority.P3));
        assertEquals(created.plus(Duration.ofHours(72)),
                SlaPolicy.deadline(created, Priority.P4));
    }

    @Test
    void breachOnlyAfterDeadline() {
        Instant deadline = Instant.parse("2026-01-01T04:00:00Z");
        assertFalse(SlaPolicy.isBreached(deadline.minusSeconds(1), deadline));
        assertFalse(SlaPolicy.isBreached(deadline, deadline));
        assertTrue(SlaPolicy.isBreached(deadline.plusSeconds(1), deadline));
    }

    @Test
    void escalationLadderFollowsSlaConsumption() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        Instant deadline = SlaPolicy.deadline(created, Priority.P1); // +4h
        assertEquals(0, SlaPolicy.escalationLevel(
                created, deadline, created.plus(Duration.ofHours(1))));
        assertEquals(1, SlaPolicy.escalationLevel(
                created, deadline, created.plus(Duration.ofHours(3))));   // 75%
        assertEquals(2, SlaPolicy.escalationLevel(
                created, deadline, created.plus(Duration.ofHours(5))));   // breached
        assertEquals(3, SlaPolicy.escalationLevel(
                created, deadline, created.plus(Duration.ofHours(8))));   // 2x window
    }
}
