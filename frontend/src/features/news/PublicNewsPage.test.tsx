import { act, fireEvent, render, screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { PublicNewsPage } from "./PublicNewsPage";
import { getNews, getNewsDetail } from "./newsApi";
import type { NewsDetail, NewsListItem, NewsPage } from "./news";

vi.mock("./newsApi", () => ({
  getNews: vi.fn(),
  getNewsDetail: vi.fn(),
  NewsApiError: class NewsApiError extends Error {
    status = 500;
  },
}));

const item: NewsListItem = {
  id: 4,
  title: "Sự kiện tuần này",
  slug: "su-kien-tuan-nay",
  category: "EVENT",
  summary: "Lịch sự kiện",
  coverImageUrl: null,
  externalLink: "https://example.com/event",
  publishedAt: "2026-12-08T10:00:00",
};

const detail: NewsDetail = {
  ...item,
  content: "<script>alert('x')</script>\nNội dung sự kiện.",
  createdAt: "2026-12-08T10:00:00",
  updatedAt: "2026-12-08T10:00:00",
};

function page(
  content: NewsListItem[] = [item],
  currentPage = 0,
): NewsPage<NewsListItem> {
  return {
    content,
    page: currentPage,
    size: 10,
    totalElements: 11,
    totalPages: 2,
  };
}

describe("PublicNewsPage", () => {
  beforeEach(() => {
    vi.resetAllMocks();
    vi.mocked(getNews).mockResolvedValue(page());
    vi.mocked(getNewsDetail).mockResolvedValue(detail);
  });

  it("shows filtered published news and renders content as escaped text", async () => {
    render(<PublicNewsPage basePath="/news" />);

    expect(
      await screen.findByRole("heading", { name: "Sự kiện tuần này" }),
    ).toBeInTheDocument();
    expect(screen.getByText(/alert\('x'\)/)).toHaveTextContent(
      "Nội dung sự kiện.",
    );
    expect(document.querySelector("script")).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Sự kiện" }));
    expect(getNews).toHaveBeenLastCalledWith(0, 10, "EVENT");
  });

  it("supports detail routes and list pagination", async () => {
    render(<PublicNewsPage basePath="/customer/news" slug={item.slug} />);

    expect(
      await screen.findAllByRole("heading", { name: item.title }),
    ).toHaveLength(2);
    expect(getNewsDetail).toHaveBeenCalledWith(item.slug);
    expect(
      screen.getByRole("link", { name: /Sự kiện tuần này/ }),
    ).toHaveAttribute("href", `/customer/news/${item.slug}`);

    fireEvent.click(screen.getByRole("button", { name: "Trang sau" }));
    expect(getNews).toHaveBeenLastCalledWith(1, 10, undefined);
  });

  it("expands a compact mobile news row and loads its detail on demand", async () => {
    const secondItem: NewsListItem = {
      ...item,
      id: 5,
      title: "Thông tin nhiệm vụ",
      slug: "thong-tin-nhiem-vu",
      category: "QUEST",
    };
    vi.mocked(getNews).mockResolvedValue(page([item, secondItem]));
    vi.mocked(getNewsDetail).mockImplementation(async (slug) => ({
      ...detail,
      id: slug === secondItem.slug ? secondItem.id : item.id,
      slug,
      title: slug === secondItem.slug ? secondItem.title : item.title,
      content: `Chi tiết ${slug}`,
    }));

    render(<PublicNewsPage basePath="/news" />);
    const toggle = await screen.findByRole("button", {
      name: /Thông tin nhiệm vụ/,
    });
    expect(toggle).toHaveAttribute("aria-expanded", "false");

    fireEvent.click(toggle);

    expect(
      await screen.findByText("Chi tiết thong-tin-nhiem-vu"),
    ).toBeInTheDocument();
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(getNewsDetail).toHaveBeenCalledWith(secondItem.slug);
  });

  it("shows a clear empty state", async () => {
    vi.mocked(getNews).mockResolvedValue(page([], 0));
    render(<PublicNewsPage basePath="/news" />);

    expect(
      await screen.findByRole("heading", {
        name: "Chưa có tin trong danh mục này",
      }),
    ).toBeInTheDocument();
  });

  it("shows loading and retries after a list failure", async () => {
    let resolveList!: (value: NewsPage<NewsListItem>) => void;
    vi.mocked(getNews).mockReturnValueOnce(
      new Promise((resolve) => {
        resolveList = resolve;
      }),
    );
    vi.mocked(getNews).mockRejectedValueOnce(
      new Error("Máy chủ chưa sẵn sàng"),
    );
    vi.mocked(getNews).mockResolvedValue(page());

    render(<PublicNewsPage basePath="/news" />);
    expect(screen.getByText("Đang tải tin tức...")).toBeInTheDocument();

    await act(async () => resolveList(page()));
    expect(
      await screen.findByRole("heading", { name: item.title }),
    ).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "Sự kiện" }));
    expect(
      await screen.findByText("Máy chủ chưa sẵn sàng"),
    ).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Thử tải lại" }));
    expect(
      await screen.findByRole("heading", { name: item.title }),
    ).toBeInTheDocument();
  });
});
