import { useEffect, useState } from "react";
import type { Service } from "../service-catalog/service";
import { getPublishedServices } from "../service-catalog/serviceApi";
import { ErrorBadge } from "../shared/ErrorBadge";
import { PriceDisplayUnitSelector } from "../service-catalog/PriceDisplayUnitSelector";
import { PublicReviewList } from "../reviews/ReviewComponents";
import {
  formatServicePrice,
  type PriceDisplayUnit,
} from "../service-catalog/price";
import "./GuestPages.css";

export function GuestHomePage() {
  return (
    <div className="guest-home">
      <section className="guest-hero">
        <p className="guest-eyebrow">PUPPY&apos;S HOME</p>
        <h1>Chăm sóc thú cưng, dễ dàng và tận tâm</h1>
        <p>
          Khám phá dịch vụ, theo dõi thông tin và chuẩn bị trải nghiệm phù hợp
          với bạn bè bốn chân.
        </p>
        <div className="guest-hero__actions">
          <a className="guest-primary-action" href="/services">
            Xem dịch vụ
          </a>
          <a className="guest-secondary-action" href="/news">
            Xem tin tức
          </a>
        </div>
      </section>

      <section className="guest-feature-grid" aria-label="Điểm nổi bật">
        <article>
          <span>01</span>
          <h2>Dịch vụ minh bạch</h2>
          <p>Thông tin công khai được lấy từ hệ thống.</p>
        </article>
        <article>
          <span>02</span>
          <h2>Luồng rõ ràng</h2>
          <p>Giữ nội dung guest tách khỏi khu vực quản trị.</p>
        </article>
        <article>
          <span>03</span>
          <h2>Trải nghiệm nhất quán</h2>
          <p>Giao diện glassmorphism dùng chung visual tokens.</p>
        </article>
      </section>
    </div>
  );
}

export function GuestServicesPage() {
  const [services, setServices] = useState<Service[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [retryKey, setRetryKey] = useState(0);
  const [displayUnit, setDisplayUnit] = useState<PriceDisplayUnit>("K");

  useEffect(() => {
    let cancelled = false;
    void getPublishedServices()
      .then((data) => {
        if (!cancelled) setServices(data);
      })
      .catch((caughtError: unknown) => {
        if (!cancelled) {
          setError(
            caughtError instanceof Error
              ? caughtError.message
              : "Không thể tải dịch vụ.",
          );
        }
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [retryKey]);

  function retryLoading(): void {
    setIsLoading(true);
    setError(null);
    setRetryKey((current) => current + 1);
  }

  return (
    <section
      className="guest-services"
      aria-labelledby="guest-services-heading"
    >
      <header className="guest-page-heading">
        <p className="guest-eyebrow">DỊCH VỤ &amp; GIÁ</p>
        <h1 id="guest-services-heading">Khám phá dịch vụ</h1>
        <p>Danh sách dịch vụ công khai đang được cung cấp.</p>
      </header>

      {isLoading && (
        <div className="state-panel" role="status">
          Đang tải dịch vụ...
        </div>
      )}
      {!isLoading && error && (
        <ErrorBadge message={error}>
          <button type="button" onClick={retryLoading}>
            Thử tải lại
          </button>
        </ErrorBadge>
      )}
      {!isLoading && !error && services.length === 0 && (
        <div className="state-panel">
          <h2>Chưa có dịch vụ công khai</h2>
          <p>Dữ liệu sẽ xuất hiện khi dịch vụ được PUBLISHED.</p>
        </div>
      )}
      {!isLoading && !error && services.length > 0 && (
        <>
          <PriceDisplayUnitSelector
            value={displayUnit}
            onChange={setDisplayUnit}
          />
          <div className="guest-services__grid">
            {services.map((service) => (
              <article className="guest-service-card" key={service.id}>
                {service.imageUrl ? (
                  <img
                    src={service.imageUrl}
                    alt={service.name}
                    loading="lazy"
                  />
                ) : (
                  <div
                    className="guest-service-card__placeholder"
                    aria-hidden="true"
                  >
                    PH
                  </div>
                )}
                <div>
                  <span>DỊCH VỤ</span>
                  <h2>{service.name}</h2>
                  <p>
                    {service.shortDescription ||
                      service.description ||
                      "Thông tin đang được cập nhật."}
                  </p>
                  <p className="guest-service-card__price">
                    {formatServicePrice(
                      service.priceAmount,
                      service.priceCurrency,
                      service.priceUnit,
                      displayUnit,
                    )}
                  </p>
                  <a href="/login">Đăng nhập để tiếp tục</a>
                  <PublicReviewList serviceId={service.id} />
                </div>
              </article>
            ))}
          </div>
        </>
      )}
    </section>
  );
}
