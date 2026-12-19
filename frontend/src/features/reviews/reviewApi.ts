import { fetchCsrfToken, getResponseErrorMessage } from "../auth/authApi";
import type { Review, ReviewDetail } from "./review";

const CSRF_HEADER_NAME = "X-XSRF-TOKEN";

async function mutationHeaders(): Promise<HeadersInit> {
  return {
    "Content-Type": "application/json",
    [CSRF_HEADER_NAME]: await fetchCsrfToken(),
  };
}

async function requestJson<T>(
  path: string,
  init: RequestInit,
  fallbackMessage: string,
): Promise<T> {
  const response = await fetch(path, {
    credentials: "same-origin",
    ...init,
  });
  if (!response.ok) {
    throw new Error(await getResponseErrorMessage(response, fallbackMessage));
  }
  return (await response.json()) as T;
}

export async function createReview(
  serviceRequestId: number,
  input: { rating: number; content?: string | null },
): Promise<Review> {
  return requestJson(
    `/api/service-requests/${serviceRequestId}/reviews`,
    {
      method: "POST",
      headers: await mutationHeaders(),
      body: JSON.stringify(input),
    },
    "Không thể gửi đánh giá.",
  );
}

export async function getPublicReviews(serviceId: number): Promise<Review[]> {
  return requestJson(
    `/api/services/${serviceId}/reviews`,
    { method: "GET" },
    "Không thể tải đánh giá công khai.",
  );
}

export async function getMyReviews(): Promise<Review[]> {
  return requestJson(
    "/api/reviews/mine",
    { method: "GET" },
    "Không thể tải đánh giá của bạn.",
  );
}

export async function getAdminReviews(status?: string): Promise<Review[]> {
  const query = status ? `?status=${encodeURIComponent(status)}` : "";
  return requestJson(
    `/api/admin/reviews${query}`,
    { method: "GET" },
    "Không thể tải danh sách đánh giá.",
  );
}

export async function getAdminReviewDetail(id: number): Promise<ReviewDetail> {
  return requestJson(
    `/api/admin/reviews/${id}`,
    { method: "GET" },
    "Không thể tải chi tiết đánh giá.",
  );
}

export async function moderateReview(
  id: number,
  input: { status: "APPROVED" | "REJECTED"; reason?: string | null },
): Promise<ReviewDetail> {
  return requestJson(
    `/api/admin/reviews/${id}/moderation`,
    {
      method: "PATCH",
      headers: await mutationHeaders(),
      body: JSON.stringify(input),
    },
    "Không thể cập nhật trạng thái đánh giá.",
  );
}
