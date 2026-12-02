export type FulfillmentStatus = "DONE" | "MISSED" | "PENDING";

export interface FulfillmentEntry {
  id: number | null;
  serviceRequestId: number;
  serviceDate: string;
  periodStartAt: string;
  periodEndAt: string;
  status: FulfillmentStatus;
  result: string | null;
  filledBy: number | null;
  filledByDisplayName: string | null;
  updatedBy: number | null;
  updatedByDisplayName: string | null;
  createdAt: string | null;
  updatedAt: string | null;
  requiresReview: boolean;
}

export interface FulfillmentUpsertInput {
  serviceDate: string;
  status: "DONE" | "MISSED";
  result?: string | null;
}

export interface FulfillmentDecision {
  id: number;
  serviceRequestId: number;
  adminId: number;
  daysCompensated: number;
  reason: string;
  decidedAt: string;
  createdAt: string;
  endAt: string;
}

export interface FulfillmentDecisionInput {
  daysCompensated: number;
  reason: string;
}
