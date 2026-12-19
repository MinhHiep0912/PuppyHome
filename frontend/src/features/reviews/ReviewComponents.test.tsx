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
  it("validates rating and submits plain-text review", async () => {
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

    fireEvent.click(screen.getByRole("button", { name: "Gửi đánh giá" }));
    expect(
      screen.getByText("Vui lòng chọn rating từ 1 đến 5."),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("radio", { name: "5 sao" }));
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
