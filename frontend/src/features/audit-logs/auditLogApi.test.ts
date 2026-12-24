import { afterEach, describe, expect, it, vi } from "vitest";
import { getAuditLogs } from "./auditLogApi";

const PAGE = {
  content: [
    {
      id: 1,
      actorId: 7,
      actorDisplayName: "Admin One",
      action: "SERVICE_REQUEST_CREATE",
      objectType: "SERVICE_REQUEST",
      objectId: 12,
      beforeSummary: null,
      afterSummary: "{\"fields\":{}}",
      changeReason: null,
      ip: "127.0.0.1",
      createdAt: "2026-01-02T10:00:00",
    },
  ],
  page: 0,
  size: 20,
  totalElements: 1,
  totalPages: 1,
};

describe("auditLogApi", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("requests the first page without filters", async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json(PAGE));
    vi.stubGlobal("fetch", fetchMock);

    const result = await getAuditLogs({}, 0, 20);

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/admin/audit-logs?page=0&size=20",
      expect.objectContaining({
        method: "GET",
        credentials: "same-origin",
      }),
    );
    expect(result.content[0].actorDisplayName).toBe("Admin One");
  });

  it("serializes every supported filter into query parameters", async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json(PAGE));
    vi.stubGlobal("fetch", fetchMock);

    await getAuditLogs(
      {
        actorId: 7,
        action: "NEWS_CREATE",
        objectType: "NEWS",
        objectId: 3,
        fromDate: "2026-01-01T00:00:00",
        toDate: "2026-01-31T23:59:59.999999",
      },
      2,
      10,
    );

    const url = new URL(
      String(fetchMock.mock.calls[0][0]),
      "http://localhost",
    );
    expect(url.pathname).toBe("/api/admin/audit-logs");
    expect(url.searchParams.get("page")).toBe("2");
    expect(url.searchParams.get("size")).toBe("10");
    expect(url.searchParams.get("actorId")).toBe("7");
    expect(url.searchParams.get("action")).toBe("NEWS_CREATE");
    expect(url.searchParams.get("objectType")).toBe("NEWS");
    expect(url.searchParams.get("objectId")).toBe("3");
    expect(url.searchParams.get("fromDate")).toBe("2026-01-01T00:00:00");
    expect(url.searchParams.get("toDate")).toBe(
      "2026-01-31T23:59:59.999999",
    );
  });

  it("surfaces API errors with the HTTP status", async () => {
    vi.stubGlobal(
      "fetch",
      vi
        .fn()
        .mockResolvedValue(
          Response.json({ detail: "Forbidden" }, { status: 403 }),
        ),
    );

    await expect(getAuditLogs({})).rejects.toMatchObject({
      name: "AuditLogApiError",
      status: 403,
      message: "Forbidden",
    });
  });
});
