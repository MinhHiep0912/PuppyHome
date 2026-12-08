import { useEffect, useState } from "react";
import { ErrorBadge } from "../shared/ErrorBadge";
import { getNews, getNewsDetail, NewsApiError } from "./newsApi";
import type { NewsCategory, NewsDetail, NewsListItem, NewsPage } from "./news";
import "./PublicNewsPage.css";

const PAGE_SIZE = 10;

const categories: Array<{ value: NewsCategory | ""; label: string }> = [
  { value: "", label: "Tất cả" },
  { value: "QUEST", label: "Nhiệm vụ" },
  { value: "EVENT", label: "Sự kiện" },
  { value: "LOCATION", label: "Địa điểm" },
];

const categoryLabels: Record<NewsCategory, string> = {
  QUEST: "Nhiệm vụ",
  EVENT: "Sự kiện",
  LOCATION: "Địa điểm",
};

function safeHttpUrl(value: string | null): string | null {
  if (!value) return null;

  try {
    const url = new URL(value);
    return url.protocol === "http:" || url.protocol === "https:"
      ? url.toString()
      : null;
  } catch {
    return null;
  }
}

function formatDate(value: string | null): string {
  if (!value) return "Chưa có ngày đăng";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "Chưa có ngày đăng";
  return new Intl.DateTimeFormat("vi-VN", { dateStyle: "long" }).format(date);
}

function NewsDetailContent({ detail }: { detail: NewsDetail }) {
  const coverImageUrl = safeHttpUrl(detail.coverImageUrl);
  const externalLink = safeHttpUrl(detail.externalLink);

  return (
    <>
      <div className="public-news-detail__meta">
        <span>{categoryLabels[detail.category]}</span>
        <time dateTime={detail.publishedAt ?? undefined}>
          {formatDate(detail.publishedAt)}
        </time>
      </div>
      <h2>{detail.title}</h2>
      {coverImageUrl && (
        <img className="public-news-detail__image" src={coverImageUrl} alt="" />
      )}
      {detail.summary && (
        <p className="public-news-detail__summary">{detail.summary}</p>
      )}
      <div className="public-news-detail__content">{detail.content}</div>
      {externalLink && (
        <a
          className="public-news-detail__external"
          href={externalLink}
          target="_blank"
          rel="noopener noreferrer"
        >
          Xem liên kết liên quan
        </a>
      )}
    </>
  );
}

interface PublicNewsPageProps {
  basePath: string;
  slug?: string;
}

export function PublicNewsPage({ basePath, slug }: PublicNewsPageProps) {
  const [category, setCategory] = useState<NewsCategory | "">("");
  const [page, setPage] = useState(0);
  const [newsPage, setNewsPage] = useState<NewsPage<NewsListItem> | null>(null);
  const [detailsBySlug, setDetailsBySlug] = useState<
    Record<string, NewsDetail>
  >({});
  const [expandedSlug, setExpandedSlug] = useState<string | null>(slug ?? null);
  const [detailLoadingSlug, setDetailLoadingSlug] = useState<string | null>(
    null,
  );
  const [detailErrorsBySlug, setDetailErrorsBySlug] = useState<
    Record<string, string>
  >({});
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [errorStatus, setErrorStatus] = useState<number | null>(null);
  const [retryKey, setRetryKey] = useState(0);

  useEffect(() => {
    let cancelled = false;

    async function loadNews(): Promise<void> {
      setIsLoading(true);
      setError(null);
      setErrorStatus(null);

      try {
        const result = await getNews(page, PAGE_SIZE, category || undefined);
        const selectedSlug = slug || result.content[0]?.slug;
        const selectedNews = selectedSlug
          ? await getNewsDetail(selectedSlug)
          : null;

        if (!cancelled) {
          setNewsPage(result);
          if (selectedNews) {
            setDetailsBySlug((current) => ({
              ...current,
              [selectedNews.slug]: selectedNews,
            }));
          }
        }
      } catch (caughtError: unknown) {
        if (!cancelled) {
          setError(
            caughtError instanceof Error
              ? caughtError.message
              : "Không thể tải tin tức.",
          );
          setErrorStatus(
            caughtError instanceof NewsApiError ? caughtError.status : null,
          );
        }
      } finally {
        if (!cancelled) setIsLoading(false);
      }
    }

    void loadNews();
    return () => {
      cancelled = true;
    };
  }, [category, page, retryKey, slug]);

  useEffect(() => {
    setExpandedSlug(slug ?? null);
  }, [slug]);

  const selectedSlug = slug || newsPage?.content[0]?.slug;
  const selectedDetail = selectedSlug
    ? (detailsBySlug[selectedSlug] ?? null)
    : null;
  const pageCount = newsPage?.totalPages ?? 0;
  const isNotFound = errorStatus === 404 && slug !== undefined;
  const permissionError = errorStatus === 401 || errorStatus === 403;

  function retry(): void {
    setRetryKey((current) => current + 1);
  }

  async function loadMobileDetail(slugToLoad: string): Promise<void> {
    setDetailErrorsBySlug((current) => {
      const next = { ...current };
      delete next[slugToLoad];
      return next;
    });
    setDetailLoadingSlug(slugToLoad);
    try {
      const loaded = await getNewsDetail(slugToLoad);
      setDetailsBySlug((current) => ({ ...current, [slugToLoad]: loaded }));
    } catch (caughtError: unknown) {
      setDetailErrorsBySlug((current) => ({
        ...current,
        [slugToLoad]:
          caughtError instanceof Error
            ? caughtError.message
            : "Không thể tải nội dung tin.",
      }));
    } finally {
      setDetailLoadingSlug(null);
    }
  }

  async function toggleMobileDetail(item: NewsListItem): Promise<void> {
    if (expandedSlug === item.slug) {
      setExpandedSlug(null);
      return;
    }

    setExpandedSlug(item.slug);
    if (detailsBySlug[item.slug]) return;
    await loadMobileDetail(item.slug);
  }

  return (
    <section className="public-news" aria-labelledby="public-news-heading">
      <header className="public-news__heading">
        <p className="guest-eyebrow">TIN TỨC &amp; CẬP NHẬT</p>
        <h1 id="public-news-heading">Tin tức Puppy&apos;s Home</h1>
        <p>Cập nhật nhiệm vụ, sự kiện và những địa điểm đáng chú ý.</p>
      </header>

      <nav className="public-news__filters" aria-label="Lọc tin theo danh mục">
        {categories.map((item) => (
          <button
            key={item.value || "all"}
            type="button"
            className={category === item.value ? "is-active" : ""}
            aria-pressed={category === item.value}
            onClick={() => {
              setCategory(item.value);
              setPage(0);
            }}
          >
            {item.label}
          </button>
        ))}
      </nav>

      {isLoading && (
        <div className="state-panel" role="status">
          <span className="spinner" aria-hidden="true" />
          <p>Đang tải tin tức...</p>
        </div>
      )}

      {!isLoading && error && (
        <div className="public-news__error">
          <ErrorBadge message={error}>
            <button type="button" onClick={retry}>
              Thử tải lại
            </button>
          </ErrorBadge>
          {isNotFound && (
            <p>
              <a href={basePath}>Quay lại danh sách tin tức</a>
            </p>
          )}
          {permissionError && (
            <p role="note">Tin công khai không yêu cầu đăng nhập.</p>
          )}
        </div>
      )}

      {!isLoading && !error && newsPage && newsPage.content.length === 0 && (
        <div className="state-panel public-news__empty">
          <h2>Chưa có tin trong danh mục này</h2>
          <p>Tin mới sẽ xuất hiện tại đây khi được đăng.</p>
        </div>
      )}

      {!isLoading && !error && newsPage && newsPage.content.length > 0 && (
        <>
          <div className="public-news__layout">
            <nav
              className="public-news__list public-news__list--desktop"
              aria-label="Danh sách tin tức"
            >
              {newsPage.content.map((item) => {
                const imageUrl = safeHttpUrl(item.coverImageUrl);
                return (
                  <a
                    className={`public-news-card${selectedSlug === item.slug ? " public-news-card--active" : ""}`}
                    key={item.id}
                    href={`${basePath}/${encodeURIComponent(item.slug)}`}
                    aria-current={
                      selectedSlug === item.slug ? "page" : undefined
                    }
                  >
                    {imageUrl ? (
                      <img src={imageUrl} alt="" loading="lazy" />
                    ) : (
                      <span
                        className="public-news-card__placeholder"
                        aria-hidden="true"
                      >
                        PH
                      </span>
                    )}
                    <span className="public-news-card__body">
                      <span className="public-news-card__category">
                        {categoryLabels[item.category]}
                      </span>
                      <strong>{item.title}</strong>
                      <span className="public-news-card__date">
                        {formatDate(item.publishedAt)}
                      </span>
                      <span className="public-news-card__summary">
                        {item.summary || "Mở tin để xem nội dung chi tiết."}
                      </span>
                    </span>
                  </a>
                );
              })}
            </nav>

            <article className="public-news-detail" aria-live="polite">
              {selectedDetail ? (
                <NewsDetailContent detail={selectedDetail} />
              ) : (
                <p>Chọn một tin để xem nội dung.</p>
              )}
            </article>

            <div
              className="public-news__list public-news__list--mobile"
              role="list"
              aria-label="Danh sách tin tức"
            >
              {newsPage.content.map((item) => {
                const imageUrl = safeHttpUrl(item.coverImageUrl);
                const isExpanded = expandedSlug === item.slug;
                const cachedDetail = detailsBySlug[item.slug];
                const detailId = `news-detail-${item.id}`;

                return (
                  <article
                    className="public-news-accordion"
                    key={item.id}
                    role="listitem"
                  >
                    <button
                      className="public-news-accordion__toggle"
                      type="button"
                      aria-expanded={isExpanded}
                      aria-controls={detailId}
                      onClick={() => void toggleMobileDetail(item)}
                    >
                      {imageUrl ? (
                        <img src={imageUrl} alt="" loading="lazy" />
                      ) : (
                        <span
                          className="public-news-accordion__placeholder"
                          aria-hidden="true"
                        >
                          PH
                        </span>
                      )}
                      <span className="public-news-accordion__body">
                        <span className="public-news-accordion__category">
                          {categoryLabels[item.category]}
                        </span>
                        <strong>{item.title}</strong>
                        <span>{formatDate(item.publishedAt)}</span>
                      </span>
                      <span className="public-news-accordion__action">
                        {isExpanded ? "Thu gọn" : "Xem chi tiết"}
                      </span>
                    </button>
                    <div
                      className="public-news-accordion__panel"
                      id={detailId}
                      aria-live="polite"
                      hidden={!isExpanded}
                    >
                      {isExpanded &&
                        (detailLoadingSlug === item.slug ? (
                          <p role="status">Đang tải nội dung tin...</p>
                        ) : detailErrorsBySlug[item.slug] ? (
                          <ErrorBadge message={detailErrorsBySlug[item.slug]}>
                            <button
                              type="button"
                              onClick={() => void loadMobileDetail(item.slug)}
                            >
                              Thử lại
                            </button>
                          </ErrorBadge>
                        ) : cachedDetail ? (
                          <>
                            <div className="public-news-detail">
                              <NewsDetailContent detail={cachedDetail} />
                            </div>
                            <a
                              href={`${basePath}/${encodeURIComponent(item.slug)}`}
                            >
                              Mở trang chi tiết
                            </a>
                          </>
                        ) : null)}
                    </div>
                  </article>
                );
              })}
            </div>
          </div>

          {pageCount > 1 && (
            <nav
              className="public-news__pagination"
              aria-label="Phân trang tin tức"
            >
              <button
                type="button"
                onClick={() => setPage((current) => Math.max(0, current - 1))}
                disabled={page === 0}
              >
                Trang trước
              </button>
              <span>
                Trang {page + 1} / {pageCount}
              </span>
              <button
                type="button"
                onClick={() =>
                  setPage((current) => Math.min(pageCount - 1, current + 1))
                }
                disabled={page >= pageCount - 1}
              >
                Trang sau
              </button>
            </nav>
          )}
        </>
      )}
    </section>
  );
}
