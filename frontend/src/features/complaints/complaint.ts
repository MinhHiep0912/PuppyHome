export type ComplaintStatus =
  | "OPEN"
  | "REVIEWING"
  | "WAITING_CUSTOMER"
  | "RESOLVED"
  | "REJECTED";

export type ComplaintEvidenceType = "IMAGE" | "LINK";

export type ComplaintMessageKind = "MESSAGE" | "INFO_REQUEST";

export interface Complaint {
  id: number;
  serviceRequestId: number;
  customerId: number;
  relatedDate: string;
  content: string;
  status: ComplaintStatus;
  createdAt: string;
  updatedAt: string;
}

export interface ComplaintEvidence {
  id: number;
  complaintId: number;
  type: ComplaintEvidenceType;
  url: string | null;
  mimeType: string | null;
  sizeBytes: number | null;
  note: string | null;
  uploadedBy: number | null;
  createdAt: string;
  deletedAt: string | null;
  deletedBy: number | null;
}

export interface ComplaintMessage {
  id: number;
  complaintId: number;
  senderId: number;
  senderDisplayName: string | null;
  kind: ComplaintMessageKind;
  content: string;
  createdAt: string;
}

export interface ComplaintDetail {
  complaint: Complaint;
  evidence: ComplaintEvidence[];
  messages: ComplaintMessage[];
}

export interface ComplaintCreateInput {
  relatedDate: string;
  content: string;
}

export interface ComplaintLinkEvidenceInput {
  type: "LINK";
  url: string;
  note?: string | null;
}

export interface ComplaintMessageInput {
  content: string;
  requestMoreInfo?: boolean;
}

export interface ComplaintDecisionInput {
  decision: "ACCEPT" | "REJECT";
  reason?: string | null;
}
