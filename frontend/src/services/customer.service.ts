import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  AddressUpsertPayload,
  CartDto,
  CustomerAddressDto,
  OrderDto,
  OrderStatusHistoryDto,
  OrderSummaryDto,
} from '@/types/customer';
import type {
  OperatingHourEntry,
  PageResponse,
  PublicMenuResponse,
  PublicRestaurantDto,
} from '@/types/restaurant';

// --- Public Catalogue ---

export async function fetchPublicRestaurantDetail(id: string): Promise<PublicRestaurantDto> {
  const { data } = await apiClient.get<ApiResponse<PublicRestaurantDto>>(`/api/restaurants/${id}`);
  return data.data;
}

export async function fetchPublicRestaurantHours(id: string): Promise<OperatingHourEntry[]> {
  const { data } = await apiClient.get<ApiResponse<OperatingHourEntry[]>>(
    `/api/restaurants/${id}/hours`,
  );
  return data.data;
}

export async function fetchPublicMenuById(restaurantId: string): Promise<PublicMenuResponse> {
  const { data } = await apiClient.get<ApiResponse<PublicMenuResponse>>(
    `/api/restaurants/${restaurantId}/menu`,
  );
  return data.data;
}

export async function fetchDiscoverRestaurants(params: {
  page?: number;
  size?: number;
  search?: string;
  cuisine?: string;
  city?: string;
  openOnly?: boolean;
  sort?: string;
}): Promise<PageResponse<PublicRestaurantDto>> {
  const clean: Record<string, string | number | boolean> = {
    page: params.page ?? 0,
    size: params.size ?? 12,
  };
  if (params.search?.trim()) clean.search = params.search.trim();
  if (params.cuisine?.trim()) clean.cuisine = params.cuisine.trim();
  if (params.city?.trim()) clean.city = params.city.trim();
  if (params.openOnly) clean.openOnly = true;
  if (params.sort) clean.sort = params.sort;

  const { data } = await apiClient.get<ApiResponse<PageResponse<PublicRestaurantDto>>>(
    '/api/restaurants',
    { params: clean },
  );
  return data.data;
}

// --- Customer Addresses ---

export async function fetchMyAddresses(): Promise<CustomerAddressDto[]> {
  const { data } = await apiClient.get<ApiResponse<CustomerAddressDto[]>>(
    '/api/customers/me/addresses',
  );
  return data.data;
}

export async function createAddress(payload: AddressUpsertPayload): Promise<CustomerAddressDto> {
  const { data } = await apiClient.post<ApiResponse<CustomerAddressDto>>(
    '/api/customers/me/addresses',
    payload,
  );
  return data.data;
}

export async function updateAddress(
  addressId: string,
  payload: AddressUpsertPayload,
): Promise<CustomerAddressDto> {
  const { data } = await apiClient.put<ApiResponse<CustomerAddressDto>>(
    `/api/customers/me/addresses/${addressId}`,
    payload,
  );
  return data.data;
}

export async function setDefaultAddress(addressId: string): Promise<CustomerAddressDto> {
  const { data } = await apiClient.patch<ApiResponse<CustomerAddressDto>>(
    `/api/customers/me/addresses/${addressId}/default`,
  );
  return data.data;
}

export async function deleteAddress(addressId: string): Promise<void> {
  await apiClient.delete(`/api/customers/me/addresses/${addressId}`);
}

// --- Shopping Cart ---

export async function fetchMyCart(): Promise<CartDto> {
  const { data } = await apiClient.get<ApiResponse<CartDto>>('/api/cart');
  return data.data;
}

export async function addCartItem(payload: {
  menuItemId: string;
  quantity: number;
  replaceCart?: boolean;
}): Promise<CartDto> {
  const { data } = await apiClient.post<ApiResponse<CartDto>>('/api/cart/items', {
    menuItemId: payload.menuItemId,
    quantity: payload.quantity,
    replaceCart: Boolean(payload.replaceCart),
  });
  return data.data;
}

export async function updateCartItemQty(itemId: string, quantity: number): Promise<CartDto> {
  const { data } = await apiClient.patch<ApiResponse<CartDto>>(`/api/cart/items/${itemId}`, {
    quantity,
  });
  return data.data;
}

export async function removeCartItem(itemId: string): Promise<CartDto> {
  const { data } = await apiClient.delete<ApiResponse<CartDto>>(`/api/cart/items/${itemId}`);
  return data.data;
}

export async function clearMyCart(): Promise<void> {
  await apiClient.delete('/api/cart');
}

// --- Orders ---

export async function createOrder(
  payload: { deliveryAddressId: string; specialInstructions?: string },
  idempotencyKey: string,
): Promise<OrderDto> {
  const { data } = await apiClient.post<ApiResponse<OrderDto>>('/api/orders', payload, {
    headers: { 'Idempotency-Key': idempotencyKey },
  });
  return data.data;
}

export async function fetchMyOrders(page = 0, size = 10): Promise<PageResponse<OrderSummaryDto>> {
  const { data } = await apiClient.get<ApiResponse<PageResponse<OrderSummaryDto>>>('/api/orders', {
    params: { page, size },
  });
  return data.data;
}

export async function fetchMyOrderDetail(id: string): Promise<OrderDto> {
  const { data } = await apiClient.get<ApiResponse<OrderDto>>(`/api/orders/${id}`);
  return data.data;
}

export async function fetchMyOrderHistory(id: string): Promise<OrderStatusHistoryDto[]> {
  const { data } = await apiClient.get<ApiResponse<OrderStatusHistoryDto[]>>(
    `/api/orders/${id}/history`,
  );
  return data.data;
}

export async function cancelMyOrder(id: string, reason?: string): Promise<OrderDto> {
  const { data } = await apiClient.post<ApiResponse<OrderDto>>(`/api/orders/${id}/cancel`, {
    reason: reason?.trim() || undefined,
  });
  return data.data;
}
