import { useCallback, useEffect, useState } from 'react';
import { api, type DemoAuth } from './api';
import type {
  ChangeRequest,
  Impact,
  Incident,
  IncidentStatus,
  Role,
  Urgency,
} from './types';

const ROLES: Role[] = ['REQUESTER', 'AGENT', 'APPROVER', 'MANAGER', 'ADMIN'];
const LEVELS: Impact[] = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW'];

/** Next lifecycle step offered as a one-click action, if any. */
const NEXT_STATUS: Partial<Record<IncidentStatus, IncidentStatus>> = {
  NEW: 'IN_PROGRESS',
  ASSIGNED: 'IN_PROGRESS',
  IN_PROGRESS: 'RESOLVED',
  ON_HOLD: 'IN_PROGRESS',
  RESOLVED: 'CLOSED',
};

function slaBadge(incident: Incident): { label: string; className: string } {
  if (incident.status === 'RESOLVED' || incident.status === 'CLOSED') {
    return { label: 'SLA closed', className: 'badge badge-muted' };
  }
  if (incident.slaBreached) {
    return {
      label: `SLA breached · escalation ${incident.escalationLevel}`,
      className: 'badge badge-danger',
    };
  }
  const hoursLeft =
    (new Date(incident.slaDeadline).getTime() - Date.now()) / 3_600_000;
  if (hoursLeft <= 2) {
    return { label: `SLA due in ${hoursLeft.toFixed(1)}h`, className: 'badge badge-warn' };
  }
  return { label: `SLA due in ${hoursLeft.toFixed(0)}h`, className: 'badge badge-ok' };
}

export default function App() {
  const [auth, setAuth] = useState<DemoAuth>({ userId: 'sahith', role: 'AGENT' });
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [changes, setChanges] = useState<ChangeRequest[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  // Incident form
  const [incTitle, setIncTitle] = useState('');
  const [incService, setIncService] = useState('payments-api');
  const [impact, setImpact] = useState<Impact>('HIGH');
  const [urgency, setUrgency] = useState<Urgency>('HIGH');

  // Change form
  const [chgTitle, setChgTitle] = useState('');
  const [chgService, setChgService] = useState('payments-api');
  const [impactScore, setImpactScore] = useState(3);
  const [complexityScore, setComplexityScore] = useState(3);
  const [reversible, setReversible] = useState(true);
  const [touchesData, setTouchesData] = useState(false);
  const [rollbackPlan, setRollbackPlan] = useState('');

  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const [incidentList, changeList] = await Promise.all([
        api.listIncidents(auth),
        api.listChanges(auth),
      ]);
      setIncidents(incidentList);
      setChanges(changeList);
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load data');
    } finally {
      setLoading(false);
    }
  }, [auth]);

  useEffect(() => {
    void refresh();
  }, [refresh]);

  /** Runs an action, surfaces errors, then reloads both lists. */
  const act = async (action: () => Promise<unknown>) => {
    try {
      await action();
      await refresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Action failed');
    }
  };

  const submitIncident = () =>
    act(async () => {
      await api.createIncident(auth, {
        title: incTitle,
        serviceName: incService,
        impact,
        urgency,
      });
      setIncTitle('');
    });

  const submitChange = () =>
    act(async () => {
      await api.createChange(auth, {
        title: chgTitle,
        serviceName: chgService,
        impactScore,
        complexityScore,
        reversible,
        touchesProductionData: touchesData,
        rollbackPlan: rollbackPlan || undefined,
      });
      setChgTitle('');
      setRollbackPlan('');
    });

  const scheduleTomorrow = (change: ChangeRequest) => {
    const start = new Date(Date.now() + 24 * 3_600_000);
    const end = new Date(start.getTime() + 2 * 3_600_000);
    return act(() => api.scheduleChange(auth, change.id, start, end));
  };

  return (
    <main className="page">
      <header>
        <h1>IT Incident &amp; Change Management</h1>
        <p className="subtitle">
          Portfolio demo: sample data only. Identity below is sent as demo
          headers (X-User-Id / X-User-Role), not real authentication.
        </p>
        <div className="auth-bar">
          <label>
            User ID{' '}
            <input
              value={auth.userId}
              onChange={(e) => setAuth({ ...auth, userId: e.target.value })}
            />
          </label>
          <label>
            Role{' '}
            <select
              value={auth.role}
              onChange={(e) => setAuth({ ...auth, role: e.target.value as Role })}
            >
              {ROLES.map((role) => (
                <option key={role} value={role}>
                  {role}
                </option>
              ))}
            </select>
          </label>
          <button onClick={() => void refresh()} disabled={loading}>
            {loading ? 'Loading…' : 'Refresh'}
          </button>
          <button onClick={() => act(() => api.runEscalationCheck(auth))}>
            Run escalation check
          </button>
        </div>
        {error && <p className="error">{error}</p>}
      </header>

      <section>
        <h2>Incidents</h2>
        <div className="form-row">
          <input
            placeholder="Incident title"
            value={incTitle}
            onChange={(e) => setIncTitle(e.target.value)}
          />
          <input
            placeholder="Service (e.g. payments-api)"
            value={incService}
            onChange={(e) => setIncService(e.target.value)}
          />
          <label>
            Impact{' '}
            <select value={impact} onChange={(e) => setImpact(e.target.value as Impact)}>
              {LEVELS.map((level) => (
                <option key={level} value={level}>
                  {level}
                </option>
              ))}
            </select>
          </label>
          <label>
            Urgency{' '}
            <select
              value={urgency}
              onChange={(e) => setUrgency(e.target.value as Urgency)}
            >
              {LEVELS.map((level) => (
                <option key={level} value={level}>
                  {level}
                </option>
              ))}
            </select>
          </label>
          <button onClick={submitIncident} disabled={!incTitle.trim()}>
            Report incident
          </button>
        </div>

        {incidents.length === 0 && <p>No incidents yet.</p>}
        <ul className="cards">
          {incidents.map((incident) => {
            const badge = slaBadge(incident);
            const next = NEXT_STATUS[incident.status];
            return (
              <li key={incident.id} className="card">
                <div className="card-head">
                  <strong>{incident.title}</strong>
                  <span className={`badge badge-${incident.priority.toLowerCase()}`}>
                    {incident.priority}
                  </span>
                  <span className={badge.className}>{badge.label}</span>
                </div>
                <p>
                  {incident.serviceName} → {incident.assignedTeam ?? 'unassigned'} ·{' '}
                  {incident.status} · reported by {incident.reporter ?? 'unknown'}
                </p>
                <p className="muted">
                  Created {new Date(incident.createdAt).toLocaleString()} · SLA
                  deadline {new Date(incident.slaDeadline).toLocaleString()}
                </p>
                {next && (
                  <button
                    onClick={() =>
                      act(() => api.updateIncidentStatus(auth, incident.id, next))
                    }
                  >
                    Move to {next}
                  </button>
                )}
              </li>
            );
          })}
        </ul>
      </section>

      <section>
        <h2>Change Requests</h2>
        <div className="form-row">
          <input
            placeholder="Change title"
            value={chgTitle}
            onChange={(e) => setChgTitle(e.target.value)}
          />
          <input
            placeholder="Service"
            value={chgService}
            onChange={(e) => setChgService(e.target.value)}
          />
          <label>
            Impact (1-5){' '}
            <input
              type="number"
              min={1}
              max={5}
              value={impactScore}
              onChange={(e) => setImpactScore(Number(e.target.value))}
            />
          </label>
          <label>
            Complexity (1-5){' '}
            <input
              type="number"
              min={1}
              max={5}
              value={complexityScore}
              onChange={(e) => setComplexityScore(Number(e.target.value))}
            />
          </label>
          <label>
            <input
              type="checkbox"
              checked={reversible}
              onChange={(e) => setReversible(e.target.checked)}
            />{' '}
            Reversible
          </label>
          <label>
            <input
              type="checkbox"
              checked={touchesData}
              onChange={(e) => setTouchesData(e.target.checked)}
            />{' '}
            Touches production data
          </label>
          <input
            placeholder="Rollback plan (required for high risk)"
            value={rollbackPlan}
            onChange={(e) => setRollbackPlan(e.target.value)}
          />
          <button onClick={submitChange} disabled={!chgTitle.trim()}>
            Request change
          </button>
        </div>

        {changes.length === 0 && <p>No change requests yet.</p>}
        <ul className="cards">
          {changes.map((change) => (
            <li key={change.id} className="card">
              <div className="card-head">
                <strong>{change.title}</strong>
                <span className={`badge badge-risk-${change.riskLevel.toLowerCase()}`}>
                  {change.riskLevel} risk
                </span>
                <span className="badge badge-muted">{change.status}</span>
              </div>
              <p>
                {change.serviceName} · requested by {change.requestedBy ?? 'unknown'} ·{' '}
                {change.approvals.filter((a) => a.decision === 'APPROVED').length}{' '}
                approval(s)
                {change.approvals.length > 0 &&
                  ` (${change.approvals
                    .map((a) => `${a.approver}:${a.approverRole}`)
                    .join(', ')})`}
              </p>
              {change.scheduledStart && (
                <p className="muted">
                  Scheduled {new Date(change.scheduledStart).toLocaleString()} to {' '}
                  {change.scheduledEnd &&
                    new Date(change.scheduledEnd).toLocaleString()}
                </p>
              )}
              {change.deployedAt && (
                <p className="muted">
                  Deployed {new Date(change.deployedAt).toLocaleString()}
                  {change.rolledBackAt &&
                    ` · rolled back ${new Date(change.rolledBackAt).toLocaleString()}`}
                </p>
              )}
              <div className="actions">
                {change.status === 'PENDING_APPROVAL' && (
                  <>
                    <button onClick={() => act(() => api.approveChange(auth, change.id))}>
                      Approve
                    </button>
                    <button onClick={() => act(() => api.rejectChange(auth, change.id))}>
                      Reject
                    </button>
                  </>
                )}
                {change.status === 'APPROVED' && (
                  <button onClick={() => scheduleTomorrow(change)}>
                    Schedule (tomorrow, 2h)
                  </button>
                )}
                {change.status === 'SCHEDULED' && (
                  <button onClick={() => act(() => api.deployChange(auth, change.id))}>
                    Deploy
                  </button>
                )}
                {change.status === 'DEPLOYED' && (
                  <button onClick={() => act(() => api.rollbackChange(auth, change.id))}>
                    Roll back
                  </button>
                )}
              </div>
            </li>
          ))}
        </ul>
      </section>
    </main>
  );
}
