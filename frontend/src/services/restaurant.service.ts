import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type {
  AdminRestaurantDetailDto,
  ApprovalStatus,
  CategoryDto,
  CategoryUpsertPayload,
  FoodType,
  ImageUploadResult,
  MenuItemDto,
  MenuItemUpsertPayload,
  OperatingHourEntry,
  PageResponse,
  PublicMenuResponse,
  PublicRestaurantDto,
  RestaurantDto,
  RestaurantImageType,
  RestaurantSummaryStats,
  RestaurantUpsertPayload,
} from '@/types/restaurant';

// --- Restaurant Owner APIs ---

export async function fetchMyRestaurant(): Promise<RestaurantDto> {
  const { data } = await apiClient.get<ApiResponse<RestaurantDto>>('/api/restaurants/me');
  return data.data;
}

export async function fetchMyRestaurantSummary(): Promise<RestaurantSummaryStats> {
  const { data } = await apiClient.get<ApiResponse<RestaurantSummaryStats>>(
    '/api/restaurants/me/summary',
  );
  return data.data;
}

export async function createMyRestaurant(payload: RestaurantUpsertPayload): Promise<RestaurantDto> {
  const { data } = await apiClient.post<ApiResponse<RestaurantDto>>('/api/restaurants', payload);
  return data.data;
}

export async function updateMyRestaurant(payload: RestaurantUpsertPayload): Promise<RestaurantDto> {
  const { data } = await apiClient.put<ApiResponse<RestaurantDto>>('/api/restaurants/me', payload);
  return data.data;
}

export async function toggleMyRestaurantStatus(isOpen: boolean): Promise<RestaurantDto> {
  const { data } = await apiClient.patch<ApiResponse<RestaurantDto>>('/api/restaurants/me/status', {
    value: isOpen,
  });
  return data.data;
}

export async function fetchMyOperatingHours(): Promise<OperatingHourEntry[]> {
  const { data } = await apiClient.get<ApiResponse<OperatingHourEntry[]>>(
    '/api/restaurants/me/hours',
  );
  return data.data;
}

export async function updateMyOperatingHours(
  hours: OperatingHourEntry[],
): Promise<OperatingHourEntry[]> {
  const { data } = await apiClient.put<ApiResponse<OperatingHourEntry[]>>(
    '/api/restaurants/me/hours',
    { hours },
  );
  return data.data;
}

export async function uploadRestaurantImage(
  file: File,
  type: RestaurantImageType,
  onProgress?: (percent: number) => void,
): Promise<ImageUploadResult> {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('type', type);

  const { data } = await apiClient.post<ApiResponse<ImageUploadResult>>(
    '/api/restaurants/me/images',
    formData,
    {
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (event) => {
        if (onProgress && event.total) {
          onProgress(Math.round((event.loaded * 100) / event.total));
        }
      },
    },
  );
  return data.data;
}

// --- Category APIs ---

export async function fetchMyCategories(): Promise<CategoryDto[]> {
  const { data } = await apiClient.get<ApiResponse<CategoryDto[]>>(
    '/api/restaurants/me/categories',
  );
  return data.data;
}

export async function createCategory(payload: CategoryUpsertPayload): Promise<CategoryDto> {
  const { data } = await apiClient.post<ApiResponse<CategoryDto>>(
    '/api/restaurants/me/categories',
    payload,
  );
  return data.data;
}

export async function updateCategory(
  categoryId: string,
  payload: CategoryUpsertPayload,
): Promise<CategoryDto> {
  const { data } = await apiClient.put<ApiResponse<CategoryDto>>(
    `/api/restaurants/me/categories/${categoryId}`,
    payload,
  );
  return data.data;
}

export async function toggleCategoryStatus(
  categoryId: string,
  isActive: boolean,
): Promise<CategoryDto> {
  const { data } = await apiClient.patch<ApiResponse<CategoryDto>>(
    `/api/restaurants/me/categories/${categoryId}/status`,
    { value: isActive },
  );
  return data.data;
}

export async function deleteCategory(categoryId: string): Promise<void> {
  await apiClient.delete(`/api/restaurants/me/categories/${categoryId}`);
}

// --- Menu Item APIs ---

export interface MenuItemQueryParams {
  page?: number;
  size?: number;
  categoryId?: string;
  foodType?: FoodType | '';
  available?: boolean | '';
  search?: string;
  sort?: string;
}

export async function fetchMyMenuItems(
  params: MenuItemQueryParams,
): Promise<PageResponse<MenuItemDto>> {
  const cleanParams: Record<string, string | number | boolean> = {
    page: params.page ?? 0,
    size: params.size ?? 10,
  };
  if (params.categoryId) cleanParams.categoryId = params.categoryId;
  if (params.foodType) cleanParams.foodType = params.foodType;
  if (params.available !== '' && params.available !== undefined) {
    cleanParams.available = params.available;
  }
  if (params.search?.trim()) cleanParams.search = params.search.trim();
  if (params.sort) cleanParams.sort = params.sort;

  const { data } = await apiClient.get<ApiResponse<PageResponse<MenuItemDto>>>(
    '/api/restaurants/me/menu-items',
    { params: cleanParams },
  );
  return data.data;
}

export async function fetchMyMenuItem(itemId: string): Promise<MenuItemDto> {
  const { data } = await apiClient.get<ApiResponse<MenuItemDto>>(
    `/api/restaurants/me/menu-items/${itemId}`,
  );
  return data.data;
}

export async function createMenuItem(payload: MenuItemUpsertPayload): Promise<MenuItemDto> {
  const { data } = await apiClient.post<ApiResponse<MenuItemDto>>(
    '/api/restaurants/me/menu-items',
    payload,
  );
  return data.data;
}

export async function updateMenuItem(
  itemId: string,
  payload: MenuItemUpsertPayload,
): Promise<MenuItemDto> {
  const { data } = await apiClient.put<ApiResponse<MenuItemDto>>(
    `/api/restaurants/me/menu-items/${itemId}`,
    payload,
  );
  return data.data;
}

export async function toggleMenuItemAvailability(
  itemId: string,
  isAvailable: boolean,
): Promise<MenuItemDto> {
  const { data } = await apiClient.patch<ApiResponse<MenuItemDto>>(
    `/api/restaurants/me/menu-items/${itemId}/availability`,
    { value: isAvailable },
  );
  return data.data;
}

export async function toggleMenuItemFeatured(
  itemId: string,
  isFeatured: boolean,
): Promise<MenuItemDto> {
  const { data } = await apiClient.patch<ApiResponse<MenuItemDto>>(
    `/api/restaurants/me/menu-items/${itemId}/featured`,
    { value: isFeatured },
  );
  return data.data;
}

export async function deleteMenuItem(itemId: string): Promise<void> {
  await apiClient.delete(`/api/restaurants/me/menu-items/${itemId}`);
}

// --- Public Discovery APIs ---

export async function fetchPublicRestaurants(params?: {
  page?: number;
  size?: number;
  search?: string;
  cuisine?: string;
  city?: string;
  sort?: string;
}): Promise<PageResponse<PublicRestaurantDto>> {
  const { data } = await apiClient.get<ApiResponse<PageResponse<PublicRestaurantDto>>>(
    '/api/restaurants',
    { params },
  );
  return data.data;
}

export async function fetchPublicMenu(restaurantId: string): Promise<PublicMenuResponse> {
  const { data } = await apiClient.get<ApiResponse<PublicMenuResponse>>(
    `/api/restaurants/${restaurantId}/menu`,
  );
  return data.data;
}

// --- Admin Restaurant APIs ---

export async function fetchAdminRestaurants(params?: {
  page?: number;
  size?: number;
  approvalStatus?: ApprovalStatus | '';
  city?: string;
  search?: string;
}): Promise<PageResponse<RestaurantDto>> {
  const clean: Record<string, string | number> = {
    page: params?.page ?? 0,
    size: params?.size ?? 15,
  };
  if (params?.approvalStatus) clean.approvalStatus = params.approvalStatus;
  if (params?.city?.trim()) clean.city = params.city.trim();
  if (params?.search?.trim()) clean.search = params.search.trim();

  const { data } = await apiClient.get<ApiResponse<PageResponse<RestaurantDto>>>(
    '/api/admin/restaurants',
    { params: clean },
  );
  return data.data;
}

export async function fetchAdminRestaurantDetail(id: string): Promise<AdminRestaurantDetailDto> {
  const { data } = await apiClient.get<ApiResponse<AdminRestaurantDetailDto>>(
    `/api/admin/restaurants/${id}`,
  );
  return data.data;
}

export async function updateAdminRestaurantApproval(
  id: string,
  approvalStatus: ApprovalStatus,
  notes?: string,
): Promise<RestaurantDto> {
  const { data } = await apiClient.patch<ApiResponse<RestaurantDto>>(
    `/api/admin/restaurants/${id}/approval`,
    { approvalStatus, notes },
  );
  return data.data;
}

export async function updateAdminRestaurantActive(
  id: string,
  isActive: boolean,
  reason?: string,
): Promise<RestaurantDto> {
  const { data } = await apiClient.patch<ApiResponse<RestaurantDto>>(
    `/api/admin/restaurants/${id}/status`,
    { isActive, reason },
  );
  return data.data;
}
