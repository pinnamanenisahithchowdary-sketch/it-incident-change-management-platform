package com.sahith.incidentplatform.domain;

/**
 * Roles used for authorization decisions.
 *
 * <p>In this demo the role arrives via the {@code X-User-Role} header
 * (see the web layer). A production system would derive it from a verified
 * identity provider token instead of trusting a client-supplied header.
 */
public enum Role {
    /** Raises incidents and requests changes. */
    REQUESTER,
    /** Works incidents; schedules, deploys, and rolls back changes. */
    AGENT,
    /** Approves or rejects change requests. */
    APPROVER,
    /** Approves changes (required for high-risk changes); manages incidents. */
    MANAGER,
    /** Full access, including being a required approver for critical changes. */
    ADMIN
}
