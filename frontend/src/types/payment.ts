import type { PaymentStatus } from '@/types/customer';

export type PaymentMethod = 'UPI' | 'CARD' | 'NET_BANKING' | 'WALLET';
export type PaymentRecordStatus = 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'REFUNDED';

export interface PaymentDto {
  id: string;
  orderId: string;
  provider: string;
  providerPaymentId: string;
  paymentMethod: PaymentMethod;
  amount: number;
  currency: string;
  status: PaymentRecordStatus;
  failureReason: string | null;
  paidAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface OrderPaymentSummaryDto {
  orderId: string;
  orderNumber: string;
  orderPaymentStatus: PaymentStatus;
  orderTotal: number;
  currency: string;
  eligibleForRestaurantAcceptance: boolean;
  latestPayment: PaymentDto | null;
  transactions: PaymentDto[];
}

export interface WebhookProcessResult {
  duplicate: boolean;
  eventId: string;
  eventType: string;
  orderId: string | null;
  status: string;
}

export const PAYMENT_METHOD_OPTIONS: { value: PaymentMethod; label: string; hint: string }[] = [
  { value: 'UPI', label: 'UPI', hint: 'Instant mock UPI authorization' },
  { value: 'CARD', label: 'Debit / Credit Card', hint: 'No card digits stored locally' },
  { value: 'NET_BANKING', label: 'Net Banking', hint: 'Simulated bank redirect' },
  { value: 'WALLET', label: 'Wallet', hint: 'Simulated digital wallet' },
];
