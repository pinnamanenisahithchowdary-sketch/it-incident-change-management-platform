import type {
  ChangeRequest,
  CreateChangePayload,
  CreateIncidentPayload,
  Incident,
  IncidentStatus,
  Role,
} from './types';

// Vite exposes VITE_* env vars; fall back to the local backend default.
// (Cast avoids needing a vite-env.d.ts declaration file.)
const env = (import.meta as unknown as { env?: Record<string, string | undefined> }).env;
const API_BASE = env?.VITE_API_BASE_URL ?? 'http://localhost:8080';

export interface DemoAuth {
  userId: string;
  role: Role;
}

/**
 * Typed API client. Identity is sent as X-User-Id / X-User-Role headers —
 * this is the backend's documented DEMO auth, not real authentication.
 * A production client would send an OIDC access token instead.
 */
async function request<T>(
  auth: DemoAuth,
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      'X-User-Id': auth.userId,
      'X-User-Role': auth.role,
      ...(init.headers ?? {}),
    },
  });
  if (!response.ok) {
    let detail = response.statusText;
    try {
      const body = (await response.json()) as { message?: string };
      if (body.message) detail = body.message;
    } catch {
      // Non-JSON error body; keep the status text.
    }
    throw new Error(`${response.status}: ${detail}`);
  }
  return (await response.json()) as T;
}

export const api = {
  listIncidents: (auth: DemoAuth) => request<Incident[]>(auth, '/api/incidents'),

  createIncident: (auth: DemoAuth, payload: CreateIncidentPayload) =>
    request<Incident>(auth, '/api/incidents', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  updateIncidentStatus: (auth: DemoAuth, id: string, status: IncidentStatus) =>
    request<Incident>(auth, `/api/incidents/${id}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status }),
    }),

  runEscalationCheck: (auth: DemoAuth) =>
    request<Incident[]>(auth, '/api/incidents/escalation-check', { method: 'POST' }),

  listChanges: (auth: DemoAuth) => request<ChangeRequest[]>(auth, '/api/changes'),

  createChange: (auth: DemoAuth, payload: CreateChangePayload) =>
    request<ChangeRequest>(auth, '/api/changes', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  approveChange: (auth: DemoAuth, id: string) =>
    request<ChangeRequest>(auth, `/api/changes/${id}/approve`, { method: 'POST' }),

  rejectChange: (auth: DemoAuth, id: string) =>
    request<ChangeRequest>(auth, `/api/changes/${id}/reject`, { method: 'POST' }),

  scheduleChange: (auth: DemoAuth, id: string, start: Date, end: Date) =>
    request<ChangeRequest>(auth, `/api/changes/${id}/schedule`, {
      method: 'POST',
      body: JSON.stringify({
        scheduledStart: start.toISOString(),
        scheduledEnd: end.toISOString(),
      }),
    }),

  deployChange: (auth: DemoAuth, id: string) =>
    request<ChangeRequest>(auth, `/api/changes/${id}/deploy`, { method: 'POST' }),

  rollbackChange: (auth: DemoAuth, id: string) =>
    request<ChangeRequest>(auth, `/api/changes/${id}/rollback`, { method: 'POST' }),
};
