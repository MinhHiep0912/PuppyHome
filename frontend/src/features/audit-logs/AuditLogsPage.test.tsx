import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { AuditLogsPage } from "./AuditLogsPage";

const LOG_ENTRY = {
  id: 1,
  actorId: 7,
  actorDisplayName: "Admin One",
  action: "SERVICE_REQUEST_CREATE",
  objectType: "SERVICE_REQUEST",
  objectId: 12,
  beforeSummary: null,
  afterSummary: '{"fields":{"status":"NEW"}}',
  changeReason: null,
  ip: "127.0.0.1",
  createdAt: "2026-01-02T10:00:00",
};

function pageResponse(content = [LOG_ENTRY], totalElements = 1) {
  return Response.json({
    content,
    page: 0,
    size: 20,
    totalElements,
    totalPages: Math.max(1, Math.ceil(totalElements / 20)),
  });
}

describe("AuditLogsPage", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("renders audit entries in a table", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(pageResponse()));

    render(<AuditLogsPage />);

    expect(
      await screen.findByRole("heading", { name: "Nhật ký kiểm toán" }),
    ).toBeInTheDocument();
    expect(await screen.findByText("Admin One")).toBeInTheDocument();
    expect(screen.getByText("SERVICE_REQUEST_CREATE")).toBeInTheDocument();
    expect(screen.getByText("SERVICE_REQUEST #12")).toBeInTheDocument();
    expect(screen.getByText("127.0.0.1")).toBeInTheDocument();
  });

  it("sends applied filters as query parameters", async () => {
    const fetchMock = vi.fn().mockResolvedValue(pageResponse());
    vi.stubGlobal("fetch", fetchMock);

    render(<AuditLogsPage />);
    await screen.findByText("Admin One");

    fireEvent.change(screen.getByLabelText("Action"), {
      target: { value: "NEWS_CREATE" },
    });
    fireEvent.change(screen.getByLabelText("Object type"), {
      target: { value: "NEWS" },
    });
    fireEvent.change(screen.getByLabelText("Object ID"), {
      target: { value: "3" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Lọc" }));

    await waitFor(() => {
      expect(fetchMock).toHaveBeenCalledWith(
        expect.stringContaining("action=NEWS_CREATE"),
        expect.any(Object),
      );
    });
    const lastUrl = String(
      fetchMock.mock.calls[fetchMock.mock.calls.length - 1][0],
    );
    expect(lastUrl).toContain("objectType=NEWS");
    expect(lastUrl).toContain("objectId=3");
  });

  it("shows a forbidden state for non-admin users", async () => {
    vi.stubGlobal(
      "fetch",
      vi
        .fn()
        .mockResolvedValue(
          Response.json({ detail: "Forbidden" }, { status: 403 }),
        ),
    );

    render(<AuditLogsPage />);

    expect(
      await screen.findByRole("heading", { name: "Không có quyền truy cập" }),
    ).toBeInTheDocument();
  });

  it("shows an empty state when no logs match", async () => {
    vi.stubGlobal("fetch", vi.fn().mockResolvedValue(pageResponse([], 0)));

    render(<AuditLogsPage />);

    expect(await screen.findByText("Chưa có nhật ký")).toBeInTheDocument();
  });
});
