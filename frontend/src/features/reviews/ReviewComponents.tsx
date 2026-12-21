import {
  useEffect,
  useRef,
  useState,
  type FormEvent,
} from "react";
import { createPortal } from "react-dom";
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
  const [isOpen, setIsOpen] = useState(false);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const wasOpenRef = useRef(false);

  useEffect(() => {
    if (isOpen) {
      wasOpenRef.current = true;
      closeRef.current?.focus();
      document.body.classList.add("review-dialog-open");
    } else if (wasOpenRef.current) {
      wasOpenRef.current = false;
      document.body.classList.remove("review-dialog-open");
      triggerRef.current?.focus();
    }

    return () => {
      document.body.classList.remove("review-dialog-open");
    };
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) return;

    function handleKeyDown(event: globalThis.KeyboardEvent): void {
      if (event.key === "Escape" && !saving) {
        setIsOpen(false);
        return;
      }

      if (event.key !== "Tab") return;
      const dialog = document.querySelector<HTMLElement>(
        `[data-review-dialog="${serviceRequestId}"]`,
      );
      const focusable = dialog?.querySelectorAll<HTMLElement>(
        'button:not(:disabled), textarea:not(:disabled), input:not(:disabled)',
      );
      if (!focusable?.length) return;

      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    }

    document.addEventListener("keydown", handleKeyDown);
    return () => document.removeEventListener("keydown", handleKeyDown);
  }, [isOpen, saving, serviceRequestId]);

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

  const dialog = isOpen ? (
    <div
      className="review-dialog-backdrop"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget && !saving) {
          setIsOpen(false);
        }
      }}
    >
      <div
        className="review-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby={`review-dialog-title-${serviceRequestId}`}
        data-review-dialog={serviceRequestId}
      >
        <header className="review-dialog__header">
          <div>
            <p className="review-dialog__eyebrow">
              YÊU CẦU #{serviceRequestId}
            </p>
            <h2 id={`review-dialog-title-${serviceRequestId}`}>
              {existing ? "Đánh giá của bạn" : "Gửi đánh giá"}
            </h2>
          </div>
          <button
            ref={closeRef}
            className="review-dialog__close"
            type="button"
            aria-label="Đóng đánh giá"
            onClick={() => setIsOpen(false)}
            disabled={saving}
          >
            ×
          </button>
        </header>

        <div className="review-dialog__content">
          {error && <ErrorBadge message={error} />}
          {success && <p className="review-success" role="status">{success}</p>}
          {existing ? (
            <div className="review-readonly">
              <p>
                <strong>Rating:</strong> {existing.rating}/5 sao
              </p>
              <p>
                <span
                  className={`review-status review-status--${existing.moderationStatus.toLowerCase()}`}
                >
                  {statusLabel(existing.moderationStatus)}
                </span>
              </p>
              {existing.content && (
                <div className="review-readonly__content">{existing.content}</div>
              )}
            </div>
          ) : (
            <form className="review-form" onSubmit={submit}>
              <fieldset className="review-rating">
                <legend>Rating bắt buộc</legend>
                <div className="review-rating__options">
                  {[1, 2, 3, 4, 5].map((value) => (
                    <label
                      className={`review-rating__option${rating === value ? " review-rating__option--selected" : ""}`}
                      key={value}
                    >
                      <input
                        type="radio"
                        name={`review-rating-${serviceRequestId}`}
                        value={value}
                        checked={rating === value}
                        onChange={() => setRating(value)}
                        disabled={saving}
                      />
                      <span aria-hidden="true">★</span>
                      <span className="review-rating__sr-only">
                        {value} sao
                      </span>
                    </label>
                  ))}
                </div>
                <p className="review-rating__selection" aria-live="polite">
                  {rating > 0
                    ? `Bạn chọn ${rating}/5 sao`
                    : "Chọn từ 1 đến 5 sao"}
                </p>
              </fieldset>
              <label className="review-form__content">
                Nội dung (tùy chọn)
                <textarea
                  value={content}
                  rows={3}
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
          )}
        </div>
      </div>
    </div>
  ) : null;

  return (
    <>
      <div className="review-trigger">
        {existing && (
          <span
            className={`review-status review-status--${existing.moderationStatus.toLowerCase()}`}
          >
            {statusLabel(existing.moderationStatus)}
          </span>
        )}
        <button
          ref={triggerRef}
          className="review-trigger__button"
          type="button"
          aria-haspopup="dialog"
          aria-expanded={isOpen}
          onClick={() => setIsOpen(true)}
        >
          {existing ? "Xem đánh giá" : "Đánh giá"}
        </button>
      </div>
      {dialog && createPortal(dialog, document.body)}
    </>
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
