import { afterEach, describe, expect, it, vi } from "vitest";
import {
  createAdminNews,
  deleteAdminNews,
  getAdminNews,
  getAdminNewsCounts,
  getNews,
} from "./newsApi";

describe("newsApi", () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    document.cookie = "XSRF-TOKEN=; Max-Age=0";
  });

  it("requests public pages with category and pagination query parameters", async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      Response.json({
        content: [],
        page: 2,
        size: 10,
        totalElements: 0,
        totalPages: 0,
      }),
    );
    vi.stubGlobal("fetch", fetchMock);

    await getNews(2, 10, "EVENT");

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/news?page=2&size=10&category=EVENT",
      expect.objectContaining({ method: "GET" }),
    );
  });

  it("loads admin news with status filtering", async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      Response.json({
        content: [],
        page: 0,
        size: 10,
        totalElements: 0,
        totalPages: 0,
      }),
    );
    vi.stubGlobal("fetch", fetchMock);

    await getAdminNews(0, 10, "UNPUBLISHED");

    expect(fetchMock).toHaveBeenCalledWith(
      "/api/admin/news?page=0&size=10&status=UNPUBLISHED",
      expect.objectContaining({ credentials: "same-origin" }),
    );
  });

  it("derives all-record status counts from each filtered page envelope", async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(
        Response.json({
          content: [],
          page: 0,
          size: 1,
          totalElements: 17,
          totalPages: 17,
        }),
      )
      .mockResolvedValueOnce(
        Response.json({
          content: [],
          page: 0,
          size: 1,
          totalElements: 4,
          totalPages: 4,
        }),
      );
    vi.stubGlobal("fetch", fetchMock);

    await expect(getAdminNewsCounts()).resolves.toEqual({
      published: 17,
      unpublished: 4,
    });
    expect(fetchMock).toHaveBeenNthCalledWith(
      1,
      "/api/admin/news?page=0&size=1&status=PUBLISHED",
      expect.any(Object),
    );
    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/admin/news?page=0&size=1&status=UNPUBLISHED",
      expect.any(Object),
    );
  });

  it("sends CSRF on create and accepts 204 hard-delete responses", async () => {
    document.cookie = "XSRF-TOKEN=csrf-token";
    const fetchMock = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 200 }))
      .mockResolvedValueOnce(
        Response.json({
          id: 8,
          title: "Thông báo",
          slug: "thong-bao",
          category: "EVENT",
          summary: null,
          content: "Nội dung",
          coverImageUrl: null,
          externalLink: null,
          status: "PUBLISHED",
          authorId: 1,
          updatedBy: 1,
          publishedAt: "2026-12-08T10:00:00",
          createdAt: "2026-12-08T10:00:00",
          updatedAt: "2026-12-08T10:00:00",
        }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 200 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);

    await createAdminNews({
      title: "Thông báo",
      category: "EVENT",
      content: "Nội dung",
      status: "PUBLISHED",
    });
    await deleteAdminNews(8);

    expect(fetchMock).toHaveBeenNthCalledWith(
      2,
      "/api/admin/news",
      expect.objectContaining({
        method: "POST",
        headers: expect.objectContaining({ "X-XSRF-TOKEN": "csrf-token" }),
      }),
    );
    expect(fetchMock).toHaveBeenNthCalledWith(
      4,
      "/api/admin/news/8",
      expect.objectContaining({ method: "DELETE" }),
    );
  });

  it("surfaces API errors with the HTTP status", async () => {
    vi.stubGlobal(
      "fetch",
      vi
        .fn()
        .mockResolvedValue(
          Response.json({ detail: "Slug đã tồn tại" }, { status: 409 }),
        ),
    );

    await expect(getNews()).rejects.toMatchObject({
      name: "NewsApiError",
      status: 409,
      message: "Slug đã tồn tại",
    });
  });
});
