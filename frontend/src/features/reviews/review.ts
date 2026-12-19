export type ReviewModerationStatus = "PENDING" | "APPROVED" | "REJECTED";

export interface Review {
  id: number;
  userId: number;
  customerDisplayName: string | null;
  serviceRequestId: number;
  serviceId: number;
  rating: number;
  content: string | null;
  moderationStatus: ReviewModerationStatus;
  createdAt: string;
  updatedAt: string;
}

export interface ReviewModeration {
  id: number;
  actorId: number;
  actorDisplayName: string | null;
  fromStatus: ReviewModerationStatus | null;
  toStatus: ReviewModerationStatus;
  reason: string | null;
  createdAt: string;
}

export interface ReviewDetail {
  review: Review;
  moderationHistory: ReviewModeration[];
}
