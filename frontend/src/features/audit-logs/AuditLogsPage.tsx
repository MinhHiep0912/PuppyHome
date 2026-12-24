import { useEffect, useState } from "react";
import { AuditLogApiError, getAuditLogs } from "./auditLogApi";
import type { AuditLog, AuditLogFilter } from "./auditLog";
import { ErrorBadge } from "../shared/ErrorBadge";
import "./AuditLogsPage.css";

const PAGE_SIZE = 20;

interface FilterForm {
  actorId: string;
  action: string;
  objectType: string;
  objectId: string;
  fromDate: string;
  toDate: string;
}

const EMPTY_FILTER: FilterForm = {
  actorId: "",
  action: "",
  objectType: "",
  objectId: "",
  fromDate: "",
  toDate: "",
};

function formatDateTime(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString("vi-VN", { hour12: false });
}

function parseOptionalId(value: string): number | undefined {
  const trimmed = value.trim();
  if (!trimmed) {
    return undefined;
  }
  const parsed = Number(trimmed);
  return Number.isInteger(parsed) && parsed > 0 ? parsed : undefined;
}

function toApiFilter(form: FilterForm): AuditLogFilter {
  const filter: AuditLogFilter = {};
  const actorId = parseOptionalId(form.actorId);
  const objectId = parseOptionalId(form.objectId);
  if (actorId !== undefined) filter.actorId = actorId;
  if (objectId !== undefined) filter.objectId = objectId;
  if (form.action.trim()) filter.action = form.action.trim();
  if (form.objectType.trim()) filter.objectType = form.objectType.trim();
  if (form.fromDate) filter.fromDate = `${form.fromDate}T00:00:00`;
  if (form.toDate) filter.toDate = `${form.toDate}T23:59:59.999999`;
  return filter;
}

function summaryText(value: string | null): string {
  if (!value) {
    return "—";
  }
  return value.length > 120 ? `${value.slice(0, 120)}…` : value;
}

export function AuditLogsPage() {
  const [items, setItems] = useState<AuditLog[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [isForbidden, setIsForbidden] = useState(false);
  const [form, setForm] = useState<FilterForm>(EMPTY_FILTER);
  const [appliedFilter, setAppliedFilter] = useState<AuditLogFilter>({});
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    let cancelled = false;

    async function load(): Promise<void> {
      setIsLoading(true);
      setLoadError(null);
      setIsForbidden(false);
      try {
        const result = await getAuditLogs(appliedFilter, page, PAGE_SIZE);
        if (cancelled) {
          return;
        }
        setItems(result.content);
        setTotalPages(result.totalPages);
        setTotalElements(result.totalElements);
      } catch (error: unknown) {
        if (cancelled) {
          return;
        }
        if (error instanceof AuditLogApiError && error.status === 403) {
          setIsForbidden(true);
        } else {
          setLoadError(
            error instanceof Error
              ? error.message
              : "Không thể tải nhật ký kiểm toán.",
          );
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    }

    void load();
    return () => {
      cancelled = true;
    };
  }, [appliedFilter, page, retryKey]);

  function updateField(field: keyof FilterForm, value: string): void {
    setForm((current) => ({ ...current, [field]: value }));
  }

  function handleApply(): void {
    setPage(0);
    setAppliedFilter(toApiFilter(form));
  }

  function handleReset(): void {
    setForm(EMPTY_FILTER);
    setPage(0);
    setAppliedFilter({});
  }

  if (isForbidden) {
    return (
      <section className="state-panel state-panel--error" role="alert">
        <h1>Không có quyền truy cập</h1>
        <p>Tài khoản hiện tại không có quyền xem nhật ký kiểm toán.</p>
      </section>
    );
  }

  return (
    <section className="audit-logs" aria-labelledby="audit-logs-heading">
      <header className="audit-logs__header">
        <div>
          <p className="audit-logs__eyebrow">QUẢN TRỊ</p>
          <h1 id="audit-logs-heading">Nhật ký kiểm toán</h1>
          <p>
            Ghi nhận các thao tác đăng nhập và thay đổi nghiệp vụ quan trọng.
          </p>
        </div>
      </header>

      <form
        className="audit-logs__filters"
        onSubmit={(event) => {
          event.preventDefault();
          handleApply();
        }}
      >
        <label>
          Actor ID
          <input
            type="number"
            min="1"
            value={form.actorId}
            onChange={(event) => updateField("actorId", event.target.value)}
          />
        </label>
        <label>
          Action
          <input
            type="text"
            value={form.action}
            placeholder="VD: SERVICE_REQUEST_CREATE"
            onChange={(event) => updateField("action", event.target.value)}
          />
        </label>
        <label>
          Object type
          <input
            type="text"
            value={form.objectType}
            placeholder="VD: SERVICE_REQUEST"
            onChange={(event) => updateField("objectType", event.target.value)}
          />
        </label>
        <label>
          Object ID
          <input
            type="number"
            min="1"
            value={form.objectId}
            onChange={(event) => updateField("objectId", event.target.value)}
          />
        </label>
        <label>
          Từ ngày
          <input
            type="date"
            value={form.fromDate}
            onChange={(event) => updateField("fromDate", event.target.value)}
          />
        </label>
        <label>
          Đến ngày
          <input
            type="date"
            value={form.toDate}
            onChange={(event) => updateField("toDate", event.target.value)}
          />
        </label>
        <div className="audit-logs__filter-actions">
          <button type="submit">Lọc</button>
          <button type="button" onClick={handleReset}>
            Xóa lọc
          </button>
        </div>
      </form>

      {isLoading && (
        <div className="state-panel" role="status">
          <span className="spinner" aria-hidden="true" />
          <p>Đang tải nhật ký...</p>
        </div>
      )}

      {!isLoading && loadError && (
        <ErrorBadge message={loadError}>
          <button
            type="button"
            onClick={() => setRetryKey((current) => current + 1)}
          >
            Thử tải lại
          </button>
        </ErrorBadge>
      )}

      {!isLoading && !loadError && items.length === 0 && (
        <div className="state-panel">
          <h3>Chưa có nhật ký</h3>
          <p>Không có bản ghi kiểm toán phù hợp với bộ lọc.</p>
        </div>
      )}

      {!isLoading && !loadError && items.length > 0 && (
        <>
          <div className="audit-logs__table-wrap">
            <table className="audit-logs__table">
              <thead>
                <tr>
                  <th scope="col">Thời gian</th>
                  <th scope="col">Actor</th>
                  <th scope="col">Action</th>
                  <th scope="col">Đối tượng</th>
                  <th scope="col">IP</th>
                  <th scope="col">Lý do</th>
                  <th scope="col">Thay đổi</th>
                </tr>
              </thead>
              <tbody>
                {items.map((item) => (
                  <tr key={item.id}>
                    <td>{formatDateTime(item.createdAt)}</td>
                    <td>
                      {item.actorDisplayName ??
                        (item.actorId === null
                          ? "Ẩn danh"
                          : `#${item.actorId}`)}
                    </td>
                    <td>
                      <code>{item.action}</code>
                    </td>
                    <td>
                      {item.objectType}
                      {item.objectId !== null ? ` #${item.objectId}` : ""}
                    </td>
                    <td>{item.ip ?? "—"}</td>
                    <td>{item.changeReason ?? "—"}</td>
                    <td className="audit-logs__summary">
                      {item.beforeSummary && (
                        <details>
                          <summary>Trước</summary>
                          <code>{summaryText(item.beforeSummary)}</code>
                        </details>
                      )}
                      {item.afterSummary && (
                        <details>
                          <summary>Sau</summary>
                          <code>{summaryText(item.afterSummary)}</code>
                        </details>
                      )}
                      {!item.beforeSummary && !item.afterSummary && "—"}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <nav className="audit-logs__pagination" aria-label="Phân trang">
            <span>
              Trang {page + 1}/{Math.max(totalPages, 1)} — {totalElements} bản
              ghi
            </span>
            <div>
              <button
                type="button"
                disabled={page <= 0 || isLoading}
                onClick={() => setPage((current) => current - 1)}
              >
                Trước
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages || isLoading}
                onClick={() => setPage((current) => current + 1)}
              >
                Sau
              </button>
            </div>
          </nav>
        </>
      )}
    </section>
  );
}
