import { afterEach, describe, expect, it, vi } from "vitest";
import {
  createFulfillmentDecision,
  getFulfillments,
  upsertFulfillment,
} from "./fulfillmentApi";

const entryPayload = {
  id: 7,
  serviceRequestId: 12,
  serviceDate: "2026-12-01",
  periodStartAt: "2026-12-01T10:00:00",
  periodEndAt: "2026-12-01T15:00:00",
  status: "DONE",
  result: "Xong",
  filledBy: 3,
  filledByDisplayName: "Nhân viên A",
  updatedBy: 3,
  updatedByDisplayName: "Nhân viên A",
  createdAt: "2026-12-01T11:00:00",
  updatedAt: "2026-12-01T11:00:00",
  requiresReview: false,
};

describe("fulfillmentApi", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.cookie = "XSRF-TOKEN=; Max-Age=0";
  });

  it("fetches fulfillment timeline for a service request", async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json([entryPayload]));
    vi.stubGlobal("fetch", fetchMock);

    const entries = await getFulfillments(12);

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/service-requests/12/fulfillments",
      expect.objectContaining({ method: "GET" }),
    );
    expect(entries[0]?.status).toBe("DONE");
    expect(entries[0]?.requiresReview).toBe(false);
  });

  it("upserts fulfillment with CSRF header and JSON body", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json(entryPayload));
    vi.stubGlobal("fetch", fetchMock);

    await upsertFulfillment(12, {
      serviceDate: "2026-12-01",
      status: "MISSED",
      result: null,
    });

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/service-requests/12/fulfillments",
      expect.objectContaining({
        method: "POST",
        headers: expect.objectContaining({
          "X-XSRF-TOKEN": "csrf-token",
          "Content-Type": "application/json",
        }),
        body: JSON.stringify({
          serviceDate: "2026-12-01",
          status: "MISSED",
          result: null,
        }),
      }),
    );
  });

  it("creates carry-over decision and returns new endAt", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const decisionPayload = {
      id: 1,
      serviceRequestId: 12,
      adminId: 1,
      daysCompensated: 2,
      reason: "Bù ngày",
      decidedAt: "2026-12-02T10:00:00",
      createdAt: "2026-12-02T10:00:00",
      endAt: "2027-01-01T10:00:00",
    };
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json(decisionPayload));
    vi.stubGlobal("fetch", fetchMock);

    const decision = await createFulfillmentDecision(12, {
      daysCompensated: 2,
      reason: "Bù ngày",
    });

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/service-requests/12/fulfillment-decisions",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ daysCompensated: 2, reason: "Bù ngày" }),
      }),
    );
    expect(decision.endAt).toBe("2027-01-01T10:00:00");
  });

  it("surfaces FULFILLMENT_NOT_ALLOWED conflicts", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        Response.json({ detail: "FULFILLMENT_NOT_ALLOWED" }, { status: 409 }),
      );
    vi.stubGlobal("fetch", fetchMock);

    await expect(
      upsertFulfillment(12, {
        serviceDate: "2026-12-01",
        status: "DONE",
      }),
    ).rejects.toMatchObject({
      name: "FulfillmentApiError",
      status: 409,
      message: "FULFILLMENT_NOT_ALLOWED",
    });
  });
});
