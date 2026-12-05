import type { ComplaintStatus, ComplaintMessageKind } from "./complaint";

export function complaintStatusLabel(status: ComplaintStatus): string {
  switch (status) {
    case "OPEN":
      return "Mới";
    case "REVIEWING":
      return "Đang xem xét";
    case "WAITING_CUSTOMER":
      return "Chờ khách hàng bổ sung";
    case "RESOLVED":
      return "Đã giải quyết";
    case "REJECTED":
      return "Đã từ chối";
  }
}

export function complaintMessageKindLabel(kind: ComplaintMessageKind): string {
  return kind === "INFO_REQUEST" ? "Yêu cầu bổ sung" : "Tin nhắn";
}

export function isComplaintTerminal(status: ComplaintStatus): boolean {
  return status === "RESOLVED" || status === "REJECTED";
}

export function formatComplaintDateTime(value: string | null): string {
  return value ? value.split(".")[0].replace("T", " ") : "—";
}

export function formatFileSize(sizeBytes: number | null): string {
  if (sizeBytes === null) {
    return "—";
  }
  if (sizeBytes < 1024) {
    return `${sizeBytes} B`;
  }
  if (sizeBytes < 1024 * 1024) {
    return `${(sizeBytes / 1024).toFixed(1)} KB`;
  }
  return `${(sizeBytes / (1024 * 1024)).toFixed(1)} MB`;
}
