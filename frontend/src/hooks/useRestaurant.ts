import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  createCategory,
  createMenuItem,
  createMyRestaurant,
  deleteCategory,
  deleteMenuItem,
  fetchAdminRestaurantDetail,
  fetchAdminRestaurants,
  fetchMyCategories,
  fetchMyMenuItem,
  fetchMyMenuItems,
  fetchMyOperatingHours,
  fetchMyRestaurant,
  fetchMyRestaurantSummary,
  fetchPublicRestaurants,
  toggleCategoryStatus,
  toggleMenuItemAvailability,
  toggleMenuItemFeatured,
  toggleMyRestaurantStatus,
  updateAdminRestaurantActive,
  updateAdminRestaurantApproval,
  updateCategory,
  updateMenuItem,
  updateMyOperatingHours,
  updateMyRestaurant,
  type MenuItemQueryParams,
} from '@/services/restaurant.service';
import type {
  ApprovalStatus,
  CategoryUpsertPayload,
  MenuItemUpsertPayload,
  OperatingHourEntry,
  RestaurantUpsertPayload,
} from '@/types/restaurant';

export function useMyRestaurant() {
  return useQuery({
    queryKey: ['restaurant', 'me'],
    queryFn: fetchMyRestaurant,
    retry: false,
  });
}

export function useMyRestaurantSummary() {
  return useQuery({
    queryKey: ['restaurant', 'summary'],
    queryFn: fetchMyRestaurantSummary,
    retry: 1,
  });
}

export function useCreateRestaurant() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: RestaurantUpsertPayload) => createMyRestaurant(payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant'] });
    },
  });
}

export function useUpdateRestaurant() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: RestaurantUpsertPayload) => updateMyRestaurant(payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant'] });
    },
  });
}

export function useToggleRestaurantStatus() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (isOpen: boolean) => toggleMyRestaurantStatus(isOpen),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant'] });
    },
  });
}

export function useMyOperatingHours(enabled = true) {
  return useQuery({
    queryKey: ['restaurant', 'hours'],
    queryFn: fetchMyOperatingHours,
    enabled,
    retry: false,
  });
}

export function useUpdateOperatingHours() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (hours: OperatingHourEntry[]) => updateMyOperatingHours(hours),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'hours'] });
    },
  });
}

export function useMyCategories(enabled = true) {
  return useQuery({
    queryKey: ['restaurant', 'categories'],
    queryFn: fetchMyCategories,
    enabled,
    retry: false,
  });
}

export function useCreateCategory() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: CategoryUpsertPayload) => createCategory(payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'summary'] });
    },
  });
}

export function useUpdateCategory() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: CategoryUpsertPayload }) =>
      updateCategory(id, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-items'] });
    },
  });
}

export function useToggleCategoryStatus() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, isActive }: { id: string; isActive: boolean }) =>
      toggleCategoryStatus(id, isActive),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
    },
  });
}

export function useDeleteCategory() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => deleteCategory(id),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'summary'] });
    },
  });
}

export function useMyMenuItems(params: MenuItemQueryParams, enabled = true) {
  return useQuery({
    queryKey: ['restaurant', 'menu-items', params],
    queryFn: () => fetchMyMenuItems(params),
    enabled,
    retry: false,
  });
}

export function useMyMenuItem(itemId: string | undefined) {
  return useQuery({
    queryKey: ['restaurant', 'menu-item', itemId],
    queryFn: () => fetchMyMenuItem(itemId!),
    enabled: Boolean(itemId),
    retry: false,
  });
}

export function useCreateMenuItem() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: MenuItemUpsertPayload) => createMenuItem(payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-items'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'summary'] });
    },
  });
}

export function useUpdateMenuItem() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: MenuItemUpsertPayload }) =>
      updateMenuItem(id, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-items'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-item'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'summary'] });
    },
  });
}

export function useToggleMenuItemAvailability() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, isAvailable }: { id: string; isAvailable: boolean }) =>
      toggleMenuItemAvailability(id, isAvailable),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-items'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'summary'] });
    },
  });
}

export function useToggleMenuItemFeatured() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, isFeatured }: { id: string; isFeatured: boolean }) =>
      toggleMenuItemFeatured(id, isFeatured),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-items'] });
    },
  });
}

export function useDeleteMenuItem() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (id: string) => deleteMenuItem(id),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['restaurant', 'menu-items'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'categories'] });
      void qc.invalidateQueries({ queryKey: ['restaurant', 'summary'] });
    },
  });
}

export function usePublicRestaurants(params?: {
  page?: number;
  size?: number;
  search?: string;
  cuisine?: string;
}) {
  return useQuery({
    queryKey: ['public', 'restaurants', params],
    queryFn: () => fetchPublicRestaurants(params),
    retry: 1,
    staleTime: 30_000,
  });
}

export function useAdminRestaurants(params?: {
  page?: number;
  size?: number;
  approvalStatus?: ApprovalStatus | '';
  city?: string;
  search?: string;
}) {
  return useQuery({
    queryKey: ['admin', 'restaurants', params],
    queryFn: () => fetchAdminRestaurants(params),
  });
}

export function useAdminRestaurantDetail(id: string | undefined) {
  return useQuery({
    queryKey: ['admin', 'restaurant', id],
    queryFn: () => fetchAdminRestaurantDetail(id!),
    enabled: Boolean(id),
  });
}

export function useAdminApprovalMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      approvalStatus,
      notes,
    }: {
      id: string;
      approvalStatus: ApprovalStatus;
      notes?: string;
    }) => updateAdminRestaurantApproval(id, approvalStatus, notes),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['admin', 'restaurants'] });
      void qc.invalidateQueries({ queryKey: ['admin', 'restaurant'] });
    },
  });
}

export function useAdminActiveMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      isActive,
      reason,
    }: {
      id: string;
      isActive: boolean;
      reason?: string;
    }) => updateAdminRestaurantActive(id, isActive, reason),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['admin', 'restaurants'] });
      void qc.invalidateQueries({ queryKey: ['admin', 'restaurant'] });
    },
  });
}
