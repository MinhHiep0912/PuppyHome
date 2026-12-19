import { useEffect, useState, type FormEvent } from "react";
import { ErrorBadge } from "../shared/ErrorBadge";
import { createReview, getPublicReviews } from "./reviewApi";
import type { Review } from "./review";
import "./ReviewComponents.css";

export function CustomerReviewForm({
  serviceRequestId,
  existing,
  onCreated,
}: {
  serviceRequestId: number;
  existing: Review | null;
  onCreated: (review: Review) => void;
}) {
  const [rating, setRating] = useState<number>(0);
  const [content, setContent] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  if (existing) {
    return (
      <div className="review-panel" aria-label="Trạng thái đánh giá">
        <h3>Đánh giá của bạn</h3>
        <p>
          Xếp hạng: <strong>{existing.rating}/5</strong>
        </p>
        {existing.content && <p>{existing.content}</p>}
        <span
          className={`review-status review-status--${existing.moderationStatus.toLowerCase()}`}
        >
          {statusLabel(existing.moderationStatus)}
        </span>
      </div>
    );
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (rating < 1 || rating > 5) {
      setError("Vui lòng chọn rating từ 1 đến 5.");
      return;
    }
    if (content.trim().length > 1000) {
      setError("Nội dung đánh giá tối đa 1000 ký tự.");
      return;
    }
    setSaving(true);
    setError(null);
    setSuccess(null);
    try {
      const created = await createReview(serviceRequestId, {
        rating,
        content: content.trim() || null,
      });
      setSuccess("Đánh giá đã được gửi và đang chờ duyệt.");
      onCreated(created);
    } catch (caughtError: unknown) {
      setError(
        caughtError instanceof Error
          ? caughtError.message
          : "Không thể gửi đánh giá.",
      );
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="review-panel">
      <h3>Gửi đánh giá</h3>
      {error && <ErrorBadge message={error} />}
      {success && <p role="status">{success}</p>}
      <form className="review-form" onSubmit={submit}>
        <label>
          Rating bắt buộc
          <span className="review-rating" role="radiogroup" aria-label="Rating">
            {[1, 2, 3, 4, 5].map((value) => (
              <button
                key={value}
                type="button"
                role="radio"
                aria-checked={rating === value}
                aria-label={`${value} sao`}
                aria-pressed={rating === value}
                onClick={() => setRating(value)}
                disabled={saving}
              >
                {value}
              </button>
            ))}
          </span>
        </label>
        <label>
          Nội dung (tùy chọn)
          <textarea
            value={content}
            maxLength={1000}
            onChange={(event) => setContent(event.target.value)}
            disabled={saving}
            placeholder="Chia sẻ trải nghiệm của bạn"
          />
          <span className="review-counter">{content.length}/1000</span>
        </label>
        <button className="review-submit" type="submit" disabled={saving}>
          {saving ? "Đang gửi..." : "Gửi đánh giá"}
        </button>
      </form>
    </div>
  );
}

export function PublicReviewList({ serviceId }: { serviceId: number }) {
  const [reviews, setReviews] = useState<Review[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    void getPublicReviews(serviceId)
      .then((data) => {
        if (!cancelled) setReviews(data);
      })
      .catch((caughtError: unknown) => {
        if (!cancelled) {
          setError(
            caughtError instanceof Error
              ? caughtError.message
              : "Không thể tải đánh giá.",
          );
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [serviceId]);

  return (
    <section className="public-review-list" aria-label="Đánh giá công khai">
      <h3>Đánh giá đã duyệt</h3>
      {loading && <p role="status">Đang tải đánh giá...</p>}
      {!loading && error && <ErrorBadge message={error} />}
      {!loading && !error && reviews.length === 0 && (
        <p>Chưa có đánh giá công khai.</p>
      )}
      {!loading && !error && reviews.length > 0 && (
        <ul>
          {reviews.map((review) => (
            <li key={review.id}>
              <strong>{review.rating}/5 sao</strong>
              {review.customerDisplayName && (
                <span className="review-metadata">
                  {" "}
                  — {review.customerDisplayName}
                </span>
              )}
              {review.content && <p>{review.content}</p>}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function statusLabel(status: Review["moderationStatus"]): string {
  if (status === "APPROVED") return "Đã duyệt";
  if (status === "REJECTED") return "Bị từ chối";
  return "Chờ duyệt";
}
