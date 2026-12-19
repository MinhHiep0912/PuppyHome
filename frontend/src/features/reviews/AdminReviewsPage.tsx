import { useEffect, useState } from "react";
import { ErrorBadge } from "../shared/ErrorBadge";
import { getAdminReviews, moderateReview } from "./reviewApi";
import type { Review, ReviewModerationStatus } from "./review";
import "./ReviewComponents.css";

const filters: Array<ReviewModerationStatus | "ALL"> = [
  "ALL",
  "PENDING",
  "APPROVED",
  "REJECTED",
];

function statusLabel(status: ReviewModerationStatus): string {
  if (status === "APPROVED") return "Đã duyệt";
  if (status === "REJECTED") return "Bị từ chối";
  return "Chờ duyệt";
}

export function AdminReviewsPage() {
  const [reviews, setReviews] = useState<Review[]>([]);
  const [filter, setFilter] = useState<ReviewModerationStatus | "ALL">("ALL");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reasons, setReasons] = useState<Record<number, string>>({});
  const [pendingId, setPendingId] = useState<number | null>(null);

  useEffect(() => {
    let cancelled = false;
    void getAdminReviews(filter === "ALL" ? undefined : filter)
      .then((data) => {
        if (!cancelled) setReviews(data);
      })
      .catch((caughtError: unknown) => {
        if (!cancelled) {
          setError(
            caughtError instanceof Error
              ? caughtError.message
              : "Không thể tải danh sách đánh giá.",
          );
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [filter]);

  async function moderate(id: number, status: "APPROVED" | "REJECTED") {
    setPendingId(id);
    setError(null);
    try {
      const result = await moderateReview(id, {
        status,
        reason: reasons[id]?.trim() || null,
      });
      setReviews((current) =>
        current.map((review) => (review.id === id ? result.review : review)),
      );
    } catch (caughtError: unknown) {
      setError(
        caughtError instanceof Error
          ? caughtError.message
          : "Không thể cập nhật đánh giá.",
      );
    } finally {
      setPendingId(null);
    }
  }

  return (
    <section className="admin-reviews" aria-labelledby="admin-reviews-heading">
      <header>
        <p className="service-requests__eyebrow">QUẢN TRỊ</p>
        <h1 id="admin-reviews-heading">Kiểm duyệt đánh giá</h1>
        <p>Xem và duyệt review; không có thao tác xóa hoặc sửa nội dung.</p>
      </header>

      <div className="admin-review-filters" aria-label="Lọc trạng thái">
        {filters.map((item) => (
          <button
            key={item}
            type="button"
            aria-pressed={filter === item}
            onClick={() => {
              setLoading(true);
              setError(null);
              setFilter(item);
            }}
          >
            {item === "ALL" ? "Tất cả" : statusLabel(item)}
          </button>
        ))}
      </div>

      {loading && (
        <div className="state-panel" role="status">
          Đang tải đánh giá...
        </div>
      )}
      {!loading && error && <ErrorBadge message={error} />}
      {!loading && !error && reviews.length === 0 && (
        <div className="state-panel">
          <h2>Không có đánh giá</h2>
          <p>Không có review phù hợp bộ lọc hiện tại.</p>
        </div>
      )}
      {!loading && !error && reviews.length > 0 && (
        <ul className="admin-reviews__list">
          {reviews.map((review) => (
            <li className="admin-review-card" key={review.id}>
              <div>
                <span
                  className={`admin-review-status admin-review-status--${review.moderationStatus.toLowerCase()}`}
                >
                  {statusLabel(review.moderationStatus)}
                </span>
                <p>
                  <strong>
                    {review.customerDisplayName ?? `Customer #${review.userId}`}
                  </strong>
                </p>
                <p>
                  Yêu cầu #{review.serviceRequestId} · Dịch vụ #
                  {review.serviceId}
                </p>
                <p>
                  Rating: <strong>{review.rating}/5</strong>
                </p>
                {review.content && <p>{review.content}</p>}
              </div>
              <div className="admin-review-card__actions">
                <label>
                  Lý do (tùy chọn)
                  <textarea
                    maxLength={500}
                    value={reasons[review.id] ?? ""}
                    onChange={(event) =>
                      setReasons((current) => ({
                        ...current,
                        [review.id]: event.target.value,
                      }))
                    }
                    disabled={pendingId === review.id}
                  />
                  <span className="review-counter">
                    {(reasons[review.id] ?? "").length}/500
                  </span>
                </label>
                <button
                  type="button"
                  disabled={pendingId === review.id}
                  onClick={() => void moderate(review.id, "APPROVED")}
                >
                  Duyệt
                </button>
                <button
                  type="button"
                  disabled={pendingId === review.id}
                  onClick={() => void moderate(review.id, "REJECTED")}
                >
                  Từ chối
                </button>
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
