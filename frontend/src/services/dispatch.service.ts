import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  AcceptOfferResult,
  RestaurantDispatchStatusDto,
  RiderOfferDto,
  RiderOffersResponse,
} from '@/types/dispatch';

export async function fetchRiderOffers(riderId: string): Promise<RiderOffersResponse> {
  const { data } = await apiClient.get<RiderOffersResponse>(`/api/riders/${riderId}/offers`);
  return data;
}

export async function acceptRiderOffer(
  riderId: string,
  offerId: string,
): Promise<AcceptOfferResult> {
  const { data } = await apiClient.post<ApiResponse<AcceptOfferResult>>(
    `/api/riders/${riderId}/offers/${offerId}/accept`,
  );
  return data.data;
}

export async function declineRiderOffer(
  riderId: string,
  offerId: string,
): Promise<RiderOfferDto> {
  const { data } = await apiClient.post<ApiResponse<RiderOfferDto>>(
    `/api/riders/${riderId}/offers/${offerId}/decline`,
  );
  return data.data;
}

export async function fetchRestaurantOrderDispatch(
  orderId: string,
): Promise<RestaurantDispatchStatusDto> {
  const { data } = await apiClient.get<ApiResponse<RestaurantDispatchStatusDto>>(
    `/api/restaurants/me/orders/${orderId}/dispatch`,
  );
  return data.data;
}
