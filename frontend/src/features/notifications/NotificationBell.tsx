import { useEffect, useRef, useState } from "react";
import { Bell } from "lucide-react";
import {
  getNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from "./notificationApi";
import {
  notificationHref,
  notificationTypeLabel,
  type AppNotification,
} from "./notification";
import "./notification.css";

const POLL_INTERVAL_MS = 30_000;
const PAGE_SIZE = 20;

type RolePrefix = "/admin" | "/customer" | "/employee";

interface NotificationBellProps {
  rolePrefix: RolePrefix;
}

function formatDateTime(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString("vi-VN", { hour12: false });
}

export function NotificationBell({ rolePrefix }: NotificationBellProps) {
  const [isOpen, setIsOpen] = useState(false);
  const [items, setItems] = useState<AppNotification[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [isMarkingAll, setIsMarkingAll] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    let cancelled = false;

    async function load(): Promise<void> {
      try {
        const page = await getNotifications(0, PAGE_SIZE);
        if (cancelled) {
          return;
        }
        setItems(page.content);
        setUnreadCount(page.unreadCount);
        setError(null);
      } catch (caughtError: unknown) {
        if (cancelled) {
          return;
        }
        setError(
          caughtError instanceof Error
            ? caughtError.message
            : "Không thể tải thông báo.",
        );
      } finally {
        if (!cancelled) {
          setIsLoading(false);
        }
      }
    }

    void load();
    const interval = window.setInterval(() => void load(), POLL_INTERVAL_MS);
    return () => {
      cancelled = true;
      window.clearInterval(interval);
    };
  }, []);

  useEffect(() => {
    function handlePointerDown(event: PointerEvent): void {
      if (
        containerRef.current &&
        !containerRef.current.contains(event.target as Node)
      ) {
        setIsOpen(false);
      }
    }

    function handleKeyDown(event: KeyboardEvent): void {
      if (event.key === "Escape") {
        setIsOpen(false);
        buttonRef.current?.focus();
      }
    }

    document.addEventListener("pointerdown", handlePointerDown);
    document.addEventListener("keydown", handleKeyDown);
    return () => {
      document.removeEventListener("pointerdown", handlePointerDown);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, []);

  async function handleMarkRead(notification: AppNotification): Promise<void> {
    if (notification.read) {
      return;
    }
    try {
      await markNotificationRead(notification.id);
      setItems((current) =>
        current.map((item) =>
          item.id === notification.id ? { ...item, read: true } : item,
        ),
      );
      setUnreadCount((current) => Math.max(0, current - 1));
    } catch {
      // Giữ nguyên trạng thái; lần poll sau sẽ đồng bộ lại.
    }
  }

  async function handleMarkAll(): Promise<void> {
    setIsMarkingAll(true);
    try {
      await markAllNotificationsRead();
      setItems((current) => current.map((item) => ({ ...item, read: true })));
      setUnreadCount(0);
    } catch {
      // Lỗi sẽ hiển thị ở lần tải lại.
    } finally {
      setIsMarkingAll(false);
    }
  }

  return (
    <div className="notification-bell" ref={containerRef}>
      <button
        ref={buttonRef}
        type="button"
        className="notification-bell__button"
        aria-label={
          unreadCount > 0 ? `Thông báo, ${unreadCount} chưa đọc` : "Thông báo"
        }
        aria-haspopup="dialog"
        aria-expanded={isOpen}
        onClick={() => setIsOpen((current) => !current)}
      >
        <Bell size={20} aria-hidden="true" />
        {unreadCount > 0 && (
          <span className="notification-bell__badge" aria-hidden="true">
            {unreadCount > 99 ? "99+" : unreadCount}
          </span>
        )}
      </button>

      {isOpen && (
        <div
          className="notification-bell__panel"
          role="dialog"
          aria-label="Thông báo"
        >
          <div className="notification-bell__header">
            <strong>Thông báo</strong>
            {unreadCount > 0 && (
              <button
                type="button"
                className="notification-bell__mark-all"
                disabled={isMarkingAll}
                onClick={() => void handleMarkAll()}
              >
                {isMarkingAll ? "Đang đánh dấu..." : "Đánh dấu đã đọc tất cả"}
              </button>
            )}
          </div>

          {isLoading && (
            <p className="notification-bell__state" role="status">
              Đang tải thông báo...
            </p>
          )}

          {!isLoading && error && (
            <p
              className="notification-bell__state notification-bell__state--error"
              role="alert"
            >
              {error}
            </p>
          )}

          {!isLoading && !error && items.length === 0 && (
            <p className="notification-bell__state">Chưa có thông báo.</p>
          )}

          {!isLoading && !error && items.length > 0 && (
            <ul className="notification-bell__list">
              {items.map((item) => {
                const href = notificationHref(item.messageRef, rolePrefix);
                const content = (
                  <>
                    <span
                      className={`notification-bell__dot${item.read ? " notification-bell__dot--read" : ""}`}
                      aria-hidden="true"
                    />
                    <span className="notification-bell__item-body">
                      <strong>
                        {item.title ?? notificationTypeLabel(item.type)}
                      </strong>
                      <span className="notification-bell__meta">
                        {item.title ? notificationTypeLabel(item.type) : null}
                        {item.title ? " · " : ""}
                        {formatDateTime(item.createdAt)}
                      </span>
                    </span>
                  </>
                );
                return (
                  <li key={item.id}>
                    {href ? (
                      <a
                        className={`notification-bell__item${item.read ? " notification-bell__item--read" : ""}`}
                        href={href}
                        onClick={() => void handleMarkRead(item)}
                      >
                        {content}
                      </a>
                    ) : (
                      <button
                        type="button"
                        className={`notification-bell__item notification-bell__item--button${item.read ? " notification-bell__item--read" : ""}`}
                        onClick={() => void handleMarkRead(item)}
                      >
                        {content}
                      </button>
                    )}
                  </li>
                );
              })}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
