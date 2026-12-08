import { fetchCsrfToken, getResponseErrorMessage } from "../auth/authApi";
import type {
  AdminNews,
  AdminNewsListItem,
  NewsCategory,
  NewsCreateInput,
  NewsDetail,
  NewsListItem,
  NewsPage,
  NewsStatus,
  NewsUpdateInput,
} from "./news";

const CSRF_HEADER_NAME = "X-XSRF-TOKEN";

export class NewsApiError extends Error {
  public readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "NewsApiError";
    this.status = status;
  }
}

async function throwResponseError(
  response: Response,
  fallbackMessage: string,
): Promise<never> {
  throw new NewsApiError(
    await getResponseErrorMessage(response, fallbackMessage),
    response.status,
  );
}

export async function getNews(
  page = 0,
  size = 10,
  category?: NewsCategory,
): Promise<NewsPage<NewsListItem>> {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  if (category) query.set("category", category);

  const response = await fetch(`/api/news?${query.toString()}`, {
    method: "GET",
    credentials: "same-origin",
  });

  if (!response.ok) {
    await throwResponseError(response, "Không thể tải danh sách tin tức.");
  }

  return (await response.json()) as NewsPage<NewsListItem>;
}

export async function getNewsDetail(slug: string): Promise<NewsDetail> {
  const response = await fetch(`/api/news/${encodeURIComponent(slug)}`, {
    method: "GET",
    credentials: "same-origin",
  });

  if (!response.ok) {
    await throwResponseError(response, "Không thể tải nội dung tin tức.");
  }

  return (await response.json()) as NewsDetail;
}

export async function getAdminNews(
  page = 0,
  size = 10,
  status?: NewsStatus,
): Promise<NewsPage<AdminNewsListItem>> {
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  if (status) query.set("status", status);

  const response = await fetch(`/api/admin/news?${query.toString()}`, {
    method: "GET",
    credentials: "same-origin",
  });

  if (!response.ok) {
    await throwResponseError(response, "Không thể tải danh sách tin quản trị.");
  }

  return (await response.json()) as NewsPage<AdminNewsListItem>;
}

export interface AdminNewsCounts {
  published: number;
  unpublished: number;
}

export async function getAdminNewsCounts(): Promise<AdminNewsCounts> {
  const [published, unpublished] = await Promise.all([
    getAdminNews(0, 1, "PUBLISHED"),
    getAdminNews(0, 1, "UNPUBLISHED"),
  ]);

  return {
    published: published.totalElements,
    unpublished: unpublished.totalElements,
  };
}

async function sendMutation(
  url: string,
  method: "POST" | "PUT" | "DELETE",
  body?: unknown,
): Promise<Response> {
  const csrfToken = await fetchCsrfToken();
  const headers: Record<string, string> = {
    [CSRF_HEADER_NAME]: csrfToken,
  };

  if (body !== undefined) headers["Content-Type"] = "application/json";

  const response = await fetch(url, {
    method,
    credentials: "same-origin",
    headers,
    ...(body === undefined ? {} : { body: JSON.stringify(body) }),
  });

  if (!response.ok) {
    await throwResponseError(
      response,
      "Thao tác với tin tức không thành công.",
    );
  }

  return response;
}

export async function createAdminNews(
  input: NewsCreateInput,
): Promise<AdminNews> {
  const response = await sendMutation("/api/admin/news", "POST", input);
  return (await response.json()) as AdminNews;
}

export async function updateAdminNews(
  id: number,
  input: NewsUpdateInput,
): Promise<AdminNews> {
  const response = await sendMutation(`/api/admin/news/${id}`, "PUT", input);
  return (await response.json()) as AdminNews;
}

export async function deleteAdminNews(id: number): Promise<void> {
  await sendMutation(`/api/admin/news/${id}`, "DELETE");
}
