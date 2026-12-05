import { useEffect, useRef, useState, type FormEvent } from "react";
import { ArrowLeft } from "lucide-react";
import { ErrorBadge } from "../shared/ErrorBadge";
import {
  addComplaintMessage,
  addImageEvidence,
  addLinkEvidence,
  createComplaintDecision,
  deleteEvidence,
  describeComplaintError,
  getComplaint,
  getEvidenceContentUrl,
  updateComplaintStatus,
} from "./complaintApi";
import type { ComplaintDetail, ComplaintEvidence } from "./complaint";
import {
  complaintMessageKindLabel,
  complaintStatusLabel,
  formatComplaintDateTime,
  formatFileSize,
  isComplaintTerminal,
} from "./complaintUi";
import type { ComplaintsVariant } from "./ComplaintsPage";
import "./ComplaintDetailPage.css";

interface ComplaintDetailPageProps {
  variant: ComplaintsVariant;
  complaintId: number;
}

function listHref(variant: ComplaintsVariant): string {
  return variant === "admin"
    ? "/admin/complaints"
    : variant === "employee"
      ? "/employee/complaints"
      : "/customer/complaints";
}

function EvidenceImage({
  complaintId,
  evidenceId,
}: {
  complaintId: number;
  evidenceId: number;
}) {
  const [failed, setFailed] = useState(false);

  if (failed) {
    return (
      <p className="complaint-detail__image-fallback">
        Không thể tải ảnh (có thể đã bị xóa hoặc bạn không còn quyền truy cập).
      </p>
    );
  }

  return (
    <img
      className="complaint-detail__image"
      src={getEvidenceContentUrl(complaintId, evidenceId)}
      alt={`Bằng chứng ảnh #${evidenceId}`}
      onError={() => setFailed(true)}
    />
  );
}

export function ComplaintDetailPage({
  variant,
  complaintId,
}: ComplaintDetailPageProps) {
  const [detail, setDetail] = useState<ComplaintDetail | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [retryKey, setRetryKey] = useState(0);

  const [evidenceType, setEvidenceType] = useState<"IMAGE" | "LINK">("IMAGE");
  const [evidenceFile, setEvidenceFile] = useState<File | null>(null);
  const [evidenceUrl, setEvidenceUrl] = useState("");
  const [evidenceNote, setEvidenceNote] = useState("");
  const [isEvidenceBusy, setIsEvidenceBusy] = useState(false);
  const [showEvidenceForm, setShowEvidenceForm] = useState(false);
  const evidenceFormRef = useRef<HTMLFormElement>(null);

  const [messageContent, setMessageContent] = useState("");
  const [requestMoreInfo, setRequestMoreInfo] = useState(false);
  const [isMessageBusy, setIsMessageBusy] = useState(false);

  const [decision, setDecision] = useState<"ACCEPT" | "REJECT">("ACCEPT");
  const [decisionReason, setDecisionReason] = useState("");
  const [isDecisionBusy, setIsDecisionBusy] = useState(false);
  const [isStatusBusy, setIsStatusBusy] = useState(false);
  const [deletingEvidenceId, setDeletingEvidenceId] = useState<number | null>(
    null,
  );

  const isAdmin = variant === "admin";
  const complaint = detail?.complaint ?? null;
  const terminal = complaint ? isComplaintTerminal(complaint.status) : false;

  useEffect(() => {
    let cancelled = false;

    async function loadDetail(): Promise<void> {
      setIsLoading(true);
      setLoadError(null);
      try {
        const data = await getComplaint(complaintId);
        if (!cancelled) {
          setDetail(data);
        }
      } catch (error: unknown) {
        if (!cancelled) {
          setLoadError(describeComplaintError(error));
        }
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    }

    void loadDetail();
    return () => {
      cancelled = true;
    };
  }, [complaintId, retryKey]);

  function reload(): void {
    setRetryKey((current) => current + 1);
  }

  function resetFeedback(): void {
    setActionError(null);
    setNotice(null);
  }

  async function handleAddEvidence(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    resetFeedback();
    setIsEvidenceBusy(true);
    try {
      if (evidenceType === "IMAGE") {
        if (!evidenceFile) {
          setActionError("Vui lòng chọn file ảnh (JPEG, PNG hoặc WebP).");
          return;
        }
        await addImageEvidence(complaintId, evidenceFile, evidenceNote);
      } else {
        if (!evidenceUrl.trim()) {
          setActionError("Vui lòng nhập liên kết HTTP/HTTPS.");
          return;
        }
        await addLinkEvidence(complaintId, {
          type: "LINK",
          url: evidenceUrl.trim(),
          note: evidenceNote.trim() || null,
        });
      }
      setNotice("Đã thêm bằng chứng.");
      setEvidenceFile(null);
      setEvidenceUrl("");
      setEvidenceNote("");
      evidenceFormRef.current?.reset();
      reload();
    } catch (error: unknown) {
      setActionError(describeComplaintError(error));
    } finally {
      setIsEvidenceBusy(false);
    }
  }

  async function handleAddMessage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const content = messageContent.trim();
    if (!content) {
      return;
    }
    resetFeedback();
    setIsMessageBusy(true);
    try {
      await addComplaintMessage(complaintId, {
        content,
        requestMoreInfo:
          isAdmin && complaint?.status === "REVIEWING"
            ? requestMoreInfo
            : undefined,
      });
      setNotice("Đã gửi tin nhắn.");
      setMessageContent("");
      setRequestMoreInfo(false);
      reload();
    } catch (error: unknown) {
      setActionError(describeComplaintError(error));
    } finally {
      setIsMessageBusy(false);
    }
  }

  async function handleStartReview(): Promise<void> {
    resetFeedback();
    setIsStatusBusy(true);
    try {
      await updateComplaintStatus(complaintId);
      setNotice("Đã chuyển khiếu nại sang trạng thái đang xem xét.");
      reload();
    } catch (error: unknown) {
      setActionError(describeComplaintError(error));
    } finally {
      setIsStatusBusy(false);
    }
  }

  async function handleDecision(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const reason = decisionReason.trim();
    if (decision === "REJECT" && !reason) {
      setActionError("Quyết định Từ chối bắt buộc có lý do.");
      return;
    }
    resetFeedback();
    setIsDecisionBusy(true);
    try {
      await createComplaintDecision(complaintId, {
        decision,
        reason: reason || null,
      });
      setNotice(
        decision === "ACCEPT"
          ? "Đã ghi quyết định chấp nhận khiếu nại."
          : "Đã ghi quyết định từ chối khiếu nại.",
      );
      setDecisionReason("");
      reload();
    } catch (error: unknown) {
      setActionError(describeComplaintError(error));
    } finally {
      setIsDecisionBusy(false);
    }
  }

  async function handleDeleteEvidence(evidence: ComplaintEvidence) {
    resetFeedback();
    setDeletingEvidenceId(evidence.id);
    try {
      await deleteEvidence(complaintId, evidence.id);
      setNotice("Đã xóa file bằng chứng (thông tin được giữ lại).");
      reload();
    } catch (error: unknown) {
      setActionError(describeComplaintError(error));
    } finally {
      setDeletingEvidenceId(null);
    }
  }

  if (isLoading) {
    return (
      <section className="complaint-detail" role="status">
        <p>Đang tải khiếu nại #{complaintId}...</p>
      </section>
    );
  }

  if (loadError || !detail || !complaint) {
    return (
      <section className="complaint-detail">
        <p>
          <a href={listHref(variant)}>
            <ArrowLeft size={16} aria-hidden="true" /> Danh sách khiếu nại
          </a>
        </p>
        <ErrorBadge message={loadError ?? "Không tìm thấy khiếu nại."}>
          <button
            type="button"
            onClick={() => setRetryKey((current) => current + 1)}
          >
            Thử tải lại
          </button>
        </ErrorBadge>
      </section>
    );
  }

  const canDecide =
    isAdmin &&
    (complaint.status === "REVIEWING" ||
      complaint.status === "WAITING_CUSTOMER");
  const showInfoRequestOption = isAdmin && complaint.status === "REVIEWING";

  return (
    <section
      className="complaint-detail"
      aria-labelledby="complaint-detail-heading"
    >
      <p className="complaint-detail__back">
        <a href={listHref(variant)}>
          <ArrowLeft size={16} aria-hidden="true" /> Danh sách khiếu nại
        </a>
      </p>

      <header className="complaint-detail__heading">
        <p className="complaint-detail__eyebrow">KHIẾU NẠI #{complaint.id}</p>
        <h1 id="complaint-detail-heading">
          <span
            className={`complaints__status complaints__status--${complaint.status.toLowerCase()}`}
          >
            {complaintStatusLabel(complaint.status)}
          </span>
        </h1>
        <dl className="complaint-detail__meta">
          <div>
            <dt>Yêu cầu dịch vụ</dt>
            <dd>#{complaint.serviceRequestId}</dd>
          </div>
          <div>
            <dt>Ngày liên quan</dt>
            <dd>{complaint.relatedDate}</dd>
          </div>
          <div>
            <dt>Ngày tạo</dt>
            <dd>{formatComplaintDateTime(complaint.createdAt)}</dd>
          </div>
          <div>
            <dt>Cập nhật</dt>
            <dd>{formatComplaintDateTime(complaint.updatedAt)}</dd>
          </div>
        </dl>
        <p className="complaint-detail__content">{complaint.content}</p>
      </header>

      {notice && (
        <p className="complaint-detail__notice" role="status">
          {notice}
        </p>
      )}
      {actionError && <ErrorBadge message={actionError} />}

      {isAdmin && complaint.status === "OPEN" && (
        <div className="complaint-detail__admin-actions">
          <button
            type="button"
            disabled={isStatusBusy}
            onClick={() => void handleStartReview()}
          >
            {isStatusBusy ? "Đang xử lý..." : "Bắt đầu xem xét"}
          </button>
        </div>
      )}

      {canDecide && (
        <form className="complaint-detail__decision" onSubmit={handleDecision}>
          <h2>Quyết định khiếu nại</h2>
          <p>
            Quyết định là append-only và kết thúc khiếu nại. Từ chối bắt buộc có
            lý do; chấp nhận có thể kèm lý do.
          </p>
          <div className="complaint-detail__decision-form">
            <label>
              Quyết định
              <select
                className="field-select"
                value={decision}
                onChange={(event) =>
                  setDecision(event.target.value as "ACCEPT" | "REJECT")
                }
                disabled={isDecisionBusy}
              >
                <option value="ACCEPT">Chấp nhận (RESOLVED)</option>
                <option value="REJECT">Từ chối (REJECTED)</option>
              </select>
            </label>
            <label>
              Lý do{decision === "REJECT" ? " (bắt buộc)" : " (tùy chọn)"}
              <textarea
                value={decisionReason}
                onChange={(event) => setDecisionReason(event.target.value)}
                maxLength={500}
                disabled={isDecisionBusy}
              />
            </label>
            <button type="submit" disabled={isDecisionBusy}>
              {isDecisionBusy ? "Đang ghi..." : "Ghi quyết định"}
            </button>
          </div>
        </form>
      )}

      <section
        className="complaint-detail__section"
        aria-labelledby="evidence-heading"
      >
        <h2 id="evidence-heading">Bằng chứng</h2>
        {detail.evidence.length === 0 ? (
          <p className="complaint-detail__empty">Chưa có bằng chứng.</p>
        ) : (
          <ul className="complaint-detail__evidence-list">
            {detail.evidence.map((item) => (
              <li
                key={item.id}
                className={
                  item.deletedAt
                    ? "complaint-detail__evidence complaint-detail__evidence--deleted"
                    : "complaint-detail__evidence"
                }
              >
                <div className="complaint-detail__evidence-body">
                  {item.type === "IMAGE" ? (
                    item.deletedAt ? (
                      <p className="complaint-detail__image-fallback">
                        Ảnh đã bị xóa.
                      </p>
                    ) : (
                      <EvidenceImage
                        complaintId={complaint.id}
                        evidenceId={item.id}
                      />
                    )
                  ) : (
                    <p>
                      <a
                        href={item.url ?? "#"}
                        target="_blank"
                        rel="noreferrer"
                      >
                        {item.url}
                      </a>
                    </p>
                  )}
                  {item.note && (
                    <p className="complaint-detail__note">{item.note}</p>
                  )}
                  <p className="complaint-detail__evidence-meta">
                    {item.type === "IMAGE" && item.sizeBytes !== null
                      ? `${formatFileSize(item.sizeBytes)} · `
                      : ""}
                    {formatComplaintDateTime(item.createdAt)}
                    {item.deletedAt &&
                      ` · Đã xóa ${formatComplaintDateTime(item.deletedAt)}`}
                  </p>
                  {isAdmin &&
                    item.type === "IMAGE" &&
                    item.deletedAt === null && (
                      <button
                        type="button"
                        className="complaint-detail__delete"
                        disabled={deletingEvidenceId === item.id}
                        onClick={() => void handleDeleteEvidence(item)}
                      >
                        {deletingEvidenceId === item.id
                          ? "Đang xóa..."
                          : "Xóa ảnh"}
                      </button>
                    )}
                </div>
              </li>
            ))}
          </ul>
        )}

        {!terminal && (
          <button
            type="button"
            className="complaint-detail__evidence-toggle"
            aria-expanded={showEvidenceForm}
            onClick={() => setShowEvidenceForm((current) => !current)}
          >
            {showEvidenceForm ? "Ẩn biểu mẫu" : "Thêm bằng chứng"}
          </button>
        )}

        {!terminal && showEvidenceForm && (
          <form
            ref={evidenceFormRef}
            className="complaint-detail__evidence-form"
            onSubmit={handleAddEvidence}
          >
            <h3>Thêm bằng chứng</h3>
            <div className="complaint-detail__evidence-form-grid">
              <label>
                Loại bằng chứng
                <select
                  className="field-select"
                  value={evidenceType}
                  onChange={(event) =>
                    setEvidenceType(event.target.value as "IMAGE" | "LINK")
                  }
                  disabled={isEvidenceBusy}
                >
                  <option value="IMAGE">
                    Ảnh (JPEG/PNG/WebP, tối đa 100 MB)
                  </option>
                  <option value="LINK">Liên kết</option>
                </select>
              </label>
              {evidenceType === "IMAGE" ? (
                <label>
                  File ảnh
                  <input
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    onChange={(event) =>
                      setEvidenceFile(event.target.files?.[0] ?? null)
                    }
                    disabled={isEvidenceBusy}
                  />
                </label>
              ) : (
                <label>
                  Liên kết (HTTP/HTTPS)
                  <input
                    type="url"
                    value={evidenceUrl}
                    onChange={(event) => setEvidenceUrl(event.target.value)}
                    maxLength={1000}
                    disabled={isEvidenceBusy}
                  />
                </label>
              )}
              <label>
                Ghi chú (tối đa 500 ký tự)
                <input
                  type="text"
                  value={evidenceNote}
                  onChange={(event) => setEvidenceNote(event.target.value)}
                  maxLength={500}
                  disabled={isEvidenceBusy}
                />
              </label>
              <button type="submit" disabled={isEvidenceBusy}>
                {isEvidenceBusy ? "Đang thêm..." : "Thêm bằng chứng"}
              </button>
            </div>
          </form>
        )}
      </section>

      <section
        className="complaint-detail__section"
        aria-labelledby="messages-heading"
      >
        <h2 id="messages-heading">Trao đổi</h2>
        {detail.messages.length === 0 ? (
          <p className="complaint-detail__empty">Chưa có tin nhắn.</p>
        ) : (
          <ul className="complaint-detail__messages">
            {detail.messages.map((message) => (
              <li
                key={message.id}
                className={
                  message.kind === "INFO_REQUEST"
                    ? "complaint-detail__message complaint-detail__message--info-request"
                    : "complaint-detail__message"
                }
              >
                <p className="complaint-detail__message-meta">
                  <strong>
                    {message.senderDisplayName ?? `#${message.senderId}`}
                  </strong>
                  {" · "}
                  {complaintMessageKindLabel(message.kind)}
                  {" · "}
                  {formatComplaintDateTime(message.createdAt)}
                </p>
                <p className="complaint-detail__message-content">
                  {message.content}
                </p>
              </li>
            ))}
          </ul>
        )}

        {!terminal && (
          <form
            className="complaint-detail__message-form"
            onSubmit={handleAddMessage}
          >
            <label>
              Tin nhắn mới
              <textarea
                value={messageContent}
                onChange={(event) => setMessageContent(event.target.value)}
                disabled={isMessageBusy}
                maxLength={2000}
              />
            </label>
            {showInfoRequestOption && (
              <label className="complaint-detail__checkbox">
                <input
                  type="checkbox"
                  checked={requestMoreInfo}
                  onChange={(event) => setRequestMoreInfo(event.target.checked)}
                  disabled={isMessageBusy}
                />
                Yêu cầu khách hàng bổ sung thông tin
              </label>
            )}
            <button
              type="submit"
              disabled={isMessageBusy || !messageContent.trim()}
            >
              {isMessageBusy ? "Đang gửi..." : "Gửi tin nhắn"}
            </button>
          </form>
        )}

        {terminal && (
          <p className="complaint-detail__empty">
            Khiếu nại đã ở trạng thái cuối — không thể thêm bằng chứng hoặc tin
            nhắn.
          </p>
        )}
      </section>
    </section>
  );
}
