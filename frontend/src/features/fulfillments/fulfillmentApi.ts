import { fetchCsrfToken, getResponseErrorMessage } from "../auth/authApi";
import type {
  FulfillmentDecision,
  FulfillmentDecisionInput,
  FulfillmentEntry,
  FulfillmentUpsertInput,
} from "./fulfillment";

const CSRF_HEADER_NAME = "X-XSRF-TOKEN";

export class FulfillmentApiError extends Error {
  public readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = "FulfillmentApiError";
    this.status = status;
  }
}

async function throwResponseError(
  response: Response,
  fallbackMessage: string,
): Promise<never> {
  throw new FulfillmentApiError(
    await getResponseErrorMessage(response, fallbackMessage),
    response.status,
  );
}

async function sendMutation(url: string, body: unknown): Promise<Response> {
  const csrfToken = await fetchCsrfToken();
  const response = await fetch(url, {
    method: "POST",
    credentials: "same-origin",
    headers: {
      "Content-Type": "application/json",
      [CSRF_HEADER_NAME]: csrfToken,
    },
    body: JSON.stringify(body),
  });

  if (!response.ok) {
    await throwResponseError(
      response,
      "Thao tác với fulfillment không thành công.",
    );
  }

  return response;
}

export async function getFulfillments(
  serviceRequestId: number,
): Promise<FulfillmentEntry[]> {
  const response = await fetch(
    `/api/service-requests/${serviceRequestId}/fulfillments`,
    { method: "GET", credentials: "same-origin" },
  );

  if (!response.ok) {
    await throwResponseError(response, "Không thể tải lịch fulfillment.");
  }

  return (await response.json()) as FulfillmentEntry[];
}

export async function upsertFulfillment(
  serviceRequestId: number,
  input: FulfillmentUpsertInput,
): Promise<FulfillmentEntry> {
  const response = await sendMutation(
    `/api/service-requests/${serviceRequestId}/fulfillments`,
    input,
  );
  return (await response.json()) as FulfillmentEntry;
}

export async function createFulfillmentDecision(
  serviceRequestId: number,
  input: FulfillmentDecisionInput,
): Promise<FulfillmentDecision> {
  const response = await sendMutation(
    `/api/service-requests/${serviceRequestId}/fulfillment-decisions`,
    input,
  );
  return (await response.json()) as FulfillmentDecision;
}
