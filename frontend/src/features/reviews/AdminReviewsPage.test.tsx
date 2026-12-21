import { fireEvent, render, screen, within } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { getAdminReviews, moderateReview } from "./reviewApi";
import type { Review } from "./review";
import { AdminReviewsPage } from "./AdminReviewsPage";

vi.mock("./reviewApi", () => ({
  getAdminReviews: vi.fn(),
  moderateReview: vi.fn(),
}));

const reviews: Review[] = [
  {
    id: 1,
    userId: 7,
    customerDisplayName: "Khách đang chờ",
    serviceRequestId: 11,
    serviceId: 4,
    rating: 5,
    content: `Nội dung dài ${"đánh giá trải nghiệm ".repeat(20)}<script>unsafe()</script>`,
    moderationStatus: "PENDING",
    createdAt: "2026-12-21T09:00:00",
    updatedAt: "2026-12-21T09:00:00",
  },
  {
    id: 2,
    userId: 8,
    customerDisplayName: "Khách đã duyệt",
    serviceRequestId: 12,
    serviceId: 4,
    rating: 4,
    content: "Nội dung đã duyệt",
    moderationStatus: "APPROVED",
    createdAt: "2026-12-21T09:01:00",
    updatedAt: "2026-12-21T09:01:00",
  },
  {
    id: 3,
    userId: 9,
    customerDisplayName: "Khách bị từ chối",
    serviceRequestId: 13,
    serviceId: 4,
    rating: 2,
    content: "Nội dung bị từ chối",
    moderationStatus: "REJECTED",
    createdAt: "2026-12-21T09:02:00",
    updatedAt: "2026-12-21T09:02:00",
  },
];

describe("AdminReviewsPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getAdminReviews).mockResolvedValue(reviews);
  });

  it("shows only status-appropriate moderation actions", async () => {
    render(<AdminReviewsPage />);

    const pending = (await screen.findByText("Khách đang chờ")).closest("li")!;
    const approved = screen.getByText("Khách đã duyệt").closest("li")!;
    const rejected = screen.getByText("Khách bị từ chối").closest("li")!;

    expect(
      within(pending).getByRole("button", { name: "Duyệt" }),
    ).toBeInTheDocument();
    expect(
      within(pending).getByRole("button", { name: "Từ chối" }),
    ).toBeInTheDocument();
    expect(
      within(approved).queryByRole("button", { name: "Duyệt" }),
    ).not.toBeInTheDocument();
    expect(
      within(approved).getByRole("button", { name: "Từ chối" }),
    ).toBeInTheDocument();
    expect(
      within(rejected).getByRole("button", { name: "Duyệt" }),
    ).toBeInTheDocument();
    expect(
      within(rejected).queryByRole("button", { name: "Từ chối" }),
    ).not.toBeInTheDocument();
  });

  it("expands and collapses long review text independently as plain text", async () => {
    render(<AdminReviewsPage />);

    const card = (await screen.findByText("Khách đang chờ")).closest("li")!;
    expect(
      within(card).getByText(/<script>unsafe\(\)<\/script>/),
    ).toBeInTheDocument();
    expect(card.querySelector("script")).toBeNull();

    const expand = within(card).getByRole("button", { name: "Xem thêm" });
    fireEvent.click(expand);
    expect(
      within(card).getByRole("button", { name: "Ẩn bớt" }),
    ).toHaveAttribute("aria-expanded", "true");
    fireEvent.click(within(card).getByRole("button", { name: "Ẩn bớt" }));
    expect(
      within(card).getByRole("button", { name: "Xem thêm" }),
    ).toHaveAttribute("aria-expanded", "false");
  });

  it("keeps card sections ordered with actions after review content", async () => {
    render(<AdminReviewsPage />);

    const card = (await screen.findByText("Khách đã duyệt")).closest("li")!;
    const content = card.querySelector(".admin-review-card__content");
    const moderation = card.querySelector(".admin-review-card__moderation");
    const actions = card.querySelector(".admin-review-card__actions");

    expect(content).not.toBeNull();
    expect(moderation).not.toBeNull();
    expect(actions).not.toBeNull();
    expect(content!.compareDocumentPosition(moderation!)).toBe(
      Node.DOCUMENT_POSITION_FOLLOWING,
    );
    expect(
      moderation!.compareDocumentPosition(actions!) &
        Node.DOCUMENT_POSITION_CONTAINED_BY,
    ).toBe(Node.DOCUMENT_POSITION_CONTAINED_BY);
    expect(moderateReview).not.toHaveBeenCalled();
  });
});
