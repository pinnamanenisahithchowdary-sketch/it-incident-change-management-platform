# IT Incident and Change Management Platform

[![CI](https://github.com/pinnamanenisahithchowdary-sketch/it-incident-change-management-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/pinnamanenisahithchowdary-sketch/it-incident-change-management-platform/actions/workflows/ci.yml)

**Product problem:** When a production service breaks, operations teams need
the incident routed to the right owner, prioritized consistently, and
escalated before its SLA is missed. Production changes need the same clarity:
risk, approvals, scheduling, and rollback must be visible before deployment.

**What I built:** A from-scratch portfolio implementation by
**Sahith Chowdary Pinnamaneni** (AI Software Engineer at Plaid,
ex-Goldman Sachs) of an internal IT operations platform covering incident
lifecycle management, SLA tracking, automated escalation, and production
change approvals with risk-based policies.

**Impact in this implementation:** Priority is calculated from impact and
urgency instead of being set manually, service ownership drives routing,
SLA consumption drives escalation, and higher-risk changes require stronger
approval and rollback planning. Technologies come last: Java, Spring Boot,
React, TypeScript, and PostgreSQL.

> **Honest scope:** This is a portfolio/demo project written from scratch.
> It contains only invented sample data (seeded services, people, and
> incidents) and no employer code or data. Authentication is a documented
> header-based demo stub, not production auth: see
> [Limitations](#limitations--roadmap).

## Why this was published on GitHub later

This project was already part of my resume and portfolio work, but it was not
previously published in a public GitHub repository. I am adding it now to
consolidate my projects in one place for recruiters and hiring managers to
review. This repository is a clean, from-scratch portfolio implementation of
the project described on my resume, using only sample or synthetic data and
no employer code or data.

## Features

**Incidents**
- Lifecycle: `NEW → ASSIGNED → IN_PROGRESS → RESOLVED → CLOSED`
  (with `ON_HOLD` and reopening); invalid transitions are rejected with 409.
- **Priority calculation** from an impact × urgency matrix (P1-P4):
  clients never set priority directly.
- **Service-based routing**: the affected service name maps to an owning
  team (e.g. `payments-*` → Payments Platform, `identity-*`/`auth-*` →
  Identity & Access), defaulting to the Service Desk queue.
- **SLA tracking**: deadline derived from priority (P1 4h, P2 8h, P3 24h,
  P4 72h); breach state computed on every read.
- **Automated escalation**: a sweep recomputes escalation level from SLA
  consumption: 75% consumed warns the team lead (level 1), breach pages
  the manager (level 2), 2× the window escalates to director/on-call
  (level 3).

**Change requests**
- **Risk assessment** from impact/complexity scores (1-5 each), +2 for
  touching production data, +2 if not reversible → LOW / MEDIUM / HIGH /
  CRITICAL. HIGH and CRITICAL changes must include a rollback plan.
- **Approval policies** by risk: LOW/MEDIUM need 1 approval; HIGH needs
  2 approvals including a manager; CRITICAL needs 3 including a manager
  and an admin. Self-approval and duplicate decisions are rejected.
- **Deployment scheduling** with overlap detection per service, so two
  changes can't be scheduled onto the same service at the same time.
- **Rollback tracking**: deploy and rollback timestamps are recorded, and
  every approval/rejection decision is kept for audit.

**Platform**
- REST APIs (Spring Boot 3, Java 17) over a relational PostgreSQL model
  (JPA entities + Spring Data repositories).
- Role-based authorization on every endpoint (demo header auth, below).
- React + TypeScript dashboard: incident/change lists, create forms,
  SLA/priority/risk badges, and one-click lifecycle actions.

## Architecture

```mermaid
flowchart LR
    subgraph Browser
        UI[React + TypeScript dashboard<br/>Vite, port 5173]
    end
    subgraph Backend["Spring Boot 3 / Java 17 (port 8080)"]
        IC[IncidentController]
        CC[ChangeController]
        IS[IncidentService<br/>routing · lifecycle · escalation]
        CS[ChangeService<br/>risk · approvals · scheduling]
        PC[PriorityCalculator + SlaPolicy<br/>pure logic, unit-tested]
        IC --> IS --> PC
        CC --> CS
    end
    DB[(PostgreSQL 16<br/>incidents · change_requests<br/>change_approvals)]
    UI -->|REST + X-User-Id / X-User-Role| IC
    UI -->|REST + X-User-Id / X-User-Role| CC
    IS -->|Spring Data JPA| DB
    CS -->|Spring Data JPA| DB
```

Design notes:
- Priority, SLA, risk, and approval rules live in the service layer /
  pure-logic classes, never in controllers or clients, so the rules can't
  be bypassed by a crafted request.
- `PriorityCalculator` and `SlaPolicy` have no Spring/JPA dependencies and
  are covered by plain JUnit tests.
- Errors use HTTP semantics: 401 missing/unknown demo identity,
  403 role not allowed (or self-approval), 404 unknown id,
  409 invalid state transition / scheduling conflict / duplicate decision.

## Tech stack

| Layer    | Technology                                             |
|----------|--------------------------------------------------------|
| Backend  | Java 17, Spring Boot 3.3 (Web, Data JPA, Validation)    |
| Database | PostgreSQL 16                                          |
| Frontend | React 18, TypeScript, Vite                             |
| Tooling  | Maven, Docker / Docker Compose, JUnit 5                |

## Project structure

```
.
├── docker-compose.yml          # postgres + backend + frontend
├── db/
│   └── schema.sql              # tables, indexes, labeled sample seed data
├── backend/
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/
│       ├── main/java/com/sahith/incidentplatform/
│       │   ├── IncidentPlatformApplication.java
│       │   ├── domain/         # Incident, ChangeRequest, Role (JPA entities)
│       │   ├── repository/     # Spring Data repositories
│       │   ├── service/        # lifecycle, routing, SLA, risk, approvals
│       │   └── web/            # REST controllers + demo auth
│       ├── main/resources/application.yml
│       └── test/java/.../service/PriorityCalculatorTest.java
└── frontend/
    ├── package.json / tsconfig.json / vite.config.ts / index.html
    ├── Dockerfile
    └── src/
        ├── main.tsx            # entry point
        ├── App.tsx             # dashboard UI
        ├── api.ts              # typed API client
        └── types.ts            # API types mirroring backend DTOs
```

## Setup

### Option A: Docker Compose (recommended)

Prerequisite: Docker with Compose.

```bash
docker compose up --build
```

- Dashboard: http://localhost:5173
- API: http://localhost:8080/api/incidents
- PostgreSQL: localhost:5432 (demo credentials in `docker-compose.yml`)

On first start, `db/schema.sql` creates the tables and inserts clearly
labeled sample data. To reset the demo data, run
`docker compose down -v` and start again.

### Option B: Run locally

Prerequisites: JDK 17+, Maven, Node 20+, and a local PostgreSQL.

```bash
# 1. Database: create it and apply the schema (includes sample seed data)
createdb incident_platform
psql -d incident_platform -f db/schema.sql

# 2. Backend (env vars optional; demo defaults in application.yml)
cd backend
DB_URL=jdbc:postgresql://localhost:5432/incident_platform \
DB_USERNAME=incident_app DB_PASSWORD=incident_demo_password \
mvn spring-boot:run

# 3. Frontend (separate terminal)
cd frontend
npm install
npm run dev          # http://localhost:5173
```

Run the backend unit tests with `cd backend && mvn test`.

## API endpoints

All endpoints require the demo identity headers `X-User-Id` and
`X-User-Role` (see [Roles](#roles)). Example:

```bash
curl -H "X-User-Id: sahith" -H "X-User-Role: AGENT" \
     http://localhost:8080/api/incidents
```

### Incidents

| Method | Path                              | Roles                    | Description                                  |
|--------|-----------------------------------|--------------------------|----------------------------------------------|
| POST   | `/api/incidents`                  | any                      | Report incident (priority/SLA/team derived)  |
| GET    | `/api/incidents?status=&assignedTeam=` | any                 | List, earliest SLA deadline first            |
| GET    | `/api/incidents/{id}`             | any                      | Fetch one incident                           |
| PATCH  | `/api/incidents/{id}/status`      | AGENT, MANAGER, ADMIN    | Lifecycle transition                         |
| POST   | `/api/incidents/escalation-check` | AGENT, MANAGER, ADMIN    | Run SLA escalation sweep                     |

### Change requests

| Method | Path                          | Roles                    | Description                                   |
|--------|-------------------------------|--------------------------|-----------------------------------------------|
| POST   | `/api/changes`                | REQUESTER, AGENT, MANAGER, ADMIN | Submit change (risk derived)          |
| GET    | `/api/changes?status=`        | any                      | List, newest first                            |
| GET    | `/api/changes/{id}`           | any                      | Fetch one change                              |
| POST   | `/api/changes/{id}/approve`   | APPROVER, MANAGER, ADMIN | Approve (policy checked)                      |
| POST   | `/api/changes/{id}/reject`    | APPROVER, MANAGER, ADMIN | Reject                                        |
| POST   | `/api/changes/{id}/schedule`  | AGENT, MANAGER, ADMIN    | Schedule deployment window (overlap-checked)  |
| POST   | `/api/changes/{id}/deploy`    | AGENT, MANAGER, ADMIN    | Mark deployed                                 |
| POST   | `/api/changes/{id}/rollback`  | AGENT, MANAGER, ADMIN    | Mark rolled back                              |

## Roles

| Role      | Can do                                                                 |
|-----------|------------------------------------------------------------------------|
| REQUESTER | Report incidents, request changes, view everything                     |
| AGENT     | + work incidents, run escalation check, schedule/deploy/roll back     |
| APPROVER  | + approve/reject changes                                               |
| MANAGER   | Agent + approver; required approver for HIGH/CRITICAL changes          |
| ADMIN     | Full access; required approver for CRITICAL changes                    |

> **Demo auth warning:** the role is taken from the `X-User-Role` header,
> so any client can claim any role. This exists only to demonstrate the
> authorization rules locally. A real deployment must replace it with
> verified authentication (e.g. Spring Security + OIDC/JWT) and derive
> roles from the identity provider.

## Limitations / roadmap

- **Demo header auth** (above) and permissive CORS: both flagged in code.
- Escalation is triggered via the API endpoint; wiring it to a scheduler
  (`@Scheduled`/cron) plus notifications (email/Slack/pager) is the
  natural next step.
- Schema is applied from `db/schema.sql` with Hibernate `ddl-auto: update`
  for demo convenience; production would use Flyway/Liquibase migrations
  with `ddl-auto: validate`.
- No pagination, search, attachments, comments/work notes, or audit log
  beyond approval decisions yet.
- Frontend is a single-page dashboard without client-side routing or
  component tests; backend tests cover the pure priority/SLA logic.
- Possible extensions: maintenance windows / freeze periods in scheduling,
  per-team SLA calendars (business hours), incident-change linking
  ("which change caused this incident?"), and metrics dashboards
  (MTTR, SLA attainment, change failure rate).
