import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import {
  addComplaintMessage,
  addLinkEvidence,
  createComplaintDecision,
  deleteEvidence,
  getComplaint,
  updateComplaintStatus,
} from "./complaintApi";
import type {
  ComplaintDetail,
  ComplaintEvidence,
  ComplaintStatus,
} from "./complaint";
import { ComplaintDetailPage } from "./ComplaintDetailPage";

vi.mock("./complaintApi", async (importOriginal) => {
  const actual = await importOriginal<typeof import("./complaintApi")>();
  return {
    ...actual,
    addComplaintMessage: vi.fn(),
    addImageEvidence: vi.fn(),
    addLinkEvidence: vi.fn(),
    createComplaintDecision: vi.fn(),
    deleteEvidence: vi.fn(),
    getComplaint: vi.fn(),
    updateComplaintStatus: vi.fn(),
  };
});

function buildDetail(
  status: ComplaintStatus,
  evidence: ComplaintEvidence[] = [],
): ComplaintDetail {
  return {
    complaint: {
      id: 5,
      serviceRequestId: 12,
      customerId: 7,
      relatedDate: "2026-12-01",
      content: "Dịch vụ không đúng hẹn",
      status,
      createdAt: "2026-12-02T10:00:00",
      updatedAt: "2026-12-02T10:00:00",
    },
    evidence,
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
}

const imageEvidence: ComplaintEvidence = {
  id: 10,
  complaintId: 5,
  type: "IMAGE",
  url: null,
  mimeType: "image/png",
  sizeBytes: 2048,
  note: "Ảnh chụp màn hình",
  uploadedBy: 7,
  createdAt: "2026-12-02T11:00:00",
  deletedAt: null,
  deletedBy: null,
};

const linkEvidence: ComplaintEvidence = {
  id: 11,
  complaintId: 5,
  type: "LINK",
  url: "https://example.com/proof",
  mimeType: null,
  sizeBytes: null,
  note: null,
  uploadedBy: 1,
  createdAt: "2026-12-02T11:30:00",
  deletedAt: null,
  deletedBy: null,
};

const deletedEvidence: ComplaintEvidence = {
  ...imageEvidence,
  id: 12,
  deletedAt: "2026-12-03T09:00:00",
  deletedBy: 1,
};

describe("ComplaintDetailPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getComplaint).mockResolvedValue(buildDetail("REVIEWING"));
    vi.mocked(updateComplaintStatus).mockResolvedValue(
      buildDetail("REVIEWING").complaint,
    );
    vi.mocked(createComplaintDecision).mockResolvedValue(
      buildDetail("RESOLVED").complaint,
    );
    vi.mocked(addComplaintMessage).mockResolvedValue({
      id: 4,
      complaintId: 5,
      senderId: 1,
      senderDisplayName: "Admin",
      kind: "MESSAGE",
      content: "Tin nhắn",
      createdAt: "2026-12-02T12:00:00",
    });
    vi.mocked(addLinkEvidence).mockResolvedValue(linkEvidence);
    vi.mocked(deleteEvidence).mockResolvedValue(undefined);
  });

  it("lets an admin move an OPEN complaint to REVIEWING", async () => {
    vi.mocked(getComplaint).mockResolvedValue(buildDetail("OPEN"));

    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    const button = await screen.findByRole("button", {
      name: "Bắt đầu xem xét",
    });
    fireEvent.click(button);

    await waitFor(() => expect(updateComplaintStatus).toHaveBeenCalledWith(5));
    expect(
      await screen.findByText(/chuyển khiếu nại sang trạng thái/),
    ).toBeInTheDocument();
  });

  it("requires a reason before recording a REJECT decision", async () => {
    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    await screen.findByRole("heading", { name: "Quyết định khiếu nại" });
    fireEvent.change(screen.getByLabelText(/Quyết định/), {
      target: { value: "REJECT" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Ghi quyết định" }));

    expect(
      await screen.findByText("Quyết định Từ chối bắt buộc có lý do."),
    ).toBeInTheDocument();
    expect(createComplaintDecision).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText(/Lý do/), {
      target: { value: "Không đủ bằng chứng" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Ghi quyết định" }));

    await waitFor(() =>
      expect(createComplaintDecision).toHaveBeenCalledWith(5, {
        decision: "REJECT",
        reason: "Không đủ bằng chứng",
      }),
    );
  });

  it("lets an admin request more info from REVIEWING via message flag", async () => {
    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    await screen.findByRole("heading", { name: "Trao đổi" });
    fireEvent.click(
      screen.getByRole("checkbox", {
        name: /Yêu cầu khách hàng bổ sung thông tin/,
      }),
    );
    fireEvent.change(screen.getByLabelText(/Tin nhắn mới/), {
      target: { value: "Vui lòng gửi thêm ảnh" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gửi tin nhắn" }));

    await waitFor(() =>
      expect(addComplaintMessage).toHaveBeenCalledWith(5, {
        content: "Vui lòng gửi thêm ảnh",
        requestMoreInfo: true,
      }),
    );
  });

  it("shows evidence with private content URLs and lets admin delete images", async () => {
    vi.mocked(getComplaint).mockResolvedValue(
      buildDetail("REVIEWING", [imageEvidence, linkEvidence, deletedEvidence]),
    );

    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    const image = await screen.findByRole("img", {
      name: "Bằng chứng ảnh #10",
    });
    expect(image).toHaveAttribute(
      "src",
      "/api/complaints/5/evidence/10/content",
    );
    expect(
      screen.getByRole("link", { name: "https://example.com/proof" }),
    ).toHaveAttribute("href", "https://example.com/proof");

    expect(screen.getByText(/Đã xóa/)).toBeInTheDocument();
    const deleteButtons = screen.getAllByRole("button", { name: "Xóa ảnh" });
    expect(deleteButtons).toHaveLength(1);
    fireEvent.click(deleteButtons[0]);

    await waitFor(() => expect(deleteEvidence).toHaveBeenCalledWith(5, 10));
  });

  it("hides all decision controls from employees but keeps message/evidence", async () => {
    render(<ComplaintDetailPage variant="employee" complaintId={5} />);

    await screen.findByRole("heading", { name: "Trao đổi" });
    expect(
      screen.queryByRole("heading", { name: "Quyết định khiếu nại" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Bắt đầu xem xét" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Xóa ảnh" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("checkbox", {
        name: /Yêu cầu khách hàng bổ sung thông tin/,
      }),
    ).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Tin nhắn mới/), {
      target: { value: "Đã kiểm tra và xác nhận" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gửi tin nhắn" }));

    await waitFor(() =>
      expect(addComplaintMessage).toHaveBeenCalledWith(5, {
        content: "Đã kiểm tra và xác nhận",
        requestMoreInfo: undefined,
      }),
    );
  });

  it("lets a customer reply while WAITING_CUSTOMER without admin options", async () => {
    vi.mocked(getComplaint).mockResolvedValue(buildDetail("WAITING_CUSTOMER"));

    render(<ComplaintDetailPage variant="customer" complaintId={5} />);

    await screen.findByRole("heading", { name: "Trao đổi" });
    expect(
      screen.queryByRole("heading", { name: "Quyết định khiếu nại" }),
    ).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Tin nhắn mới/), {
      target: { value: "Đây là ảnh bổ sung" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gửi tin nhắn" }));

    await waitFor(() =>
      expect(addComplaintMessage).toHaveBeenCalledWith(5, {
        content: "Đây là ảnh bổ sung",
        requestMoreInfo: undefined,
      }),
    );
  });

  it("hides the evidence form behind a toggle until requested", async () => {
    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    await screen.findByRole("heading", { name: "Bằng chứng" });
    expect(screen.queryByLabelText(/Loại bằng chứng/)).not.toBeInTheDocument();

    const toggle = screen.getByRole("button", { name: "Thêm bằng chứng" });
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    fireEvent.click(toggle);

    const typeSelect = screen.getByLabelText(
      /Loại bằng chứng/,
    ) as HTMLSelectElement;
    expect(typeSelect).toHaveClass("field-select");
    expect(screen.getByLabelText(/File ảnh/)).toBeInTheDocument();
    expect(toggle).toHaveAttribute("aria-expanded", "true");

    fireEvent.click(screen.getByRole("button", { name: "Ẩn biểu mẫu" }));
    expect(screen.queryByLabelText(/Loại bằng chứng/)).not.toBeInTheDocument();
  });

  it("locks evidence and messages on terminal complaints", async () => {
    vi.mocked(getComplaint).mockResolvedValue(buildDetail("RESOLVED"));

    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    expect(await screen.findByText(/đã ở trạng thái cuối/)).toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Thêm bằng chứng" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Gửi tin nhắn" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("heading", { name: "Quyết định khiếu nại" }),
    ).not.toBeInTheDocument();
  });

  it("shows load errors with retry", async () => {
    vi.mocked(getComplaint)
      .mockRejectedValueOnce(new Error("Không tìm thấy complaint."))
      .mockResolvedValueOnce(buildDetail("OPEN"));

    render(<ComplaintDetailPage variant="admin" complaintId={5} />);

    expect(
      await screen.findByText("Không tìm thấy complaint."),
    ).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Thử tải lại" }));
    expect(
      await screen.findByRole("button", { name: "Bắt đầu xem xét" }),
    ).toBeInTheDocument();
  });
});
