import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type { OrderDto } from '@/types/customer';
import type { EtaResponse, TrackingSnapshotDto } from '@/types/tracking';

export async function fetchTrackingSnapshot(orderId: string): Promise<TrackingSnapshotDto> {
  const { data } = await apiClient.get<ApiResponse<TrackingSnapshotDto>>(
    `/api/orders/${orderId}/tracking/snapshot`,
  );
  return data.data;
}

export async function fetchOrderEta(orderId: string): Promise<EtaResponse> {
  const { data } = await apiClient.get<ApiResponse<EtaResponse>>(`/api/orders/${orderId}/eta`);
  return data.data;
}

export async function confirmRiderPickup(orderId: string): Promise<OrderDto> {
  const { data } = await apiClient.post<ApiResponse<OrderDto>>(
    `/api/riders/me/orders/${orderId}/pickup`,
  );
  return data.data;
}

export async function confirmRiderDelivery(orderId: string): Promise<OrderDto> {
  const { data } = await apiClient.post<ApiResponse<OrderDto>>(
    `/api/riders/me/orders/${orderId}/deliver`,
  );
  return data.data;
}
