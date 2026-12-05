import { useEffect, useState } from "react";
import { ErrorBadge } from "../shared/ErrorBadge";
import {
  createFulfillmentDecision,
  getFulfillments,
  upsertFulfillment,
} from "./fulfillmentApi";
import type { FulfillmentEntry } from "./fulfillment";
import "./FulfillmentPanel.css";

export type FulfillmentVariant = "employee" | "admin" | "customer";

interface FulfillmentPanelProps {
  serviceRequestId: number;
  variant: FulfillmentVariant;
  requestStatus?: string;
  endAt?: string | null;
  onDecisionRecorded?: () => void;
}

const STATUS_LABELS: Record<string, string> = {
  DONE: "Hoàn thành",
  MISSED: "Bỏ lỡ",
  PENDING: "Chờ xác nhận",
};

function getErrorMessage(error: unknown): string {
  return error instanceof Error
    ? error.message
    : "Đã xảy ra lỗi không xác định.";
}

function formatPeriod(value: string): string {
  return new Date(value).toLocaleString("vi-VN");
}

function isReviewEligible(
  requestStatus: string | undefined,
  endAt: string | null | undefined,
): boolean {
  if (requestStatus !== "IN_PROGRESS" || !endAt) {
    return false;
  }
  return new Date(endAt).getTime() <= Date.now();
}

export function FulfillmentPanel({
  serviceRequestId,
  variant,
  requestStatus,
  endAt,
  onDecisionRecorded,
}: FulfillmentPanelProps) {
  const [entries, setEntries] = useState<FulfillmentEntry[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editingDate, setEditingDate] = useState<string | null>(null);
  const [editStatus, setEditStatus] = useState<"DONE" | "MISSED">("DONE");
  const [editResult, setEditResult] = useState("");
  const [busy, setBusy] = useState(false);
  const [decisionDays, setDecisionDays] = useState("0");
  const [decisionReason, setDecisionReason] = useState("");
  const [decisionBusy, setDecisionBusy] = useState(false);
  const [reloadToken, setReloadToken] = useState(0);

  const readOnly = variant === "customer";
  const reviewCount = entries.filter((entry) => entry.requiresReview).length;

  useEffect(() => {
    let cancelled = false;

    async function loadEntries(): Promise<void> {
      setIsLoading(true);
      setLoadError(null);
      try {
        const data = await getFulfillments(serviceRequestId);
        if (!cancelled) {
          setEntries(data);
        }
      } catch (error: unknown) {
        if (!cancelled) {
          setLoadError(getErrorMessage(error));
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    }

    void loadEntries();
    return () => {
      cancelled = true;
    };
  }, [serviceRequestId, reloadToken]);

  function reload(): void {
    setReloadToken((token) => token + 1);
  }

  function openEditor(entry: FulfillmentEntry): void {
    setEditingDate(entry.serviceDate);
    setEditStatus(entry.status === "MISSED" ? "MISSED" : "DONE");
    setEditResult(entry.result ?? "");
    setActionError(null);
  }

  async function handleSave(entry: FulfillmentEntry): Promise<void> {
    setBusy(true);
    setActionError(null);
    setNotice(null);
    try {
      await upsertFulfillment(serviceRequestId, {
        serviceDate: entry.serviceDate,
        status: editStatus,
        result: editResult.trim() || null,
      });
      setEditingDate(null);
      setNotice(`Đã lưu fulfillment ngày ${entry.serviceDate}.`);
      reload();
    } catch (error: unknown) {
      setActionError(getErrorMessage(error));
    } finally {
      setBusy(false);
    }
  }

  async function handleDecision(): Promise<void> {
    const days = Number(decisionDays);
    const reason = decisionReason.trim();
    if (!Number.isInteger(days) || days < 0) {
      setActionError("Số ngày bù phải là số nguyên không âm.");
      return;
    }
    if (!reason) {
      setActionError("Vui lòng nhập lý do quyết định.");
      return;
    }
    setDecisionBusy(true);
    setActionError(null);
    setNotice(null);
    try {
      const decision = await createFulfillmentDecision(serviceRequestId, {
        daysCompensated: days,
        reason,
      });
      setNotice(
        `Đã ghi quyết định bù ${decision.daysCompensated} ngày; hạn mới: ${formatPeriod(decision.endAt)}.`,
      );
      setDecisionDays("0");
      setDecisionReason("");
      reload();
      onDecisionRecorded?.();
    } catch (error: unknown) {
      setActionError(getErrorMessage(error));
    } finally {
      setDecisionBusy(false);
    }
  }

  function canEditEntry(entry: FulfillmentEntry): boolean {
    if (readOnly) {
      return false;
    }
    if (variant === "admin") {
      return entry.id !== null;
    }
    return true;
  }

  if (isLoading) {
    return (
      <div className="fulfillment" role="status">
        <p>Đang tải lịch fulfillment...</p>
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="fulfillment">
        <ErrorBadge message={loadError} />
      </div>
    );
  }

  return (
    <div className="fulfillment">
      <header className="fulfillment__heading">
        <h3>Lịch fulfillment theo ngày</h3>
        {variant === "admin" && reviewCount > 0 && (
          <p className="fulfillment__review-alert" role="alert">
            {reviewCount} kỳ đã kết thúc chưa có DONE — cần xem xét.
          </p>
        )}
      </header>

      {notice && (
        <p className="fulfillment__notice" role="status">
          {notice}
        </p>
      )}
      {actionError && <ErrorBadge message={actionError} />}

      <div className="fulfillment__table-wrap">
        <table>
          <thead>
            <tr>
              <th scope="col">Ngày dịch vụ</th>
              <th scope="col">Kỳ</th>
              <th scope="col">Trạng thái</th>
              <th scope="col">Ghi nhận</th>
              <th scope="col">Người ghi</th>
              {!readOnly && <th scope="col">Thao tác</th>}
            </tr>
          </thead>
          <tbody>
            {entries.map((entry) => (
              <tr
                key={entry.serviceDate}
                className={
                  entry.requiresReview ? "fulfillment__row--review" : ""
                }
              >
                <td>{entry.serviceDate}</td>
                <td>
                  <small>
                    {formatPeriod(entry.periodStartAt)} →{" "}
                    {formatPeriod(entry.periodEndAt)}
                  </small>
                </td>
                <td>
                  <span
                    className={`fulfillment__status fulfillment__status--${entry.status.toLowerCase()}`}
                  >
                    {STATUS_LABELS[entry.status] ?? entry.status}
                  </span>
                  {entry.requiresReview && (
                    <small className="fulfillment__review-flag">
                      {" "}
                      Cần xem xét
                    </small>
                  )}
                </td>
                <td>
                  {entry.result ?? "—"}
                  {entry.updatedByDisplayName && (
                    <small> · sửa bởi {entry.updatedByDisplayName}</small>
                  )}
                </td>
                <td>{entry.filledByDisplayName ?? "—"}</td>
                {!readOnly && (
                  <td>
                    {canEditEntry(entry) &&
                      (editingDate === entry.serviceDate ? (
                        <div className="fulfillment__editor">
                          <label>
                            Trạng thái
                            <select
                              className="field-select"
                              value={editStatus}
                              onChange={(event) =>
                                setEditStatus(
                                  event.target.value as "DONE" | "MISSED",
                                )
                              }
                            >
                              <option value="DONE">Hoàn thành</option>
                              <option value="MISSED">Bỏ lỡ</option>
                            </select>
                          </label>
                          <label>
                            Kết quả
                            <input
                              value={editResult}
                              onChange={(event) =>
                                setEditResult(event.target.value)
                              }
                              maxLength={2000}
                            />
                          </label>
                          <div className="fulfillment__editor-actions">
                            <button
                              type="button"
                              disabled={busy}
                              onClick={() => void handleSave(entry)}
                            >
                              {busy ? "Đang lưu..." : "Lưu"}
                            </button>
                            <button
                              type="button"
                              onClick={() => setEditingDate(null)}
                            >
                              Hủy
                            </button>
                          </div>
                        </div>
                      ) : (
                        <button type="button" onClick={() => openEditor(entry)}>
                          {entry.id === null ? "Ghi nhận" : "Sửa"}
                        </button>
                      ))}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {variant === "admin" && isReviewEligible(requestStatus, endAt) && (
        <div className="fulfillment__decision">
          <h4>Quyết định cộng bù (cuối gói)</h4>
          <p>
            Hết hạn {endAt ? formatPeriod(endAt) : "—"}. Nhập số ngày bù và lý
            do; quyết định được ghi append-only.
          </p>
          <div className="fulfillment__decision-form">
            <label>
              Số ngày bù
              <input
                type="number"
                min={0}
                step={1}
                value={decisionDays}
                onChange={(event) => setDecisionDays(event.target.value)}
              />
            </label>
            <label>
              Lý do
              <input
                value={decisionReason}
                onChange={(event) => setDecisionReason(event.target.value)}
                maxLength={500}
              />
            </label>
            <button
              type="button"
              disabled={decisionBusy}
              onClick={() => void handleDecision()}
            >
              {decisionBusy ? "Đang ghi..." : "Ghi quyết định"}
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
