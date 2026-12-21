// Types mirroring the backend REST API DTOs.

export type Role = 'REQUESTER' | 'AGENT' | 'APPROVER' | 'MANAGER' | 'ADMIN';

export type Impact = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW';
export type Urgency = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW';
export type Priority = 'P1' | 'P2' | 'P3' | 'P4';
export type IncidentStatus =
  | 'NEW'
  | 'ASSIGNED'
  | 'IN_PROGRESS'
  | 'ON_HOLD'
  | 'RESOLVED'
  | 'CLOSED';

export interface Incident {
  id: string;
  title: string;
  description: string | null;
  serviceName: string;
  impact: Impact;
  urgency: Urgency;
  priority: Priority;
  status: IncidentStatus;
  assignedTeam: string | null;
  reporter: string | null;
  createdAt: string;
  slaDeadline: string;
  resolvedAt: string | null;
  escalationLevel: number;
  slaBreached: boolean;
}

export interface CreateIncidentPayload {
  title: string;
  description?: string;
  serviceName: string;
  impact: Impact;
  urgency: Urgency;
}

export type ChangeStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'SCHEDULED'
  | 'DEPLOYED'
  | 'ROLLED_BACK'
  | 'REJECTED'
  | 'CANCELLED';

export type RiskLevel = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';

export interface Approval {
  approver: string;
  approverRole: Role;
  decision: 'APPROVED' | 'REJECTED';
  decidedAt: string;
}

export interface ChangeRequest {
  id: string;
  title: string;
  description: string | null;
  serviceName: string;
  status: ChangeStatus;
  riskLevel: RiskLevel;
  requestedBy: string | null;
  impactScore: number;
  complexityScore: number;
  reversible: boolean;
  touchesProductionData: boolean;
  rollbackPlan: string | null;
  scheduledStart: string | null;
  scheduledEnd: string | null;
  deployedAt: string | null;
  rolledBackAt: string | null;
  approvals: Approval[];
  createdAt: string;
}

export interface CreateChangePayload {
  title: string;
  description?: string;
  serviceName: string;
  impactScore: number;
  complexityScore: number;
  reversible: boolean;
  touchesProductionData: boolean;
  rollbackPlan?: string;
}
