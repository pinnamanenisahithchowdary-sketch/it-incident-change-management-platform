-- IT Incident and Change Management Platform — PostgreSQL schema.
--
-- Applied automatically by docker-compose on first database init
-- (mounted into /docker-entrypoint-initdb.d/). For a local database
-- without Docker, run it manually:
--   psql "$DATABASE_URL" -f db/schema.sql
--
-- The seed rows at the bottom are SAMPLE / DEMO DATA ONLY — invented
-- services, people, and incidents. No employer data.

CREATE TABLE IF NOT EXISTS incidents (
    id               UUID PRIMARY KEY,
    title            VARCHAR(200) NOT NULL,
    description      TEXT,
    service_name     VARCHAR(100) NOT NULL,
    impact           VARCHAR(20)  NOT NULL,
    urgency          VARCHAR(20)  NOT NULL,
    priority         VARCHAR(10)  NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    assigned_team    VARCHAR(100),
    reporter         VARCHAR(100),
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    sla_deadline     TIMESTAMPTZ  NOT NULL,
    resolved_at      TIMESTAMPTZ,
    escalation_level INTEGER      NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_incidents_status_sla
    ON incidents (status, sla_deadline);
CREATE INDEX IF NOT EXISTS idx_incidents_team
    ON incidents (assigned_team);

CREATE TABLE IF NOT EXISTS change_requests (
    id                       UUID PRIMARY KEY,
    title                    VARCHAR(200) NOT NULL,
    description              TEXT,
    service_name             VARCHAR(100) NOT NULL,
    status                   VARCHAR(20)  NOT NULL,
    risk_level               VARCHAR(20)  NOT NULL,
    requested_by             VARCHAR(100),
    impact_score             INTEGER      NOT NULL,
    complexity_score         INTEGER      NOT NULL,
    reversible               BOOLEAN      NOT NULL,
    touches_production_data  BOOLEAN      NOT NULL,
    rollback_plan            TEXT,
    scheduled_start          TIMESTAMPTZ,
    scheduled_end            TIMESTAMPTZ,
    deployed_at              TIMESTAMPTZ,
    rolled_back_at           TIMESTAMPTZ,
    created_at               TIMESTAMPTZ  NOT NULL,
    updated_at               TIMESTAMPTZ  NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_changes_status_created
    ON change_requests (status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_changes_service_status
    ON change_requests (service_name, status);

-- One row per approval/rejection decision (JPA @ElementCollection).
CREATE TABLE IF NOT EXISTS change_approvals (
    change_request_id UUID NOT NULL REFERENCES change_requests (id),
    approver          VARCHAR(100),
    approver_role     VARCHAR(20),
    decision          VARCHAR(20),
    decided_at        TIMESTAMPTZ
);

-- ---------------------------------------------------------------------------
-- SAMPLE SEED DATA (demo only). Timestamps are relative to first init so
-- the dashboard shows a realistic mix of SLA states.
-- ---------------------------------------------------------------------------

INSERT INTO incidents (
    id, title, description, service_name, impact, urgency, priority, status,
    assigned_team, reporter, created_at, updated_at, sla_deadline,
    resolved_at, escalation_level
) VALUES
    ('11111111-1111-1111-1111-111111111111',
     'Sample: checkout errors spiking',
     'Demo incident seeded for the portfolio dashboard.',
     'payments-api', 'CRITICAL', 'HIGH', 'P1', 'IN_PROGRESS',
     'Payments Platform', 'demo-reporter',
     NOW() - INTERVAL '1 hour', NOW() - INTERVAL '1 hour',
     NOW() + INTERVAL '3 hours', NULL, 0),
    ('22222222-2222-2222-2222-222222222222',
     'Sample: SSO login latency',
     'Demo incident that has breached its SLA, to show escalation state.',
     'identity-service', 'HIGH', 'HIGH', 'P2', 'ASSIGNED',
     'Identity & Access', 'demo-reporter',
     NOW() - INTERVAL '10 hours', NOW() - INTERVAL '10 hours',
     NOW() - INTERVAL '2 hours', NULL, 2),
    ('33333333-3333-3333-3333-333333333333',
     'Sample: nightly report delayed',
     'Demo low-priority incident.',
     'data-warehouse', 'LOW', 'MEDIUM', 'P4', 'ASSIGNED',
     'Data Platform', 'demo-reporter',
     NOW() - INTERVAL '5 hours', NOW() - INTERVAL '5 hours',
     NOW() + INTERVAL '67 hours', NULL, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO change_requests (
    id, title, description, service_name, status, risk_level, requested_by,
    impact_score, complexity_score, reversible, touches_production_data,
    rollback_plan, scheduled_start, scheduled_end, deployed_at,
    rolled_back_at, created_at, updated_at
) VALUES
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
     'Sample: rotate payments API keys',
     'Demo high-risk change awaiting a second approval including a manager.',
     'payments-api', 'PENDING_APPROVAL', 'HIGH', 'demo-engineer',
     4, 3, TRUE, TRUE,
     'Restore previous keys from the secrets manager and redeploy.',
     NULL, NULL, NULL, NULL, NOW() - INTERVAL '2 hours', NOW() - INTERVAL '2 hours'),
    ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
     'Sample: bump dashboard cache TTL',
     'Demo low-risk change, already approved.',
     'internal-dashboard', 'APPROVED', 'LOW', 'demo-engineer',
     1, 1, TRUE, FALSE,
     'Revert the config value.',
     NULL, NULL, NULL, NULL, NOW() - INTERVAL '1 day', NOW() - INTERVAL '1 day')
ON CONFLICT (id) DO NOTHING;

INSERT INTO change_approvals (change_request_id, approver, approver_role, decision, decided_at)
SELECT 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'demo-approver', 'APPROVER', 'APPROVED', NOW() - INTERVAL '1 hour'
WHERE NOT EXISTS (
    SELECT 1 FROM change_approvals
    WHERE change_request_id = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'
);

INSERT INTO change_approvals (change_request_id, approver, approver_role, decision, decided_at)
SELECT 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'demo-approver', 'APPROVER', 'APPROVED', NOW() - INTERVAL '20 hours'
WHERE NOT EXISTS (
    SELECT 1 FROM change_approvals
    WHERE change_request_id = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'
);
