import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  createPaymentIntent,
  fetchOrderPayments,
  simulateMockPaymentOutcome,
} from '@/services/payment.service';
import type { PaymentMethod } from '@/types/payment';

export function useOrderPayments(orderId: string | undefined) {
  return useQuery({
    queryKey: ['payments', 'order', orderId],
    queryFn: () => fetchOrderPayments(orderId!),
    enabled: Boolean(orderId),
    retry: false,
  });
}

export function useCreatePaymentIntent(orderId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({
      paymentMethod,
      idempotencyKey,
    }: {
      paymentMethod: PaymentMethod;
      idempotencyKey?: string;
    }) => createPaymentIntent(orderId, paymentMethod, idempotencyKey),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payments', 'order', orderId] });
      void qc.invalidateQueries({ queryKey: ['customer', 'order', orderId] });
    },
  });
}

export function useSimulateMockPayment(orderId: string) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (succeed: boolean) => simulateMockPaymentOutcome(orderId, succeed),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payments', 'order', orderId] });
      void qc.invalidateQueries({ queryKey: ['customer', 'order', orderId] });
      void qc.invalidateQueries({ queryKey: ['customer', 'orders'] });
    },
  });
}
