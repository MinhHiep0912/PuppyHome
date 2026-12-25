import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { NotificationBell } from "./NotificationBell";

const UNREAD_ITEM = {
  id: 1,
  type: "REQUEST",
  title: "Yêu cầu dịch vụ mới #12",
  messageRef: "service-request:12",
  read: false,
  createdAt: "2026-01-02T10:00:00",
};

const READ_ITEM = {
  id: 2,
  type: "NEWS",
  title: null,
  messageRef: "news:abc",
  read: true,
  createdAt: "2026-01-01T10:00:00",
};

function pageResponse(unreadCount = 1) {
  return Response.json({
    content: [UNREAD_ITEM, READ_ITEM],
    page: 0,
    size: 20,
    totalElements: 2,
    totalPages: 1,
    unreadCount,
  });
}

function mockFetch(handler?: (url: string) => Response | undefined) {
  const fetchMock = vi.fn().mockImplementation((input: RequestInfo | URL) => {
    const url = String(input);
    const custom = handler?.(url);
    if (custom) {
      return Promise.resolve(custom);
    }
    if (url.startsWith("/api/notifications?")) {
      return Promise.resolve(pageResponse());
    }
    if (url === "/api/auth/csrf") {
      return Promise.resolve(new Response(null, { status: 204 }));
    }
    if (url === "/api/notifications/1/read") {
      return Promise.resolve(Response.json({ ...UNREAD_ITEM, read: true }));
    }
    if (url === "/api/notifications/read-all") {
      return Promise.resolve(Response.json({ unreadCount: 0 }));
    }
    return Promise.resolve(new Response(null, { status: 404 }));
  });
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

describe("NotificationBell", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.useRealTimers();
    document.cookie = "XSRF-TOKEN=; Max-Age=0";
  });

  it("shows the unread badge and lists notifications in the panel", async () => {
    mockFetch();
    render(<NotificationBell rolePrefix="/admin" />);

    const button = await screen.findByRole("button", {
      name: "Thông báo, 1 chưa đọc",
    });
    expect(button).toHaveAttribute("aria-expanded", "false");

    fireEvent.click(button);

    expect(
      await screen.findByText("Yêu cầu dịch vụ mới #12"),
    ).toBeInTheDocument();
    expect(screen.getByText("Tin tức")).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: /Yêu cầu dịch vụ mới #12/ }),
    ).toHaveAttribute("href", "/admin/service-requests");
  });

  it("marks a single notification read when clicked", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = mockFetch();
    render(<NotificationBell rolePrefix="/admin" />);

    fireEvent.click(await screen.findByRole("button", { name: /Thông báo/ }));
    fireEvent.click(await screen.findByText("Yêu cầu dịch vụ mới #12"));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        "/api/notifications/1/read",
        expect.objectContaining({
          method: "PATCH",
          headers: expect.objectContaining({ "X-XSRF-TOKEN": "csrf-token" }),
        }),
      );
    });

    await waitFor(() => {
      expect(
        screen.getByRole("button", { name: "Thông báo" }),
      ).toBeInTheDocument();
    });
  });

  it("marks all notifications read from the panel action", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = mockFetch();
    render(<NotificationBell rolePrefix="/customer" />);

    fireEvent.click(await screen.findByRole("button", { name: /Thông báo/ }));
    fireEvent.click(
      await screen.findByRole("button", {
        name: "Đánh dấu đã đọc tất cả",
      }),
    );

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        "/api/notifications/read-all",
        expect.objectContaining({ method: "POST" }),
      );
    });
  });

  it("shows an empty state when there are no notifications", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn().mockImplementation((input: RequestInfo | URL) => {
        const url = String(input);
        if (url.startsWith("/api/notifications?")) {
          return Promise.resolve(
            Response.json({
              content: [],
              page: 0,
              size: 20,
              totalElements: 0,
              totalPages: 0,
              unreadCount: 0,
            }),
          );
        }
        return Promise.resolve(new Response(null, { status: 404 }));
      }),
    );
    render(<NotificationBell rolePrefix="/employee" />);

    fireEvent.click(await screen.findByRole("button", { name: "Thông báo" }));

    expect(await screen.findByText("Chưa có thông báo.")).toBeInTheDocument();
  });
});
