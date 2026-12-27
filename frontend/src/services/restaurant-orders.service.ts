import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  OrderDto,
  OrderStatus,
  OrderStatusHistoryDto,
  OrderSummaryDto,
} from '@/types/customer';
import type { PageResponse } from '@/types/restaurant';

export async function fetchRestaurantOrders(params: {
  status?: OrderStatus[];
  page?: number;
  size?: number;
}): Promise<PageResponse<OrderSummaryDto>> {
  const searchParams = new URLSearchParams();
  searchParams.set('page', String(params.page ?? 0));
  searchParams.set('size', String(params.size ?? 20));
  if (params.status && params.status.length > 0) {
    params.status.forEach((s) => searchParams.append('status', s));
  }
  const { data } = await apiClient.get<ApiResponse<PageResponse<OrderSummaryDto>>>(
    `/api/restaurants/me/orders?${searchParams.toString()}`,
  );
  return data.data;
}

export async function fetchRestaurantOrderDetail(orderId: string): Promise<OrderDto> {
  const { data } = await apiClient.get<ApiResponse<OrderDto>>(
    `/api/restaurants/me/orders/${orderId}`,
  );
  return data.data;
}

export async function fetchRestaurantOrderHistory(
  orderId: string,
): Promise<OrderStatusHistoryDto[]> {
  const { data } = await apiClient.get<ApiResponse<OrderStatusHistoryDto[]>>(
    `/api/restaurants/me/orders/${orderId}/history`,
  );
  return data.data;
}

export async function acceptRestaurantOrder(orderId: string): Promise<OrderDto> {
  const { data } = await apiClient.post<ApiResponse<OrderDto>>(
    `/api/restaurants/me/orders/${orderId}/accept`,
  );
  return data.data;
}

export async function rejectRestaurantOrder(
  orderId: string,
  reason: string,
): Promise<OrderDto> {
  const { data } = await apiClient.post<ApiResponse<OrderDto>>(
    `/api/restaurants/me/orders/${orderId}/reject`,
    { reason: reason.trim() },
  );
  return data.data;
}

export async function updateRestaurantOrderStatus(
  orderId: string,
  status: OrderStatus,
  reason?: string,
): Promise<OrderDto> {
  const { data } = await apiClient.patch<ApiResponse<OrderDto>>(
    `/api/restaurants/me/orders/${orderId}/status`,
    { status, reason: reason?.trim() || undefined },
  );
  return data.data;
}
