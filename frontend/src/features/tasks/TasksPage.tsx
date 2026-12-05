import { useEffect, useState } from "react";
import {
  claimTask,
  getTask,
  getTaskHistory,
  getTasks,
  reassignTask,
  releaseTask,
} from "./taskApi";
import type { Task, TaskDetail, TaskHistoryEntry, TaskStatus } from "./task";
import { getEmployees } from "../employee/employeeApi";
import type { Employee } from "../employee/employee";
import { getCurrentUser } from "../auth/authApi";
import { markInvitationCodeUsed } from "../game-accounts/invitationCodeApi";
import { FulfillmentPanel } from "../fulfillments/FulfillmentPanel";
import { ErrorBadge } from "../shared/ErrorBadge";
import "./TasksPage.css";

interface TasksPageProps {
  isAdmin: boolean;
}

const STATUS_OPTIONS: { value: TaskStatus | ""; label: string }[] = [
  { value: "", label: "Tất cả trạng thái" },
  { value: "OPEN", label: "Mở" },
  { value: "IN_PROGRESS", label: "Đang làm" },
  { value: "DONE", label: "Hoàn thành" },
  { value: "CANCELLED", label: "Đã hủy" },
];

const ACTION_LABELS: Record<string, string> = {
  CLAIM: "Nhận việc",
  RELEASE: "Bàn giao",
  REASSIGN: "Phân công lại",
  COMPLETE: "Hoàn thành",
  CANCELLED: "Hủy công việc",
};

const UNASSIGNED_FILTER = "__unassigned__";

const CODE_RELATION_LABELS: Record<string, string> = {
  UNUSED: "Chưa sử dụng",
  USED_BY_ME: "Tôi đã dùng",
  USED_BY_OTHER: "Người khác đã dùng",
};

function getErrorMessage(error: unknown): string {
  return error instanceof Error
    ? error.message
    : "Đã xảy ra lỗi không xác định.";
}

function statusLabel(status: TaskStatus): string {
  return (
    STATUS_OPTIONS.find((option) => option.value === status)?.label ?? status
  );
}

function formatDateTime(value: string | null): string {
  if (!value) {
    return "—";
  }
  return new Date(value).toLocaleString("vi-VN");
}

export function TasksPage({ isAdmin }: TasksPageProps) {
  const [tasks, setTasks] = useState<Task[]>([]);
  const [employees, setEmployees] = useState<Employee[]>([]);
  const [statusFilter, setStatusFilter] = useState<TaskStatus | "">("");
  const [assigneeFilter, setAssigneeFilter] = useState("");
  const [currentUserId, setCurrentUserId] = useState<number | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [busyTaskId, setBusyTaskId] = useState<number | null>(null);
  const [historyTaskId, setHistoryTaskId] = useState<number | null>(null);
  const [history, setHistory] = useState<TaskHistoryEntry[] | null>(null);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [detailTaskId, setDetailTaskId] = useState<number | null>(null);
  const [detail, setDetail] = useState<TaskDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [fulfillmentTaskId, setFulfillmentTaskId] = useState<number | null>(
    null,
  );
  const [markingCodeId, setMarkingCodeId] = useState<number | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [reassignTaskId, setReassignTaskId] = useState<number | null>(null);
  const [reassignAssigneeId, setReassignAssigneeId] = useState("");
  const [reassignReason, setReassignReason] = useState("");
  const [reloadToken, setReloadToken] = useState(0);

  useEffect(() => {
    let cancelled = false;

    async function loadTasks(): Promise<void> {
      setIsLoading(true);
      setLoadError(null);

      try {
        const data = await getTasks(statusFilter, {
          assigneeId:
            isAdmin &&
            assigneeFilter !== "" &&
            assigneeFilter !== UNASSIGNED_FILTER
              ? Number(assigneeFilter)
              : null,
          unassigned: isAdmin && assigneeFilter === UNASSIGNED_FILTER,
        });
        if (!cancelled) {
          setTasks(data);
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

    void loadTasks();
    return () => {
      cancelled = true;
    };
  }, [statusFilter, assigneeFilter, isAdmin, reloadToken]);

  useEffect(() => {
    if (isAdmin) {
      return;
    }
    let cancelled = false;

    async function loadCurrentUser(): Promise<void> {
      try {
        const user = await getCurrentUser();
        if (!cancelled) {
          setCurrentUserId(user?.userId ?? null);
        }
      } catch {
        // userId chỉ cần cho thao tác mark-used; lỗi sẽ hiện khi submit.
      }
    }

    void loadCurrentUser();
    return () => {
      cancelled = true;
    };
  }, [isAdmin]);

  useEffect(() => {
    if (!isAdmin) {
      return;
    }
    let cancelled = false;

    async function loadEmployees(): Promise<void> {
      try {
        const data = await getEmployees();
        if (!cancelled) {
          setEmployees(data);
        }
      } catch {
        // Danh sách nhân viên chỉ cần cho form phân công; lỗi sẽ hiện khi submit.
      }
    }

    void loadEmployees();
    return () => {
      cancelled = true;
    };
  }, [isAdmin]);

  async function refreshTasks(): Promise<void> {
    try {
      setTasks(
        await getTasks(statusFilter, {
          assigneeId:
            isAdmin &&
            assigneeFilter !== "" &&
            assigneeFilter !== UNASSIGNED_FILTER
              ? Number(assigneeFilter)
              : null,
          unassigned: isAdmin && assigneeFilter === UNASSIGNED_FILTER,
        }),
      );
    } catch (error: unknown) {
      setActionError(getErrorMessage(error));
    }
  }

  async function runAction(
    taskId: number,
    action: () => Promise<Task>,
  ): Promise<void> {
    setBusyTaskId(taskId);
    setActionError(null);
    try {
      await action();
      await refreshTasks();
      if (historyTaskId === taskId) {
        setHistory(await getTaskHistory(taskId));
      }
      if (detailTaskId === taskId) {
        setDetail(await getTask(taskId));
      }
    } catch (error: unknown) {
      setActionError(getErrorMessage(error));
    } finally {
      setBusyTaskId(null);
    }
  }

  async function toggleHistory(taskId: number): Promise<void> {
    if (historyTaskId === taskId) {
      setHistoryTaskId(null);
      setHistory(null);
      return;
    }
    setHistoryTaskId(taskId);
    setHistory(null);
    setHistoryLoading(true);
    try {
      setHistory(await getTaskHistory(taskId));
    } catch (error: unknown) {
      setHistory([]);
      setActionError(getErrorMessage(error));
    } finally {
      setHistoryLoading(false);
    }
  }

  async function toggleDetail(taskId: number): Promise<void> {
    if (detailTaskId === taskId) {
      setDetailTaskId(null);
      setDetail(null);
      return;
    }
    setDetailTaskId(taskId);
    setDetail(null);
    setDetailLoading(true);
    try {
      setDetail(await getTask(taskId));
    } catch (error: unknown) {
      setDetail(null);
      setActionError(getErrorMessage(error));
    } finally {
      setDetailLoading(false);
    }
  }

  function canSeeInvitationCodes(task: Task): boolean {
    if (isAdmin) {
      return true;
    }
    return currentUserId !== null && task.currentAssigneeId === currentUserId;
  }

  async function handleMarkCodeUsed(codeId: number): Promise<void> {
    if (currentUserId === null || detailTaskId === null) {
      return;
    }
    setMarkingCodeId(codeId);
    setActionError(null);
    setNotice(null);
    try {
      await markInvitationCodeUsed(codeId, currentUserId);
      setDetail(await getTask(detailTaskId));
      setNotice("Đã đánh dấu sử dụng mã mời.");
    } catch (error: unknown) {
      setActionError(getErrorMessage(error));
    } finally {
      setMarkingCodeId(null);
    }
  }

  async function handleReassign(task: Task): Promise<void> {
    const assigneeUserId = Number(reassignAssigneeId);
    if (!Number.isFinite(assigneeUserId) || assigneeUserId <= 0) {
      setActionError("Vui lòng chọn nhân viên nhận công việc.");
      return;
    }
    await runAction(task.id, () =>
      reassignTask(task.id, {
        assigneeUserId,
        reason: reassignReason.trim() || undefined,
      }),
    );
    setReassignTaskId(null);
    setReassignAssigneeId("");
    setReassignReason("");
  }

  if (isLoading && tasks.length === 0) {
    return (
      <section className="tasks" aria-label="Đang tải công việc">
        <p>Đang tải danh sách công việc...</p>
      </section>
    );
  }

  if (loadError) {
    return (
      <section className="tasks" aria-label="Lỗi tải công việc">
        <ErrorBadge message={loadError} />
        <button
          type="button"
          onClick={() => setReloadToken((token) => token + 1)}
        >
          Thử lại
        </button>
      </section>
    );
  }

  return (
    <section className="tasks" aria-labelledby="tasks-heading">
      <header className="tasks__heading">
        <div>
          <p className="guest-eyebrow">{isAdmin ? "QUẢN TRỊ" : "NHÂN VIÊN"}</p>
          <h1 id="tasks-heading">
            {isAdmin ? "Quản lý công việc" : "Công việc của tôi"}
          </h1>
          <p>
            {isAdmin
              ? "Theo dõi và phân công công việc phát sinh từ yêu cầu dịch vụ."
              : "Nhận và thực hiện các công việc được giao."}
          </p>
        </div>
        <div className="tasks__filters">
          <label className="tasks__filter">
            Lọc theo trạng thái
            <select
              className="field-select"
              value={statusFilter}
              onChange={(event) =>
                setStatusFilter(event.target.value as TaskStatus | "")
              }
            >
              {STATUS_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </label>
          {isAdmin && (
            <label className="tasks__filter">
              Lọc theo nhân viên
              <select
                className="field-select"
                value={assigneeFilter}
                onChange={(event) => setAssigneeFilter(event.target.value)}
              >
                <option value="">Tất cả nhân viên</option>
                <option value={UNASSIGNED_FILTER}>Chưa phân công</option>
                {employees.map((employee) => (
                  <option key={employee.id} value={employee.id}>
                    {employee.displayName} ({employee.employeeCode})
                  </option>
                ))}
              </select>
            </label>
          )}
        </div>
      </header>

      {notice && (
        <p className="tasks__notice" role="status">
          {notice}
        </p>
      )}
      {actionError && <ErrorBadge message={actionError} />}

      {tasks.length === 0 ? (
        <section className="tasks__empty" aria-label="Không có công việc">
          <p>Không có công việc nào phù hợp.</p>
        </section>
      ) : (
        <ul className="tasks__list">
          {tasks.map((task) => (
            <li key={task.id} className="tasks__card">
              <div className="tasks__card-head">
                <div>
                  <h2>{task.title}</h2>
                  <p className="tasks__meta">
                    Yêu cầu #{task.serviceRequestId}
                    {task.gameAccountName && ` · TK: ${task.gameAccountName}`}
                    {task.deadlineAt &&
                      ` · Hạn ${formatDateTime(task.deadlineAt)}`}
                  </p>
                  {task.description && (
                    <p className="tasks__description">{task.description}</p>
                  )}
                </div>
                <div className="tasks__card-side">
                  <span
                    className={`tasks__status tasks__status--${task.status.toLowerCase()}`}
                  >
                    {statusLabel(task.status)}
                  </span>
                  <p className="tasks__assignee">
                    {task.assigneeDisplayName ?? "Chưa phân công"}
                  </p>
                </div>
              </div>

              <div className="tasks__actions">
                {!isAdmin && task.status === "OPEN" && (
                  <button
                    type="button"
                    disabled={busyTaskId === task.id}
                    onClick={() =>
                      void runAction(task.id, () => claimTask(task.id))
                    }
                  >
                    {busyTaskId === task.id ? "Đang xử lý..." : "Nhận việc"}
                  </button>
                )}
                {!isAdmin &&
                  task.status === "IN_PROGRESS" &&
                  task.currentAssigneeId !== null && (
                    <button
                      type="button"
                      disabled={busyTaskId === task.id}
                      onClick={() =>
                        void runAction(task.id, () => releaseTask(task.id))
                      }
                    >
                      Bàn giao
                    </button>
                  )}
                {isAdmin &&
                  task.status !== "DONE" &&
                  task.status !== "CANCELLED" && (
                    <button
                      type="button"
                      onClick={() => {
                        setReassignTaskId(
                          reassignTaskId === task.id ? null : task.id,
                        );
                      }}
                    >
                      Phân công lại
                    </button>
                  )}
                {(isAdmin ||
                  (!isAdmin &&
                    task.currentAssigneeId !== null &&
                    task.currentAssigneeId === currentUserId)) && (
                  <button
                    type="button"
                    onClick={() =>
                      setFulfillmentTaskId(
                        fulfillmentTaskId === task.id ? null : task.id,
                      )
                    }
                  >
                    {fulfillmentTaskId === task.id
                      ? "Ẩn fulfillment"
                      : "Fulfillment"}
                  </button>
                )}
                {canSeeInvitationCodes(task) && (
                  <button
                    type="button"
                    onClick={() => void toggleDetail(task.id)}
                  >
                    {detailTaskId === task.id ? "Ẩn mã mời" : "Mã mời"}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => void toggleHistory(task.id)}
                >
                  {historyTaskId === task.id ? "Ẩn lịch sử" : "Lịch sử"}
                </button>
              </div>

              {isAdmin && reassignTaskId === task.id && (
                <div className="tasks__reassign">
                  <label>
                    Nhân viên nhận
                    <select
                      className="field-select"
                      value={reassignAssigneeId}
                      onChange={(event) =>
                        setReassignAssigneeId(event.target.value)
                      }
                    >
                      <option value="">— Chọn nhân viên —</option>
                      {employees
                        .filter((employee) => employee.workStatus === "ACTIVE")
                        .map((employee) => (
                          <option key={employee.id} value={employee.id}>
                            {employee.displayName} ({employee.employeeCode})
                          </option>
                        ))}
                    </select>
                  </label>
                  <label>
                    Lý do
                    <input
                      value={reassignReason}
                      onChange={(event) =>
                        setReassignReason(event.target.value)
                      }
                      maxLength={500}
                    />
                  </label>
                  <button
                    type="button"
                    disabled={busyTaskId === task.id}
                    onClick={() => void handleReassign(task)}
                  >
                    Xác nhận phân công
                  </button>
                </div>
              )}

              {detailTaskId === task.id && (
                <div className="tasks__codes">
                  {detailLoading || !detail ? (
                    <p>Đang tải mã mời...</p>
                  ) : (
                    <InvitationCodePanel
                      detail={detail}
                      isAdmin={isAdmin}
                      markingCodeId={markingCodeId}
                      onMarkUsed={(codeId) => void handleMarkCodeUsed(codeId)}
                    />
                  )}
                </div>
              )}

              {fulfillmentTaskId === task.id && (
                <FulfillmentPanel
                  serviceRequestId={task.serviceRequestId}
                  variant={isAdmin ? "admin" : "employee"}
                />
              )}

              {historyTaskId === task.id && (
                <div className="tasks__history">
                  {historyLoading ? (
                    <p>Đang tải lịch sử...</p>
                  ) : !history || history.length === 0 ? (
                    <p>Chưa có lịch sử.</p>
                  ) : (
                    <ol>
                      {history.map((entry) => (
                        <li key={entry.id}>
                          <strong>
                            {ACTION_LABELS[entry.action] ?? entry.action}
                          </strong>
                          {" — "}
                          {entry.actorDisplayName ?? `#${entry.actorId}`}
                          {entry.fromAssigneeDisplayName &&
                            ` · Từ: ${entry.fromAssigneeDisplayName}`}
                          {entry.toAssigneeDisplayName &&
                            ` · Đến: ${entry.toAssigneeDisplayName}`}
                          {entry.reason && ` · ${entry.reason}`}
                          <small> {formatDateTime(entry.createdAt)}</small>
                        </li>
                      ))}
                    </ol>
                  )}
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

interface InvitationCodePanelProps {
  detail: TaskDetail;
  isAdmin: boolean;
  markingCodeId: number | null;
  onMarkUsed: (codeId: number) => void;
}

function InvitationCodePanel({
  detail,
  isAdmin,
  markingCodeId,
  onMarkUsed,
}: InvitationCodePanelProps) {
  const codes = detail.invitationCodes;
  const usedByMe = codes.find((code) => code.relation === "USED_BY_ME");
  const unusedCodes = codes.filter((code) => code.relation === "UNUSED");

  if (!isAdmin && usedByMe) {
    return (
      <div className="tasks__codes-friend">
        <p>
          <strong>Đã kết bạn</strong> với tài khoản game{" "}
          <strong>{detail.gameAccountName}</strong>
        </p>
        <p className="tasks__codes-value">
          Mã mời đã dùng: <code>{usedByMe.code}</code>
        </p>
      </div>
    );
  }

  if (!isAdmin && unusedCodes.length === 0) {
    return (
      <div className="tasks__codes-empty">
        <p>Chưa có mã mời khả dụng cho tài khoản này.</p>
        <button type="button" disabled title="Tính năng sắp ra mắt">
          Yêu cầu mã mời
        </button>
        <small>Tính năng yêu cầu mã mời sẽ sớm được triển khai.</small>
      </div>
    );
  }

  return (
    <div className="tasks__codes-list">
      <p>
        Tài khoản game: <strong>{detail.gameAccountName}</strong>
      </p>
      {codes.length === 0 ? (
        <p>Chưa có mã mời nào cho tài khoản này.</p>
      ) : (
        <ul>
          {codes.map((code) => (
            <li key={code.id}>
              <code>{code.code}</code>
              {code.note && <small> — {code.note}</small>}
              {isAdmin ? (
                <small>
                  {" "}
                  · {CODE_RELATION_LABELS[code.relation] ?? code.relation}
                  {code.usedByDisplayName && ` (${code.usedByDisplayName})`}
                </small>
              ) : code.relation === "UNUSED" ? (
                <button
                  type="button"
                  disabled={markingCodeId === code.id}
                  onClick={() => onMarkUsed(code.id)}
                >
                  {markingCodeId === code.id
                    ? "Đang xử lý..."
                    : "Sử dụng mã này"}
                </button>
              ) : (
                <small>
                  {" "}
                  · {CODE_RELATION_LABELS[code.relation] ?? code.relation}
                </small>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
