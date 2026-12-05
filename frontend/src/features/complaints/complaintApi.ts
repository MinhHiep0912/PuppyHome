import { fetchCsrfToken, getResponseErrorMessage } from "../auth/authApi";
import type {
  Complaint,
  ComplaintCreateInput,
  ComplaintDecisionInput,
  ComplaintDetail,
  ComplaintEvidence,
  ComplaintLinkEvidenceInput,
  ComplaintMessage,
  ComplaintMessageInput,
} from "./complaint";

const CSRF_HEADER_NAME = "X-XSRF-TOKEN";

export class ComplaintApiError extends Error {
  public readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "ComplaintApiError";
    this.status = status;
  }
}

async function throwResponseError(
  response: Response,
  fallbackMessage: string,
): Promise<never> {
  throw new ComplaintApiError(
    await getResponseErrorMessage(response, fallbackMessage),
    response.status,
  );
}

async function requestJson<T>(
  path: string,
  init: RequestInit,
  fallbackMessage: string,
): Promise<T> {
  const response = await fetch(path, {
    credentials: "same-origin",
    ...init,
  });

  if (!response.ok) {
    await throwResponseError(response, fallbackMessage);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  return (await response.json()) as T;
}

async function jsonMutationHeaders(): Promise<HeadersInit> {
  return {
    "Content-Type": "application/json",
    [CSRF_HEADER_NAME]: await fetchCsrfToken(),
  };
}

const ERROR_MESSAGES: Record<string, string> = {
  COMPLAINT_NOT_ALLOWED:
    "Khiếu nại không thể thực hiện ở trạng thái hoặc yêu cầu hiện tại.",
  EVIDENCE_DELETED: "Bằng chứng đã bị xóa và không thể truy cập.",
  STORAGE_FAILURE: "Lỗi lưu trữ file. Vui lòng thử lại.",
  VALIDATION_ERROR: "Dữ liệu gửi lên không hợp lệ.",
};

export function describeComplaintError(error: unknown): string {
  if (error instanceof ComplaintApiError) {
    const mapped = ERROR_MESSAGES[error.message];
    if (mapped) {
      return mapped;
    }
    if (error.status === 401) {
      return "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.";
    }
    if (error.status === 403) {
      return "Bạn không có quyền thực hiện thao tác này.";
    }
    if (error.status === 404) {
      return (
        error.message ||
        "Không tìm thấy dữ liệu hoặc bạn không có quyền truy cập."
      );
    }
  }
  return error instanceof Error
    ? error.message
    : "Đã xảy ra lỗi không xác định.";
}

export function getComplaints(): Promise<Complaint[]> {
  return requestJson(
    "/api/complaints",
    { method: "GET" },
    "Không thể tải danh sách khiếu nại.",
  );
}

export function getComplaint(complaintId: number): Promise<ComplaintDetail> {
  return requestJson(
    `/api/complaints/${complaintId}`,
    { method: "GET" },
    "Không thể tải chi tiết khiếu nại.",
  );
}

export function getEvidenceContentUrl(
  complaintId: number,
  evidenceId: number,
): string {
  return `/api/complaints/${complaintId}/evidence/${evidenceId}/content`;
}

export async function createComplaint(
  serviceRequestId: number,
  input: ComplaintCreateInput,
): Promise<Complaint> {
  return requestJson(
    `/api/service-requests/${serviceRequestId}/complaints`,
    {
      method: "POST",
      headers: await jsonMutationHeaders(),
      body: JSON.stringify(input),
    },
    "Không thể tạo khiếu nại.",
  );
}

export async function addImageEvidence(
  complaintId: number,
  file: File,
  note?: string | null,
): Promise<ComplaintEvidence> {
  const csrfToken = await fetchCsrfToken();
  const trimmedNote = note?.trim();
  const query = trimmedNote ? `?note=${encodeURIComponent(trimmedNote)}` : "";
  const body = new FormData();
  body.append("file", file);

  const response = await fetch(
    `/api/complaints/${complaintId}/evidence${query}`,
    {
      method: "POST",
      credentials: "same-origin",
      headers: { [CSRF_HEADER_NAME]: csrfToken },
      body,
    },
  );

  if (!response.ok) {
    await throwResponseError(response, "Không thể tải ảnh bằng chứng lên.");
  }

  return (await response.json()) as ComplaintEvidence;
}

export async function addLinkEvidence(
  complaintId: number,
  input: ComplaintLinkEvidenceInput,
): Promise<ComplaintEvidence> {
  return requestJson(
    `/api/complaints/${complaintId}/evidence`,
    {
      method: "POST",
      headers: await jsonMutationHeaders(),
      body: JSON.stringify(input),
    },
    "Không thể thêm liên kết bằng chứng.",
  );
}

export async function deleteEvidence(
  complaintId: number,
  evidenceId: number,
): Promise<void> {
  const csrfToken = await fetchCsrfToken();
  const response = await fetch(
    `/api/complaints/${complaintId}/evidence/${evidenceId}`,
    {
      method: "DELETE",
      credentials: "same-origin",
      headers: { [CSRF_HEADER_NAME]: csrfToken },
    },
  );

  if (!response.ok) {
    await throwResponseError(response, "Không thể xóa bằng chứng.");
  }
}

export async function addComplaintMessage(
  complaintId: number,
  input: ComplaintMessageInput,
): Promise<ComplaintMessage> {
  return requestJson(
    `/api/complaints/${complaintId}/messages`,
    {
      method: "POST",
      headers: await jsonMutationHeaders(),
      body: JSON.stringify(input),
    },
    "Không thể gửi tin nhắn.",
  );
}

export async function updateComplaintStatus(
  complaintId: number,
): Promise<Complaint> {
  return requestJson(
    `/api/admin/complaints/${complaintId}/status`,
    {
      method: "PATCH",
      headers: await jsonMutationHeaders(),
      body: JSON.stringify({ status: "REVIEWING" }),
    },
    "Không thể cập nhật trạng thái khiếu nại.",
  );
}

export async function createComplaintDecision(
  complaintId: number,
  input: ComplaintDecisionInput,
): Promise<Complaint> {
  return requestJson(
    `/api/complaints/${complaintId}/decisions`,
    {
      method: "POST",
      headers: await jsonMutationHeaders(),
      body: JSON.stringify(input),
    },
    "Không thể ghi quyết định khiếu nại.",
  );
}
