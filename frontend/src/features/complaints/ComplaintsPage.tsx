import { useEffect, useState, type FormEvent } from "react";
import { Eye } from "lucide-react";
import { getFulfillments } from "../fulfillments/fulfillmentApi";
import { getServiceRequests } from "../service-requests/serviceRequestApi";
import type { ServiceRequest } from "../service-requests/serviceRequest";
import { ErrorBadge } from "../shared/ErrorBadge";
import {
  createComplaint,
  describeComplaintError,
  getComplaints,
} from "./complaintApi";
import type { Complaint } from "./complaint";
import { ComplaintContent } from "./ComplaintContent";
import { complaintStatusLabel } from "./complaintUi";
import "./ComplaintsPage.css";

export type ComplaintsVariant = "customer" | "employee" | "admin";

interface ComplaintsPageProps {
  variant: ComplaintsVariant;
}

const VARIANT_COPY: Record<
  ComplaintsVariant,
  { eyebrow: string; heading: string; description: string }
> = {
  customer: {
    eyebrow: "KHIẾU NẠI",
    heading: "Khiếu nại của tôi",
    description:
      "Tạo và theo dõi khiếu nại gắn với một ngày dịch vụ của yêu cầu đang thực hiện.",
  },
  employee: {
    eyebrow: "KHIẾU NẠI",
    heading: "Khiếu nại liên quan",
    description:
      "Các khiếu nại thuộc yêu cầu bạn từng được phân công. Bạn có thể xem, nhắn tin và bổ sung bằng chứng.",
  },
  admin: {
    eyebrow: "QUẢN TRỊ",
    heading: "Hàng chờ khiếu nại",
    description:
      "Xem xét, yêu cầu bổ sung và ra quyết định cho các khiếu nại của khách hàng.",
  },
};

function complaintDetailHref(variant: ComplaintsVariant, id: number): string {
  const base =
    variant === "admin"
      ? "/admin/complaints"
      : variant === "employee"
        ? "/employee/complaints"
        : "/customer/complaints";
  return `${base}/${id}`;
}

function formatDate(value: string): string {
  return value.split(".")[0].replace("T", " ");
}

export function ComplaintsPage({ variant }: ComplaintsPageProps) {
  const [complaints, setComplaints] = useState<Complaint[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [retryKey, setRetryKey] = useState(0);

  const [requests, setRequests] = useState<ServiceRequest[]>([]);
  const [serviceRequestId, setServiceRequestId] = useState("");
  const [relatedDates, setRelatedDates] = useState<string[]>([]);
  const [datesLoading, setDatesLoading] = useState(false);
  const [datesError, setDatesError] = useState<string | null>(null);
  const [relatedDate, setRelatedDate] = useState("");
  const [content, setContent] = useState("");
  const [isSaving, setIsSaving] = useState(false);

  const copy = VARIANT_COPY[variant];
  const canCreate = variant === "customer";

  useEffect(() => {
    let cancelled = false;

    async function loadPage(): Promise<void> {
      setIsLoading(true);
      setLoadError(null);
      try {
        const complaintData = await getComplaints();
        if (cancelled) {
          return;
        }
        setComplaints(complaintData);
        if (canCreate) {
          const requestData = await getServiceRequests();
          if (!cancelled) {
            setRequests(
              requestData.filter((request) => request.status === "IN_PROGRESS"),
            );
          }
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

    void loadPage();
    return () => {
      cancelled = true;
    };
  }, [canCreate, retryKey]);

  async function handleRequestChange(nextId: string): Promise<void> {
    setServiceRequestId(nextId);
    setRelatedDate("");
    setRelatedDates([]);
    setDatesError(null);
    if (!nextId) {
      return;
    }
    setDatesLoading(true);
    try {
      const entries = await getFulfillments(Number(nextId));
      setRelatedDates(
        [...new Set(entries.map((entry) => entry.serviceDate))].sort(),
      );
    } catch (error: unknown) {
      setDatesError(describeComplaintError(error));
    } finally {
      setDatesLoading(false);
    }
  }

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!serviceRequestId || !relatedDate || !content.trim()) {
      return;
    }
    setIsSaving(true);
    setActionError(null);
    setNotice(null);
    try {
      const created = await createComplaint(Number(serviceRequestId), {
        relatedDate,
        content: content.trim(),
      });
      setComplaints((current) =>
        [created, ...current].sort((a, b) => b.id - a.id),
      );
      setNotice(`Đã tạo khiếu nại #${created.id}.`);
      setServiceRequestId("");
      setRelatedDate("");
      setRelatedDates([]);
      setContent("");
    } catch (error: unknown) {
      setActionError(describeComplaintError(error));
    } finally {
      setIsSaving(false);
    }
  }

  return (
    <section className="complaints" aria-labelledby="complaints-heading">
      <header className="complaints__heading">
        <p className="complaints__eyebrow">{copy.eyebrow}</p>
        <h1 id="complaints-heading">{copy.heading}</h1>
        <p>{copy.description}</p>
      </header>

      {notice && (
        <p className="complaints__notice" role="status">
          {notice}
        </p>
      )}
      {actionError && <ErrorBadge message={actionError} />}

      {isLoading && (
        <div className="complaints__state" role="status">
          Đang tải khiếu nại...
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

      {!isLoading && !loadError && (
        <>
          {canCreate && (
            <form className="complaint-form" onSubmit={handleCreate}>
              <h2>Tạo khiếu nại mới</h2>
              <label>
                Yêu cầu dịch vụ đang thực hiện
                <select
                  className="field-select"
                  required
                  value={serviceRequestId}
                  onChange={(event) =>
                    void handleRequestChange(event.target.value)
                  }
                  disabled={isSaving || requests.length === 0}
                >
                  <option value="">Chọn yêu cầu</option>
                  {requests.map((request) => (
                    <option key={request.id} value={request.id}>
                      #{request.id} — {request.snapshotServiceName} (
                      {formatDate(request.startAt)} →{" "}
                      {formatDate(request.endAt)})
                    </option>
                  ))}
                </select>
              </label>
              {requests.length === 0 && (
                <p className="complaints__hint">
                  Không có yêu cầu nào đang thực hiện để khiếu nại.
                </p>
              )}
              <label>
                Ngày dịch vụ liên quan
                <select
                  className="field-select"
                  required
                  value={relatedDate}
                  onChange={(event) => setRelatedDate(event.target.value)}
                  disabled={
                    isSaving ||
                    datesLoading ||
                    !serviceRequestId ||
                    relatedDates.length === 0
                  }
                >
                  <option value="">
                    {datesLoading
                      ? "Đang tải lịch ngày..."
                      : "Chọn ngày trong timeline"}
                  </option>
                  {relatedDates.map((date) => (
                    <option key={date} value={date}>
                      {date}
                    </option>
                  ))}
                </select>
              </label>
              {datesError && (
                <p className="complaints__error" role="alert">
                  {datesError}
                </p>
              )}
              {!datesLoading &&
                serviceRequestId &&
                relatedDates.length === 0 &&
                !datesError && (
                  <p className="complaints__hint">
                    Yêu cầu này chưa có ngày dịch vụ nào trong timeline.
                  </p>
                )}
              <label>
                Nội dung khiếu nại
                <textarea
                  required
                  value={content}
                  onChange={(event) => setContent(event.target.value)}
                  disabled={isSaving}
                  maxLength={2000}
                />
              </label>
              <p className="complaint-form__hint">
                Khiếu nại được tạo trước; sau đó mở trang chi tiết để đính kèm
                ảnh bằng chứng (JPEG/PNG/WebP).
              </p>
              <button
                type="submit"
                className="complaint-form__submit"
                disabled={
                  isSaving ||
                  !serviceRequestId ||
                  !relatedDate ||
                  !content.trim()
                }
              >
                {isSaving ? "Đang gửi..." : "Gửi khiếu nại"}
              </button>
            </form>
          )}

          <section
            className="complaints__list"
            aria-labelledby="complaint-list-heading"
          >
            <h2 id="complaint-list-heading">Danh sách khiếu nại</h2>
            {complaints.length === 0 ? (
              <div className="complaints__state">
                <p>Chưa có khiếu nại nào.</p>
              </div>
            ) : (
              <div className="complaints__table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th scope="col">Khiếu nại</th>
                      {variant === "admin" && <th scope="col">Khách hàng</th>}
                      <th scope="col">Yêu cầu</th>
                      <th scope="col">Ngày liên quan</th>
                      <th scope="col">Trạng thái</th>
                      <th scope="col">Ngày tạo</th>
                    </tr>
                  </thead>
                  <tbody>
                    {complaints.map((complaint) => (
                      <tr key={complaint.id}>
                        <td>
                          <div className="complaints__id-row">
                            <span className="complaints__id">
                              #{complaint.id}
                            </span>
                            <a
                              className="complaints__detail-link"
                              href={complaintDetailHref(variant, complaint.id)}
                            >
                              <Eye size={14} aria-hidden="true" />
                              Chi tiết
                            </a>
                          </div>
                          <ComplaintContent content={complaint.content} />
                        </td>
                        {variant === "admin" && (
                          <td>Khách hàng #{complaint.customerId}</td>
                        )}
                        <td>#{complaint.serviceRequestId}</td>
                        <td>{complaint.relatedDate}</td>
                        <td>
                          <span
                            className={`complaints__status complaints__status--${complaint.status.toLowerCase()}`}
                          >
                            {complaintStatusLabel(complaint.status)}
                          </span>
                        </td>
                        <td>{formatDate(complaint.createdAt)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}
    </section>
  );
}
