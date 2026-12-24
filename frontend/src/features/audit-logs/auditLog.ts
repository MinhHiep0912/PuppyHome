export interface AuditLog {
  id: number;
  actorId: number | null;
  actorDisplayName: string | null;
  action: string;
  objectType: string;
  objectId: number | null;
  beforeSummary: string | null;
  afterSummary: string | null;
  changeReason: string | null;
  ip: string | null;
  createdAt: string;
}

export interface AuditLogPage {
  content: AuditLog[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AuditLogFilter {
  actorId?: number;
  action?: string;
  objectType?: string;
  objectId?: number;
  fromDate?: string;
  toDate?: string;
}
