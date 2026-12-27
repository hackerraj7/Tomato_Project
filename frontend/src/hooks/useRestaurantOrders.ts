import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  acceptRestaurantOrder,
  fetchRestaurantOrderDetail,
  fetchRestaurantOrderHistory,
  fetchRestaurantOrders,
  rejectRestaurantOrder,
  updateRestaurantOrderStatus,
} from '@/services/restaurant-orders.service';
import type { OrderStatus } from '@/types/customer';

export function useRestaurantOrders(params: {
  status?: OrderStatus[];
  page?: number;
  size?: number;
}) {
  return useQuery({
    queryKey: ['restaurant', 'orders', params],
    queryFn: () => fetchRestaurantOrders(params),
    refetchInterval: 30_000,
  });
}

export function useRestaurantOrderDetail(orderId: string | undefined) {
  return useQuery({
    queryKey: ['restaurant', 'order', orderId],
    queryFn: () => fetchRestaurantOrderDetail(orderId!),
    enabled: Boolean(orderId),
  });
}

export function useRestaurantOrderHistory(orderId: string | undefined) {
  return useQuery({
    queryKey: ['restaurant', 'order-history', orderId],
    queryFn: () => fetchRestaurantOrderHistory(orderId!),
    enabled: Boolean(orderId),
  });
}

function useInvalidateRestaurantOrder() {
  const qc = useQueryClient();
  return (orderId: string) => {
    void qc.invalidateQueries({ queryKey: ['restaurant', 'orders'] });
    void qc.invalidateQueries({ queryKey: ['restaurant', 'order', orderId] });
    void qc.invalidateQueries({ queryKey: ['restaurant', 'order-history', orderId] });
  };
}

export function useAcceptRestaurantOrder() {
  const invalidate = useInvalidateRestaurantOrder();
  return useMutation({
    mutationFn: (orderId: string) => acceptRestaurantOrder(orderId),
    onSuccess: (order) => invalidate(order.id),
  });
}

export function useRejectRestaurantOrder() {
  const invalidate = useInvalidateRestaurantOrder();
  return useMutation({
    mutationFn: ({ orderId, reason }: { orderId: string; reason: string }) =>
      rejectRestaurantOrder(orderId, reason),
    onSuccess: (order) => invalidate(order.id),
  });
}

export function useUpdateRestaurantOrderStatus() {
  const invalidate = useInvalidateRestaurantOrder();
  return useMutation({
    mutationFn: ({
      orderId,
      status,
      reason,
    }: {
      orderId: string;
      status: OrderStatus;
      reason?: string;
    }) => updateRestaurantOrderStatus(orderId, status, reason),
    onSuccess: (order) => invalidate(order.id),
  });
}
