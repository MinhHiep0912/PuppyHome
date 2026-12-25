import { afterEach, describe, expect, it, vi } from "vitest";
import {
  getNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from "./notificationApi";

const PAGE = {
  content: [
    {
      id: 1,
      type: "REQUEST",
      title: "Yêu cầu dịch vụ mới #12",
      messageRef: "service-request:12",
      read: false,
      createdAt: "2026-01-02T10:00:00",
    },
  ],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
  unreadCount: 1,
};

describe("notificationApi", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.cookie = "XSRF-TOKEN=; Max-Age=0";
  });

  it("requests the first page with pagination parameters", async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json(PAGE));
    vi.stubGlobal("fetch", fetchMock);

    const result = await getNotifications(0, 20);

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/notifications?page=0&size=20",
      expect.objectContaining({
        method: "GET",
        credentials: "same-origin",
      }),
    );
    expect(result.unreadCount).toBe(1);
    expect(result.content[0].messageRef).toBe("service-request:12");
  });

  it("marks a notification read with CSRF header", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json({ ...PAGE.content[0], read: true }));
    vi.stubGlobal("fetch", fetchMock);

    const updated = await markNotificationRead(1);

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/notifications/1/read",
      expect.objectContaining({
        method: "PATCH",
        headers: expect.objectContaining({ "X-XSRF-TOKEN": "csrf-token" }),
      }),
    );
    expect(updated.read).toBe(true);
  });

  it("marks all notifications read and returns remaining count", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json({ unreadCount: 0 }));
    vi.stubGlobal("fetch", fetchMock);

    await expect(markAllNotificationsRead()).resolves.toBe(0);
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/notifications/read-all",
      expect.objectContaining({ method: "POST" }),
    );
  });

  it("surfaces API errors with the HTTP status", async () => {
    vi.stubGlobal(
      "fetch",
      vi
        .fn()
        .mockResolvedValue(
          Response.json({ detail: "Không tìm thấy." }, { status: 404 }),
        ),
    );

    await expect(getNotifications()).rejects.toMatchObject({
      name: "NotificationApiError",
      status: 404,
      message: "Không tìm thấy.",
    });
  });
});
