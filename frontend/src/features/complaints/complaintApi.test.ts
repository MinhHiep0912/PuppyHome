import { afterEach, describe, expect, it, vi } from "vitest";
import {
  addComplaintMessage,
  addImageEvidence,
  addLinkEvidence,
  createComplaint,
  createComplaintDecision,
  deleteEvidence,
  describeComplaintError,
  ComplaintApiError,
  getComplaint,
  getComplaints,
  getEvidenceContentUrl,
  updateComplaintStatus,
} from "./complaintApi";
import type { Complaint, ComplaintDetail } from "./complaint";

const complaintPayload: Complaint = {
  id: 5,
  serviceRequestId: 12,
  customerId: 7,
  relatedDate: "2026-12-01",
  content: "Dịch vụ không đúng hẹn",
  status: "OPEN",
  createdAt: "2026-12-02T10:00:00",
  updatedAt: "2026-12-02T10:00:00",
};

const detailPayload: ComplaintDetail = {
  complaint: complaintPayload,
  evidence: [
    {
      id: 9,
      complaintId: 5,
      type: "LINK",
      url: "https://example.com/proof",
      mimeType: null,
      sizeBytes: null,
      note: "Bằng chứng",
      uploadedBy: 7,
      createdAt: "2026-12-02T11:00:00",
      deletedAt: null,
      deletedBy: null,
    },
  ],
  messages: [
    {
      id: 3,
      complaintId: 5,
      senderId: 7,
      senderDisplayName: "Khách A",
      kind: "MESSAGE",
      content: "Nội dung khiếu nại",
      createdAt: "2026-12-02T10:05:00",
    },
  ],
};

describe("complaintApi", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.cookie = "XSRF-TOKEN=; Max-Age=0";
  });

  it("fetches the complaint list scoped by the server", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(Response.json([complaintPayload]));
    vi.stubGlobal("fetch", fetchMock);

    const complaints = await getComplaints();

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/complaints",
      expect.objectContaining({ method: "GET" }),
    );
    expect(complaints[0]?.status).toBe("OPEN");
  });

  it("fetches complaint detail with evidence and messages", async () => {
    const fetchMock = vi.fn().mockResolvedValue(Response.json(detailPayload));
    vi.stubGlobal("fetch", fetchMock);

    const detail = await getComplaint(5);

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/complaints/5",
      expect.objectContaining({ method: "GET" }),
    );
    expect(detail.evidence[0]?.type).toBe("LINK");
    expect(detail.messages[0]?.kind).toBe("MESSAGE");
  });

  it("creates a complaint with CSRF header and relatedDate/content body", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json(complaintPayload, { status: 201 }));
    vi.stubGlobal("fetch", fetchMock);

    const created = await createComplaint(12, {
      relatedDate: "2026-12-01",
      content: "Dịch vụ không đúng hẹn",
    });

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/service-requests/12/complaints",
      expect.objectContaining({
        method: "POST",
        headers: expect.objectContaining({
          "X-XSRF-TOKEN": "csrf-token",
          "Content-Type": "application/json",
        }),
        body: JSON.stringify({
          relatedDate: "2026-12-01",
          content: "Dịch vụ không đúng hẹn",
        }),
      }),
    );
    expect(created.id).toBe(5);
  });

  it("adds LINK evidence as JSON with type LINK", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const evidencePayload = detailPayload.evidence[0];
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json(evidencePayload, { status: 201 }));
    vi.stubGlobal("fetch", fetchMock);

    const evidence = await addLinkEvidence(5, {
      type: "LINK",
      url: "https://example.com/proof",
      note: "Bằng chứng",
    });

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/complaints/5/evidence",
      expect.objectContaining({
        method: "POST",
        headers: expect.objectContaining({
          "X-XSRF-TOKEN": "csrf-token",
          "Content-Type": "application/json",
        }),
        body: JSON.stringify({
          type: "LINK",
          url: "https://example.com/proof",
          note: "Bằng chứng",
        }),
      }),
    );
    expect(evidence.type).toBe("LINK");
  });

  it("uploads IMAGE evidence as multipart without manual Content-Type", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const imagePayload = {
      ...detailPayload.evidence[0],
      id: 10,
      type: "IMAGE",
      url: null,
      mimeType: "image/png",
      sizeBytes: 2048,
    };
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(Response.json(imagePayload, { status: 201 }));
    vi.stubGlobal("fetch", fetchMock);

    const file = new File(["png-bytes"], "proof.png", {
      type: "image/png",
    });
    const evidence = await addImageEvidence(5, file, "Ảnh chụp màn hình");

    const [, init] = fetchMock.mock.calls[1] as [string, RequestInit];
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/complaints/5/evidence?note=%E1%BA%A2nh%20ch%E1%BB%A5p%20m%C3%A0n%20h%C3%ACnh",
      expect.objectContaining({ method: "POST" }),
    );
    expect(init.headers).toEqual({ "X-XSRF-TOKEN": "csrf-token" });
    expect(init.body).toBeInstanceOf(FormData);
    const formData = init.body as FormData;
    expect(formData.get("file")).toBe(file);
    expect(evidence.id).toBe(10);
  });

  it("deletes image evidence with CSRF and returns void on 204", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);

    await expect(deleteEvidence(5, 10)).resolves.toBeUndefined();

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/complaints/5/evidence/10",
      expect.objectContaining({
        method: "DELETE",
        headers: expect.objectContaining({
          "X-XSRF-TOKEN": "csrf-token",
        }),
      }),
    );
  });

  it("sends complaint messages with optional requestMoreInfo", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        Response.json(detailPayload.messages[0], { status: 201 }),
      );
    vi.stubGlobal("fetch", fetchMock);

    await addComplaintMessage(5, {
      content: "Cần thêm ảnh",
      requestMoreInfo: true,
    });

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/complaints/5/messages",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({
          content: "Cần thêm ảnh",
          requestMoreInfo: true,
        }),
      }),
    );
  });

  it("moves OPEN complaints to REVIEWING via the admin status endpoint", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        Response.json({ ...complaintPayload, status: "REVIEWING" }),
      );
    vi.stubGlobal("fetch", fetchMock);

    const updated = await updateComplaintStatus(5);

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/admin/complaints/5/status",
      expect.objectContaining({
        method: "PATCH",
        body: JSON.stringify({ status: "REVIEWING" }),
      }),
    );
    expect(updated.status).toBe("REVIEWING");
  });

  it("records append-only ACCEPT/REJECT decisions", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        Response.json({ ...complaintPayload, status: "REJECTED" }),
      );
    vi.stubGlobal("fetch", fetchMock);

    const updated = await createComplaintDecision(5, {
      decision: "REJECT",
      reason: "Không đủ bằng chứng",
    });

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/complaints/5/decisions",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({
          decision: "REJECT",
          reason: "Không đủ bằng chứng",
        }),
      }),
    );
    expect(updated.status).toBe("REJECTED");
  });

  it("surfaces COMPLAINT_NOT_ALLOWED conflicts with status and mapped message", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(
        Response.json(
          { detail: "COMPLAINT_NOT_ALLOWED", title: "COMPLAINT_NOT_ALLOWED" },
          { status: 409 },
        ),
      );
    vi.stubGlobal("fetch", fetchMock);

    const error = await createComplaint(12, {
      relatedDate: "2026-12-01",
      content: "Khiếu nại",
    }).catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(ComplaintApiError);
    expect((error as ComplaintApiError).status).toBe(409);
    expect(describeComplaintError(error)).toContain(
      "trạng thái hoặc yêu cầu hiện tại",
    );
  });

  it("maps STORAGE_FAILURE code and HTTP statuses to readable errors", () => {
    expect(
      describeComplaintError(new ComplaintApiError("STORAGE_FAILURE", 500)),
    ).toContain("thử lại");

    expect(
      describeComplaintError(new ComplaintApiError("HTTP", 401)),
    ).toContain("đăng nhập lại");

    expect(
      describeComplaintError(new ComplaintApiError("Forbidden", 403)),
    ).toContain("không có quyền");

    expect(describeComplaintError(new Error("Lỗi máy chủ"))).toBe(
      "Lỗi máy chủ",
    );
  });

  it("builds private content URLs instead of public storage paths", () => {
    expect(getEvidenceContentUrl(5, 10)).toBe(
      "/api/complaints/5/evidence/10/content",
    );
  });
});
