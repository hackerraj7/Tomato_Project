import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type { OrderSummaryDto } from '@/types/customer';
import type { PageResponse } from '@/types/restaurant';
import type {
  RiderAvailabilityPayload,
  RiderDto,
  RiderLocationDto,
  RiderLocationPayload,
  RiderProfilePayload,
} from '@/types/rider';

export async function fetchMyRiderProfile(): Promise<RiderDto> {
  const { data } = await apiClient.get<ApiResponse<RiderDto>>('/api/riders/me');
  return data.data;
}

export async function createMyRiderProfile(payload: RiderProfilePayload): Promise<RiderDto> {
  const { data } = await apiClient.post<ApiResponse<RiderDto>>('/api/riders/me/profile', payload);
  return data.data;
}

export async function updateMyRiderProfile(payload: RiderProfilePayload): Promise<RiderDto> {
  const { data } = await apiClient.put<ApiResponse<RiderDto>>('/api/riders/me', payload);
  return data.data;
}

export async function updateMyRiderAvailability(
  payload: RiderAvailabilityPayload,
): Promise<RiderDto> {
  const { data } = await apiClient.patch<ApiResponse<RiderDto>>(
    '/api/riders/me/availability',
    payload,
  );
  return data.data;
}

export async function fetchMyRiderOrders(
  page = 0,
  size = 20,
): Promise<PageResponse<OrderSummaryDto>> {
  const { data } = await apiClient.get<ApiResponse<PageResponse<OrderSummaryDto>>>(
    '/api/riders/me/orders',
    { params: { page, size } },
  );
  return data.data;
}

export async function sendRiderLocation(
  riderId: string,
  payload: RiderLocationPayload,
): Promise<RiderLocationDto> {
  const { data } = await apiClient.post<ApiResponse<RiderLocationDto>>(
    `/api/riders/${riderId}/location`,
    payload,
  );
  return data.data;
}
