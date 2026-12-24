import { fetchCsrfToken, getResponseErrorMessage } from "../auth/authApi";
import type { AppNotification, NotificationPage } from "./notification";

const CSRF_HEADER_NAME = "X-XSRF-TOKEN";
const PAGE_SIZE = 20;

export class NotificationApiError extends Error {
  public readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "NotificationApiError";
    this.status = status;
  }
}

async function throwResponseError(
  response: Response,
  fallbackMessage: string,
): Promise<never> {
  throw new NotificationApiError(
    await getResponseErrorMessage(response, fallbackMessage),
    response.status,
  );
}

export async function getNotifications(
  page = 0,
  size = PAGE_SIZE,
): Promise<NotificationPage> {
  const query = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  const response = await fetch(`/api/notifications?${query.toString()}`, {
    method: "GET",
    credentials: "same-origin",
  });

  if (!response.ok) {
    await throwResponseError(response, "Không thể tải thông báo.");
  }

  return (await response.json()) as NotificationPage;
}

async function sendMutation(
  url: string,
  method: "PATCH" | "POST",
): Promise<Response> {
  const csrfToken = await fetchCsrfToken();
  const response = await fetch(url, {
    method,
    credentials: "same-origin",
    headers: {
      [CSRF_HEADER_NAME]: csrfToken,
    },
  });

  if (!response.ok) {
    await throwResponseError(response, "Thao tác thông báo không thành công.");
  }

  return response;
}

export async function markNotificationRead(
  id: number,
): Promise<AppNotification> {
  const response = await sendMutation(`/api/notifications/${id}/read`, "PATCH");
  return (await response.json()) as AppNotification;
}

export async function markAllNotificationsRead(): Promise<number> {
  const response = await sendMutation("/api/notifications/read-all", "POST");
  const body = (await response.json()) as { unreadCount?: number };
  return body.unreadCount ?? 0;
}
