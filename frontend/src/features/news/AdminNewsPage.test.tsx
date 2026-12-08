import { fireEvent, render, screen, within } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { AdminNewsPage } from "./AdminNewsPage";
import {
  createAdminNews,
  deleteAdminNews,
  getAdminNews,
  getAdminNewsCounts,
  getNewsDetail,
  updateAdminNews,
} from "./newsApi";
import type { AdminNews, AdminNewsListItem, NewsPage } from "./news";

vi.mock("./newsApi", () => ({
  createAdminNews: vi.fn(),
  deleteAdminNews: vi.fn(),
  getAdminNews: vi.fn(),
  getAdminNewsCounts: vi.fn(),
  getNewsDetail: vi.fn(),
  updateAdminNews: vi.fn(),
  NewsApiError: class NewsApiError extends Error {
    status: number;
    constructor(message: string, status: number) {
      super(message);
      this.status = status;
    }
  },
}));

const item: AdminNewsListItem = {
  id: 3,
  title: "Tin đã đăng",
  slug: "tin-da-dang",
  category: "QUEST",
  summary: null,
  coverImageUrl: null,
  externalLink: null,
  status: "PUBLISHED",
  authorId: 2,
  updatedBy: 2,
  publishedAt: "2026-12-08T10:00:00",
  createdAt: "2026-12-08T10:00:00",
  updatedAt: "2026-12-08T10:00:00",
};

const saved: AdminNews = {
  ...item,
  content: "Nội dung tin",
};

function page(content: AdminNewsListItem[] = []): NewsPage<AdminNewsListItem> {
  return {
    content,
    page: 0,
    size: 10,
    totalElements: content.length,
    totalPages: 1,
  };
}

describe("AdminNewsPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getAdminNews).mockResolvedValue(page());
    vi.mocked(getAdminNewsCounts).mockResolvedValue({
      published: 0,
      unpublished: 0,
    });
    vi.mocked(createAdminNews).mockResolvedValue(saved);
    vi.mocked(updateAdminNews).mockResolvedValue(saved);
    vi.mocked(deleteAdminNews).mockResolvedValue();
    vi.mocked(getNewsDetail).mockResolvedValue({
      ...saved,
      createdAt: saved.createdAt,
      updatedAt: saved.updatedAt,
    });
  });

  it("creates a published news item with the API contract", async () => {
    render(<AdminNewsPage />);
    await screen.findByText("Chưa có tin");

    fireEvent.change(screen.getByLabelText("Tiêu đề"), {
      target: { value: "Tin mới" },
    });
    fireEvent.change(screen.getByLabelText("Nội dung (văn bản thuần)"), {
      target: { value: "Nội dung mới" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Tạo tin" }));

    expect(await screen.findByRole("status")).toHaveTextContent(
      "Đã tạo tin “Tin đã đăng”.",
    );
    expect(createAdminNews).toHaveBeenCalledWith(
      expect.objectContaining({
        title: "Tin mới",
        category: "EVENT",
        content: "Nội dung mới",
        status: "PUBLISHED",
      }),
    );
  });

  it("loads published content for edits and confirms hard deletion", async () => {
    vi.mocked(getAdminNews).mockResolvedValue(page([item]));
    vi.spyOn(window, "confirm").mockReturnValue(true);
    render(<AdminNewsPage />);

    const row = await screen.findByRole("row", { name: /Tin đã đăng/ });
    fireEvent.click(within(row).getByRole("button", { name: "Sửa" }));
    expect(
      await screen.findByLabelText("Nội dung (văn bản thuần)"),
    ).toHaveValue("Nội dung tin");

    fireEvent.click(within(row).getByRole("button", { name: "Xóa" }));
    expect(deleteAdminNews).toHaveBeenCalledWith(3);
    expect(window.confirm).toHaveBeenCalledWith(
      expect.stringContaining("Xóa vĩnh viễn"),
    );
  });

  it("preserves unpublished content when the partial update omits content", async () => {
    vi.mocked(getAdminNews).mockResolvedValue(
      page([{ ...item, status: "UNPUBLISHED", publishedAt: null }]),
    );
    render(<AdminNewsPage />);

    const row = await screen.findByRole("row", { name: /Tin đã đăng/ });
    fireEvent.click(within(row).getByRole("button", { name: "Sửa" }));
    expect(
      await screen.findByText(/Backend chưa cung cấp endpoint Admin/),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Lưu thay đổi" }));
    expect(await screen.findByRole("status")).toHaveTextContent(
      "Đã cập nhật tin",
    );
    expect(updateAdminNews).toHaveBeenCalledWith(
      3,
      expect.not.objectContaining({ content: expect.anything() }),
    );
  });

  it("rejects unsupported image and link schemes before creating", async () => {
    render(<AdminNewsPage />);
    await screen.findByText("Chưa có tin");

    fireEvent.change(screen.getByLabelText("Tiêu đề"), {
      target: { value: "Tin mới" },
    });
    fireEvent.change(screen.getByLabelText("Nội dung (văn bản thuần)"), {
      target: { value: "Nội dung mới" },
    });
    fireEvent.change(screen.getByLabelText("URL ảnh bìa (HTTP/HTTPS)"), {
      target: { value: "ftp://example.com/image.jpg" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Tạo tin" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "URL ảnh bìa phải bắt đầu bằng http:// hoặc https://.",
    );
    expect(createAdminNews).not.toHaveBeenCalled();
  });

  it("shows load errors and supports retry", async () => {
    vi.mocked(getAdminNews)
      .mockRejectedValueOnce(new Error("Không thể kết nối"))
      .mockResolvedValueOnce(page());
    render(<AdminNewsPage />);

    expect(await screen.findByText("Không thể kết nối")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Thử tải lại" }));
    expect(await screen.findByText("Chưa có tin")).toBeInTheDocument();
    expect(getAdminNews).toHaveBeenCalledTimes(2);
  });

  it("shows published and unpublished totals across all pages", async () => {
    vi.mocked(getAdminNewsCounts).mockResolvedValue({
      published: 17,
      unpublished: 4,
    });

    render(<AdminNewsPage />);
    expect(
      await screen.findByLabelText("Tổng số tin theo trạng thái"),
    ).toHaveTextContent("17 đã xuất bản");
    expect(
      screen.getByLabelText("Tổng số tin theo trạng thái"),
    ).toHaveTextContent("4 chưa xuất bản");
    expect(
      screen.getByLabelText("Tổng số tin theo trạng thái"),
    ).toHaveTextContent("21 tổng cộng");
  });
});
