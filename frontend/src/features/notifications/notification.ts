export type NotificationType =
  | "SYSTEM"
  | "TASK"
  | "REQUEST"
  | "COMPLAINT"
  | "FULFILLMENT"
  | "NEWS";

export interface AppNotification {
  id: number;
  type: NotificationType;
  title: string | null;
  messageRef: string | null;
  read: boolean;
  createdAt: string;
}

export interface NotificationPage {
  content: AppNotification[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  unreadCount: number;
}

const TYPE_LABELS: Record<NotificationType, string> = {
  SYSTEM: "Hệ thống",
  TASK: "Công việc",
  REQUEST: "Yêu cầu dịch vụ",
  COMPLAINT: "Khiếu nại",
  FULFILLMENT: "Bù ngày",
  NEWS: "Tin tức",
};

export function notificationTypeLabel(type: NotificationType): string {
  return TYPE_LABELS[type] ?? type;
}

export function notificationHref(
  messageRef: string | null,
  rolePrefix: "/admin" | "/customer" | "/employee",
): string | null {
  if (!messageRef) {
    return null;
  }
  const separator = messageRef.indexOf(":");
  if (separator <= 0) {
    return null;
  }
  const kind = messageRef.slice(0, separator);
  const value = messageRef.slice(separator + 1);

  switch (kind) {
    case "service-request":
      if (rolePrefix === "/employee") {
        return "/employee/tasks";
      }
      return `${rolePrefix}/service-requests`;
    case "task":
      return rolePrefix === "/customer" ? null : `${rolePrefix}/tasks`;
    case "complaint":
      return `${rolePrefix}/complaints/${encodeURIComponent(value)}`;
    case "news":
      return rolePrefix === "/customer"
        ? `/customer/news/${encodeURIComponent(value)}`
        : `/news/${encodeURIComponent(value)}`;
    case "review":
      if (rolePrefix === "/admin") {
        return "/admin/reviews";
      }
      return rolePrefix === "/customer" ? "/customer/service-requests" : null;
    default:
      return null;
  }
}
