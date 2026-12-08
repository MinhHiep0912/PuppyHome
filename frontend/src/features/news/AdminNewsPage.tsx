import { useEffect, useState, type FormEvent } from "react";
import { ErrorBadge } from "../shared/ErrorBadge";
import type {
  AdminNewsListItem,
  NewsCategory,
  NewsCreateInput,
  NewsStatus,
  NewsUpdateInput,
} from "./news";
import {
  createAdminNews,
  deleteAdminNews,
  getAdminNews,
  getAdminNewsCounts,
  getNewsDetail,
  NewsApiError,
  updateAdminNews,
} from "./newsApi";
import "./AdminNewsPage.css";

const PAGE_SIZE = 10;

interface NewsFormValues {
  title: string;
  slug: string;
  category: NewsCategory;
  summary: string;
  content: string;
  coverImageUrl: string;
  externalLink: string;
  status: NewsStatus;
}

const EMPTY_FORM: NewsFormValues = {
  title: "",
  slug: "",
  category: "EVENT",
  summary: "",
  content: "",
  coverImageUrl: "",
  externalLink: "",
  status: "PUBLISHED",
};

function isHttpUrl(value: string): boolean {
  if (!value.trim()) return true;
  try {
    const url = new URL(value);
    return url.protocol === "http:" || url.protocol === "https:";
  } catch {
    return false;
  }
}

function formatDate(value: string | null): string {
  if (!value) return "Chưa đăng";
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? "Chưa đăng"
    : new Intl.DateTimeFormat("vi-VN", { dateStyle: "medium" }).format(date);
}

function isPermissionError(error: unknown): boolean {
  return (
    error instanceof NewsApiError &&
    (error.status === 401 || error.status === 403)
  );
}

function getErrorMessage(error: unknown): string {
  return error instanceof Error
    ? error.message
    : "Đã xảy ra lỗi không xác định.";
}

function buildInput(values: NewsFormValues): NewsCreateInput {
  return {
    title: values.title.trim(),
    slug: values.slug.trim() || undefined,
    category: values.category,
    summary: values.summary.trim() || null,
    content: values.content,
    coverImageUrl: values.coverImageUrl.trim() || null,
    externalLink: values.externalLink.trim() || null,
    status: values.status,
  };
}

export function AdminNewsPage() {
  const [news, setNews] = useState<AdminNewsListItem[]>([]);
  const [page, setPage] = useState(0);
  const [statusFilter, setStatusFilter] = useState<NewsStatus | "">("");
  const [totalPages, setTotalPages] = useState(0);
  const [newsCounts, setNewsCounts] = useState({
    published: 0,
    unpublished: 0,
  });
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [permissionDenied, setPermissionDenied] = useState(false);
  const [retryKey, setRetryKey] = useState(0);
  const [feedback, setFeedback] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [formValues, setFormValues] = useState<NewsFormValues>(EMPTY_FORM);
  const [editingNewsId, setEditingNewsId] = useState<number | null>(null);
  const [replaceContent, setReplaceContent] = useState(false);
  const [isLoadingContent, setIsLoadingContent] = useState(false);
  const [isSaving, setIsSaving] = useState(false);
  const [pendingNewsId, setPendingNewsId] = useState<number | null>(null);

  useEffect(() => {
    let cancelled = false;

    async function loadNews(): Promise<void> {
      setIsLoading(true);
      setLoadError(null);
      setPermissionDenied(false);
      try {
        const [result, counts] = await Promise.all([
          getAdminNews(page, PAGE_SIZE, statusFilter || undefined),
          getAdminNewsCounts(),
        ]);
        if (!cancelled) {
          setNews(result.content);
          setTotalPages(result.totalPages);
          setNewsCounts(counts);
        }
      } catch (error: unknown) {
        if (!cancelled) {
          if (isPermissionError(error)) {
            setPermissionDenied(true);
          } else {
            setLoadError(getErrorMessage(error));
          }
        }
      } finally {
        if (!cancelled) setIsLoading(false);
      }
    }

    void loadNews();
    return () => {
      cancelled = true;
    };
  }, [page, retryKey, statusFilter]);

  function resetForm(): void {
    setEditingNewsId(null);
    setFormValues(EMPTY_FORM);
    setReplaceContent(false);
    setActionError(null);
  }

  async function startEditing(item: AdminNewsListItem): Promise<void> {
    setEditingNewsId(item.id);
    setActionError(null);
    setReplaceContent(false);
    setFormValues({
      title: item.title,
      slug: item.slug,
      category: item.category,
      summary: item.summary ?? "",
      content: "",
      coverImageUrl: item.coverImageUrl ?? "",
      externalLink: item.externalLink ?? "",
      status: item.status,
    });

    if (item.status === "PUBLISHED") {
      setIsLoadingContent(true);
      try {
        const detail = await getNewsDetail(item.slug);
        setFormValues((current) => ({ ...current, content: detail.content }));
        setReplaceContent(true);
      } catch (error: unknown) {
        setActionError(
          `Không tải được nội dung hiện tại: ${getErrorMessage(error)}`,
        );
      } finally {
        setIsLoadingContent(false);
      }
    }
  }

  async function handleSubmit(
    event: FormEvent<HTMLFormElement>,
  ): Promise<void> {
    event.preventDefault();
    setActionError(null);
    setFeedback(null);

    if (!isHttpUrl(formValues.coverImageUrl)) {
      setActionError("URL ảnh bìa phải bắt đầu bằng http:// hoặc https://.");
      return;
    }
    if (!isHttpUrl(formValues.externalLink)) {
      setActionError("Liên kết ngoài phải bắt đầu bằng http:// hoặc https://.");
      return;
    }
    if (editingNewsId === null && !formValues.content.trim()) {
      setActionError("Nội dung tin không được để trống.");
      return;
    }
    if (
      editingNewsId !== null &&
      replaceContent &&
      !formValues.content.trim()
    ) {
      setActionError("Nội dung thay thế không được để trống.");
      return;
    }

    setIsSaving(true);
    try {
      if (editingNewsId === null) {
        const created = await createAdminNews(buildInput(formValues));
        setFeedback(`Đã tạo tin “${created.title}”.`);
      } else {
        const { content, ...fields } = buildInput(formValues);
        const input: NewsUpdateInput = {
          ...fields,
          ...(replaceContent ? { content } : {}),
        };
        const updated = await updateAdminNews(editingNewsId, input);
        setFeedback(`Đã cập nhật tin “${updated.title}”.`);
      }
      resetForm();
      setRetryKey((current) => current + 1);
    } catch (error: unknown) {
      if (isPermissionError(error)) {
        setPermissionDenied(true);
      } else {
        setActionError(getErrorMessage(error));
      }
    } finally {
      setIsSaving(false);
    }
  }

  async function handleDelete(item: AdminNewsListItem): Promise<void> {
    if (!window.confirm(`Xóa vĩnh viễn tin “${item.title}”?`)) return;

    setPendingNewsId(item.id);
    setFeedback(null);
    setActionError(null);
    try {
      await deleteAdminNews(item.id);
      setFeedback(`Đã xóa tin “${item.title}”.`);
      if (news.length === 1 && page > 0) {
        setPage((current) => current - 1);
      } else {
        setRetryKey((current) => current + 1);
      }
    } catch (error: unknown) {
      if (isPermissionError(error)) {
        setPermissionDenied(true);
      } else {
        setActionError(getErrorMessage(error));
      }
    } finally {
      setPendingNewsId(null);
    }
  }

  if (permissionDenied) {
    return (
      <section className="admin-news state-panel state-panel--error">
        <h1>Không có quyền truy cập</h1>
        <p>Phiên đăng nhập không hợp lệ hoặc tài khoản không có quyền Admin.</p>
      </section>
    );
  }

  return (
    <section className="admin-news" aria-labelledby="admin-news-heading">
      <header className="admin-news__heading">
        <div>
          <p className="eyebrow">QUẢN TRỊ</p>
          <h1 id="admin-news-heading">Quản lý tin tức</h1>
          <p>Tạo, cập nhật trạng thái hiển thị và xóa tin tức.</p>
        </div>
        <a className="admin-news__public-link" href="/news">
          Xem trang công khai
        </a>
        {!isLoading && !loadError && (
          <div className="admin-news__counts" aria-label="Tổng số tin theo trạng thái">
            <span>
              <strong>{newsCounts.published}</strong> đã xuất bản
            </span>
            <span>
              <strong>{newsCounts.unpublished}</strong> chưa xuất bản
            </span>
            <span>
              <strong>{newsCounts.published + newsCounts.unpublished}</strong>{" "}
              tổng cộng
            </span>
          </div>
        )}
      </header>

      {feedback && (
        <p className="admin-news__feedback" role="status">
          {feedback}
        </p>
      )}
      {actionError && <ErrorBadge message={actionError} />}

      <section className="admin-news__panel" aria-labelledby="admin-news-list">
        <div className="admin-news__list-heading">
          <h2 id="admin-news-list">Danh sách tin</h2>
          <label>
            Trạng thái
            <select
              className="field-select"
              value={statusFilter}
              onChange={(event) => {
                setStatusFilter(event.target.value as NewsStatus | "");
                setPage(0);
              }}
            >
              <option value="">Tất cả</option>
              <option value="PUBLISHED">Đã xuất bản</option>
              <option value="UNPUBLISHED">Chưa xuất bản</option>
            </select>
          </label>
        </div>

        {isLoading && (
          <div className="state-panel" role="status">
            <span className="spinner" aria-hidden="true" />
            <p>Đang tải danh sách tin quản trị...</p>
          </div>
        )}

        {!isLoading && loadError && (
          <ErrorBadge message={loadError}>
            <button
              type="button"
              onClick={() => setRetryKey((current) => current + 1)}
            >
              Thử tải lại
            </button>
          </ErrorBadge>
        )}

        {!isLoading && !loadError && news.length === 0 && (
          <div className="state-panel">
            <h3>Chưa có tin</h3>
            <p>Tạo tin đầu tiên bằng biểu mẫu bên dưới.</p>
          </div>
        )}

        {!isLoading && !loadError && news.length > 0 && (
          <div className="admin-news__table-wrap">
            <table className="admin-news__table">
              <thead>
                <tr>
                  <th scope="col">Tin</th>
                  <th scope="col">Danh mục</th>
                  <th scope="col">Trạng thái</th>
                  <th scope="col">Ngày đăng</th>
                  <th scope="col">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {news.map((item) => (
                  <tr key={item.id}>
                    <td>
                      <strong>{item.title}</strong>
                      <span className="admin-news__slug">{item.slug}</span>
                    </td>
                    <td>{item.category}</td>
                    <td>
                      <span
                        className={`admin-news__status admin-news__status--${item.status.toLowerCase()}`}
                      >
                        {item.status === "PUBLISHED"
                          ? "Đã xuất bản"
                          : "Chưa xuất bản"}
                      </span>
                    </td>
                    <td>{formatDate(item.publishedAt)}</td>
                    <td>
                      <div className="admin-news__row-actions">
                        <button
                          type="button"
                          onClick={() => void startEditing(item)}
                          disabled={
                            pendingNewsId !== null ||
                            isSaving ||
                            isLoadingContent
                          }
                        >
                          Sửa
                        </button>
                        <button
                          className="admin-news__delete"
                          type="button"
                          onClick={() => void handleDelete(item)}
                          disabled={pendingNewsId !== null || isSaving}
                        >
                          Xóa
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}

        {!isLoading && !loadError && totalPages > 1 && (
          <nav
            className="admin-news__pagination"
            aria-label="Phân trang quản trị tin"
          >
            <button
              type="button"
              disabled={page === 0}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              Trang trước
            </button>
            <span>
              Trang {page + 1} / {totalPages}
            </span>
            <button
              type="button"
              disabled={page >= totalPages - 1}
              onClick={() =>
                setPage((current) => Math.min(totalPages - 1, current + 1))
              }
            >
              Trang sau
            </button>
          </nav>
        )}
      </section>

      <section className="admin-news__panel" aria-labelledby="admin-news-form">
        <h2 id="admin-news-form">
          {editingNewsId === null ? "Tạo tin tức" : "Chỉnh sửa tin tức"}
        </h2>
        <form
          className="admin-news__form"
          onSubmit={(event) => void handleSubmit(event)}
        >
          <label>
            Tiêu đề
            <input
              value={formValues.title}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  title: event.target.value,
                }))
              }
              required
              maxLength={255}
              disabled={isSaving}
            />
          </label>
          <label>
            Slug (để trống để tự tạo)
            <input
              value={formValues.slug}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  slug: event.target.value,
                }))
              }
              pattern="[a-z0-9-]*"
              maxLength={255}
              disabled={isSaving}
            />
          </label>
          <label>
            Danh mục
            <select
              className="field-select"
              value={formValues.category}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  category: event.target.value as NewsCategory,
                }))
              }
              disabled={isSaving}
            >
              <option value="QUEST">Nhiệm vụ</option>
              <option value="EVENT">Sự kiện</option>
              <option value="LOCATION">Địa điểm</option>
            </select>
          </label>
          <label>
            Trạng thái hiển thị
            <select
              className="field-select"
              value={formValues.status}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  status: event.target.value as NewsStatus,
                }))
              }
              disabled={isSaving}
            >
              <option value="PUBLISHED">Đã xuất bản</option>
              <option value="UNPUBLISHED">Chưa xuất bản</option>
            </select>
          </label>
          <label className="admin-news__form-wide">
            Tóm tắt
            <textarea
              value={formValues.summary}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  summary: event.target.value,
                }))
              }
              maxLength={500}
              disabled={isSaving}
            />
          </label>
          {editingNewsId !== null && (
            <label className="admin-news__replace-content admin-news__form-wide">
              <input
                type="checkbox"
                checked={replaceContent}
                onChange={(event) => setReplaceContent(event.target.checked)}
                disabled={isSaving || isLoadingContent}
              />
              Thay thế nội dung hiện tại
            </label>
          )}
          {(editingNewsId === null || replaceContent) && (
            <label className="admin-news__form-wide">
              Nội dung (văn bản thuần)
              <textarea
                value={formValues.content}
                onChange={(event) =>
                  setFormValues((current) => ({
                    ...current,
                    content: event.target.value,
                  }))
                }
                required
                minLength={1}
                disabled={isSaving || isLoadingContent}
              />
            </label>
          )}
          {editingNewsId !== null && !replaceContent && (
            <p className="admin-news__note admin-news__form-wide">
              Nội dung hiện tại được giữ nguyên. Backend chưa cung cấp endpoint
              Admin để tải nội dung của tin chưa xuất bản; bật tùy chọn thay thế
              để nhập nội dung mới.
            </p>
          )}
          <label>
            URL ảnh bìa (HTTP/HTTPS)
            <input
              type="url"
              value={formValues.coverImageUrl}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  coverImageUrl: event.target.value,
                }))
              }
              maxLength={2048}
              disabled={isSaving}
            />
          </label>
          <label>
            Liên kết ngoài (HTTP/HTTPS)
            <input
              type="url"
              value={formValues.externalLink}
              onChange={(event) =>
                setFormValues((current) => ({
                  ...current,
                  externalLink: event.target.value,
                }))
              }
              maxLength={2048}
              disabled={isSaving}
            />
          </label>
          <div className="admin-news__form-actions admin-news__form-wide">
            <button type="submit" disabled={isSaving || isLoadingContent}>
              {isSaving
                ? "Đang lưu..."
                : editingNewsId === null
                  ? "Tạo tin"
                  : "Lưu thay đổi"}
            </button>
            {editingNewsId !== null && (
              <button
                className="admin-news__cancel"
                type="button"
                onClick={resetForm}
                disabled={isSaving}
              >
                Hủy chỉnh sửa
              </button>
            )}
          </div>
        </form>
      </section>
    </section>
  );
}
