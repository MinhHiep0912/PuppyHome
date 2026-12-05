import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getFulfillments } from "../fulfillments/fulfillmentApi";
import { getServiceRequests } from "../service-requests/serviceRequestApi";
import type { ServiceRequest } from "../service-requests/serviceRequest";
import { createComplaint, getComplaints } from "./complaintApi";
import type { Complaint } from "./complaint";
import { ComplaintsPage } from "./ComplaintsPage";

vi.mock("../fulfillments/fulfillmentApi", () => ({
  getFulfillments: vi.fn(),
}));

vi.mock("../service-requests/serviceRequestApi", () => ({
  getServiceRequests: vi.fn(),
}));

vi.mock("./complaintApi", async (importOriginal) => {
  const actual = await importOriginal<typeof import("./complaintApi")>();
  return {
    ...actual,
    createComplaint: vi.fn(),
    getComplaints: vi.fn(),
  };
});

const complaint: Complaint = {
  id: 5,
  serviceRequestId: 12,
  customerId: 7,
  relatedDate: "2026-12-01",
  content: "Dịch vụ không đúng hẹn",
  status: "OPEN",
  createdAt: "2026-12-02T10:00:00",
  updatedAt: "2026-12-02T10:00:00",
};

const inProgressRequest: ServiceRequest = {
  id: 12,
  customerId: 7,
  customerDisplayName: "Khách A",
  gameAccountId: 3,
  gameAccountName: "Tài khoản A",
  serviceId: 4,
  snapshotServiceName: "Chăm sóc",
  snapshotPriceAmount: 125000,
  snapshotCurrency: "VND",
  snapshotPriceUnit: "ngày",
  status: "IN_PROGRESS",
  requestedStartAt: null,
  startAt: "2026-11-25T10:00:00",
  endAt: "2026-12-25T10:00:00",
  durationDays: 30,
  notes: null,
  createdAt: "2026-11-25T10:00:00",
  updatedAt: "2026-11-25T10:00:00",
};

describe("ComplaintsPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getComplaints).mockResolvedValue([complaint]);
    vi.mocked(getServiceRequests).mockResolvedValue([inProgressRequest]);
    vi.mocked(getFulfillments).mockResolvedValue([
      {
        id: null,
        serviceRequestId: 12,
        serviceDate: "2026-12-01",
        periodStartAt: "2026-12-01T10:00:00",
        periodEndAt: "2026-12-01T15:00:00",
        status: "PENDING",
        result: null,
        filledBy: null,
        filledByDisplayName: null,
        updatedBy: null,
        updatedByDisplayName: null,
        createdAt: null,
        updatedAt: null,
        requiresReview: false,
      },
      {
        id: 2,
        serviceRequestId: 12,
        serviceDate: "2026-12-02",
        periodStartAt: "2026-12-02T10:00:00",
        periodEndAt: "2026-12-02T15:00:00",
        status: "DONE",
        result: "Xong",
        filledBy: 3,
        filledByDisplayName: "Nhân viên A",
        updatedBy: 3,
        updatedByDisplayName: "Nhân viên A",
        createdAt: "2026-12-02T11:00:00",
        updatedAt: "2026-12-02T11:00:00",
        requiresReview: false,
      },
    ]);
    vi.mocked(createComplaint).mockResolvedValue({
      ...complaint,
      id: 6,
      relatedDate: "2026-12-02",
    });
  });

  it("lets a customer create a complaint bound to an F09 service date", async () => {
    render(<ComplaintsPage variant="customer" />);

    expect(await screen.findByText("#5")).toBeInTheDocument();
    expect(
      screen.getByText(/đính kèm ảnh bằng chứng \(JPEG\/PNG\/WebP\)/),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Chi tiết" })).toHaveAttribute(
      "href",
      "/customer/complaints/5",
    );

    fireEvent.change(screen.getByLabelText(/Yêu cầu dịch vụ đang thực hiện/), {
      target: { value: "12" },
    });
    expect(screen.getByLabelText(/Yêu cầu dịch vụ đang thực hiện/)).toHaveClass(
      "field-select",
    );

    await waitFor(() => expect(getFulfillments).toHaveBeenCalledWith(12));
    const dateSelect = screen.getByLabelText(
      /Ngày dịch vụ liên quan/,
    ) as HTMLSelectElement;
    await waitFor(() => {
      expect(
        dateSelect.querySelector('option[value="2026-12-02"]'),
      ).not.toBeNull();
    });
    fireEvent.change(dateSelect, { target: { value: "2026-12-02" } });
    fireEvent.change(screen.getByLabelText(/Nội dung khiếu nại/), {
      target: { value: "Ngày 2 không được phục vụ" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gửi khiếu nại" }));

    expect(await screen.findByRole("status")).toHaveTextContent(
      "Đã tạo khiếu nại #6.",
    );
    expect(createComplaint).toHaveBeenCalledWith(12, {
      relatedDate: "2026-12-02",
      content: "Ngày 2 không được phục vụ",
    });
  });

  it("places the submit button on its own form row", async () => {
    render(<ComplaintsPage variant="customer" />);

    const submit = await screen.findByRole("button", {
      name: "Gửi khiếu nại",
    });
    expect(submit).toHaveClass("complaint-form__submit");
    expect(submit.closest("form")).toHaveClass("complaint-form");
  });

  it("collapses long complaint content and expands it per row", async () => {
    vi.mocked(getComplaints).mockResolvedValue([
      { ...complaint, id: 5, content: "a".repeat(200) },
      { ...complaint, id: 6, content: "Nội dung ngắn" },
    ]);

    render(<ComplaintsPage variant="admin" />);

    const toggles = await screen.findAllByRole("button", {
      name: "Xem thêm",
    });
    expect(toggles).toHaveLength(1);
    expect(screen.getByText(`${"a".repeat(140)}…`)).toBeInTheDocument();

    fireEvent.click(toggles[0]);

    expect(screen.getByRole("button", { name: "Thu gọn" })).toBeInTheDocument();
    expect(screen.getByText("a".repeat(200))).toBeInTheDocument();
  });

  it("shows the admin queue without the customer create form", async () => {
    render(<ComplaintsPage variant="admin" />);

    expect(
      await screen.findByRole("heading", { name: "Hàng chờ khiếu nại" }),
    ).toBeInTheDocument();
    expect(screen.getByText("Khách hàng #7")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Chi tiết" })).toHaveAttribute(
      "href",
      "/admin/complaints/5",
    );
    expect(
      screen.queryByRole("button", { name: "Gửi khiếu nại" }),
    ).not.toBeInTheDocument();
    expect(getServiceRequests).not.toHaveBeenCalled();
  });

  it("shows the employee view without create or decision controls", async () => {
    render(<ComplaintsPage variant="employee" />);

    expect(
      await screen.findByRole("heading", { name: "Khiếu nại liên quan" }),
    ).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Chi tiết" })).toHaveAttribute(
      "href",
      "/employee/complaints/5",
    );
    expect(
      screen.queryByRole("button", { name: "Gửi khiếu nại" }),
    ).not.toBeInTheDocument();
    expect(getServiceRequests).not.toHaveBeenCalled();
  });

  it("shows API failures with retry and then the empty state", async () => {
    vi.mocked(getComplaints)
      .mockRejectedValueOnce(new Error("Không kết nối được"))
      .mockResolvedValueOnce([]);

    render(<ComplaintsPage variant="admin" />);

    expect(await screen.findByText("Không kết nối được")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Thử tải lại" }));
    expect(
      await screen.findByText("Chưa có khiếu nại nào."),
    ).toBeInTheDocument();
  });

  it("shows the empty state when there are no complaints", async () => {
    vi.mocked(getComplaints).mockResolvedValue([]);
    vi.mocked(getServiceRequests).mockResolvedValue([]);
    render(<ComplaintsPage variant="customer" />);

    expect(
      await screen.findByText("Chưa có khiếu nại nào."),
    ).toBeInTheDocument();
    expect(
      screen.getByText("Không có yêu cầu nào đang thực hiện để khiếu nại."),
    ).toBeInTheDocument();
  });
});
