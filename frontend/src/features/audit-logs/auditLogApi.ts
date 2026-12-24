import { getResponseErrorMessage } from "../auth/authApi";
import type { AuditLogFilter, AuditLogPage } from "./auditLog";

export class AuditLogApiError extends Error {
  public readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "AuditLogApiError";
    this.status = status;
  }
}

export async function getAuditLogs(
  filter: AuditLogFilter,
  page = 0,
  size = 20,
): Promise<AuditLogPage> {
  const query = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  if (filter.actorId !== undefined) {
    query.set("actorId", String(filter.actorId));
  }
  if (filter.action) {
    query.set("action", filter.action);
  }
  if (filter.objectType) {
    query.set("objectType", filter.objectType);
  }
  if (filter.objectId !== undefined) {
    query.set("objectId", String(filter.objectId));
  }
  if (filter.fromDate) {
    query.set("fromDate", filter.fromDate);
  }
  if (filter.toDate) {
    query.set("toDate", filter.toDate);
  }

  const response = await fetch(`/api/admin/audit-logs?${query.toString()}`, {
    method: "GET",
    credentials: "same-origin",
  });

  if (!response.ok) {
    throw new AuditLogApiError(
      await getResponseErrorMessage(
        response,
        "Không thể tải nhật ký kiểm toán.",
      ),
      response.status,
    );
  }

  return (await response.json()) as AuditLogPage;
}
