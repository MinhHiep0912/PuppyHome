import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { CustomerReviewForm, PublicReviewList } from "./ReviewComponents";
import { createReview, getPublicReviews } from "./reviewApi";
import type { Review } from "./review";

vi.mock("./reviewApi", () => ({
  createReview: vi.fn(),
  getPublicReviews: vi.fn(),
}));

describe("ReviewComponents", () => {
  it("opens a dialog, makes rating selection clear and submits plain-text review", async () => {
    const onCreated = vi.fn();
    vi.mocked(createReview).mockResolvedValue({
      id: 1,
      userId: 7,
      customerDisplayName: "Khách",
      serviceRequestId: 11,
      serviceId: 4,
      rating: 5,
      content: "Dịch vụ tốt",
      moderationStatus: "PENDING",
      createdAt: "2026-12-19T09:00:00",
      updatedAt: "2026-12-19T09:00:00",
    });

    render(
      <CustomerReviewForm
        serviceRequestId={11}
        existing={null}
        onCreated={onCreated}
      />,
    );

    fireEvent.click(screen.getByRole("button", { name: "Đánh giá" }));
    expect(screen.getByRole("dialog")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Gửi đánh giá" }));
    expect(
      screen.getByText("Vui lòng chọn rating từ 1 đến 5."),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("radio", { name: "5 sao" }));
    expect(screen.getByText("Bạn chọn 5/5 sao")).toBeInTheDocument();
    expect(
      screen.getByRole("radio", { name: "5 sao" }).parentElement,
    ).toHaveClass("review-rating__option--selected");
    fireEvent.change(
      screen.getByPlaceholderText("Chia sẻ trải nghiệm của bạn"),
      { target: { value: "Dịch vụ tốt" } },
    );
    fireEvent.click(screen.getByRole("button", { name: "Gửi đánh giá" }));

    await waitFor(() =>
      expect(createReview).toHaveBeenCalledWith(11, {
        rating: 5,
        content: "Dịch vụ tốt",
      }),
    );
    expect(screen.getByRole("dialog")).toBeInTheDocument();
  });

  it("keeps the form portal outside its table cell and bounds long content input", () => {
    render(
      <table>
        <tbody>
          <tr>
            <td>
              <CustomerReviewForm
                serviceRequestId={13}
                existing={null}
                onCreated={vi.fn()}
              />
            </td>
          </tr>
        </tbody>
      </table>,
    );

    fireEvent.click(screen.getByRole("button", { name: "Đánh giá" }));
    const dialog = screen.getByRole("dialog");
    const textarea = screen.getByPlaceholderText("Chia sẻ trải nghiệm của bạn");

    expect(dialog.closest("td")).toBeNull();
    expect(textarea).toHaveAttribute("rows", "3");
    expect(textarea).toHaveAttribute("maxLength", "1000");
  });

  it("shows submitted review read-only and closes on Escape restoring focus", () => {
    const existing: Review = {
      id: 3,
      userId: 7,
      customerDisplayName: "Khách",
      serviceRequestId: 14,
      serviceId: 4,
      rating: 4,
      content: "Đánh giá đã gửi",
      moderationStatus: "PENDING",
      createdAt: "2026-12-19T09:00:00",
      updatedAt: "2026-12-19T09:00:00",
    };

    render(
      <CustomerReviewForm
        serviceRequestId={14}
        existing={existing}
        onCreated={vi.fn()}
      />,
    );

    const trigger = screen.getByRole("button", { name: "Xem đánh giá" });
    fireEvent.click(trigger);
    expect(screen.getByText("Đánh giá đã gửi")).toBeInTheDocument();
    expect(screen.queryByRole("textbox")).not.toBeInTheDocument();
    expect(
      screen.queryByRole("button", { name: "Gửi đánh giá" }),
    ).not.toBeInTheDocument();

    fireEvent.keyDown(document, { key: "Escape" });

    expect(screen.queryByRole("dialog")).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
  });

  it("renders only approved public reviews returned by API", async () => {
    const approved: Review = {
      id: 2,
      userId: 8,
      customerDisplayName: "Khách A",
      serviceRequestId: 12,
      serviceId: 4,
      rating: 4,
      content: "<b>plain text</b>",
      moderationStatus: "APPROVED",
      createdAt: "2026-12-19T09:00:00",
      updatedAt: "2026-12-19T09:00:00",
    };
    vi.mocked(getPublicReviews).mockResolvedValue([approved]);

    render(<PublicReviewList serviceId={4} />);

    expect(await screen.findByText("4/5 sao")).toBeInTheDocument();
    expect(screen.getByText("<b>plain text</b>").tagName).not.toBe("B");
  });
});
