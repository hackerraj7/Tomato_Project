import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  OrderPaymentSummaryDto,
  PaymentDto,
  PaymentMethod,
  WebhookProcessResult,
} from '@/types/payment';

export async function fetchOrderPayments(orderId: string): Promise<OrderPaymentSummaryDto> {
  const { data } = await apiClient.get<ApiResponse<OrderPaymentSummaryDto>>(
    `/api/payments/orders/${orderId}`,
  );
  return data.data;
}

export async function createPaymentIntent(
  orderId: string,
  paymentMethod: PaymentMethod,
  idempotencyKey?: string,
): Promise<PaymentDto> {
  const { data } = await apiClient.post<ApiResponse<PaymentDto>>(
    `/api/payments/orders/${orderId}/intent`,
    { paymentMethod },
    idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined,
  );
  return data.data;
}

export async function simulateMockPaymentOutcome(
  orderId: string,
  succeed: boolean,
): Promise<WebhookProcessResult> {
  const { data } = await apiClient.post<ApiResponse<WebhookProcessResult>>(
    `/api/payments/orders/${orderId}/mock-complete`,
    { succeed },
  );
  return data.data;
}
