import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  addCartItem,
  cancelMyOrder,
  clearMyCart,
  createAddress,
  createOrder,
  deleteAddress,
  fetchDiscoverRestaurants,
  fetchMyAddresses,
  fetchMyCart,
  fetchMyOrderDetail,
  fetchMyOrderHistory,
  fetchMyOrders,
  fetchPublicMenuById,
  fetchPublicRestaurantDetail,
  fetchPublicRestaurantHours,
  removeCartItem,
  setDefaultAddress,
  updateAddress,
  updateCartItemQty,
} from '@/services/customer.service';
import type { AddressUpsertPayload } from '@/types/customer';
import { useAuthStore } from '@/stores/auth.store';

export function useDiscoverRestaurants(params: {
  page?: number;
  size?: number;
  search?: string;
  cuisine?: string;
  city?: string;
  openOnly?: boolean;
  sort?: string;
}) {
  return useQuery({
    queryKey: ['discover', 'restaurants', params],
    queryFn: () => fetchDiscoverRestaurants(params),
    staleTime: 20_000,
  });
}

export function usePublicRestaurantDetail(id: string | undefined) {
  return useQuery({
    queryKey: ['public', 'restaurant', id],
    queryFn: () => fetchPublicRestaurantDetail(id!),
    enabled: Boolean(id),
    retry: false,
  });
}

export function usePublicRestaurantHours(id: string | undefined) {
  return useQuery({
    queryKey: ['public', 'restaurant-hours', id],
    queryFn: () => fetchPublicRestaurantHours(id!),
    enabled: Boolean(id),
    retry: false,
  });
}

export function usePublicMenu(id: string | undefined) {
  return useQuery({
    queryKey: ['public', 'menu', id],
    queryFn: () => fetchPublicMenuById(id!),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useMyCart() {
  const user = useAuthStore((s) => s.user);
  return useQuery({
    queryKey: ['customer', 'cart'],
    queryFn: fetchMyCart,
    enabled: user?.role === 'CUSTOMER',
    retry: false,
  });
}

export function useAddCartItem() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: { menuItemId: string; quantity: number; replaceCart?: boolean }) =>
      addCartItem(payload),
    onSuccess: (data) => {
      qc.setQueryData(['customer', 'cart'], data);
    },
  });
}

export function useUpdateCartItem() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ itemId, quantity }: { itemId: string; quantity: number }) =>
      updateCartItemQty(itemId, quantity),
    onSuccess: (data) => {
      qc.setQueryData(['customer', 'cart'], data);
    },
  });
}

export function useRemoveCartItem() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: removeCartItem,
    onSuccess: (data) => {
      qc.setQueryData(['customer', 'cart'], data);
    },
  });
}

export function useClearCart() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: clearMyCart,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['customer', 'cart'] });
    },
  });
}

export function useMyAddresses() {
  const user = useAuthStore((s) => s.user);
  return useQuery({
    queryKey: ['customer', 'addresses'],
    queryFn: fetchMyAddresses,
    enabled: user?.role === 'CUSTOMER',
  });
}

export function useCreateAddress() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: AddressUpsertPayload) => createAddress(payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['customer', 'addresses'] });
    },
  });
}

export function useUpdateAddress() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, payload }: { id: string; payload: AddressUpsertPayload }) =>
      updateAddress(id, payload),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['customer', 'addresses'] });
    },
  });
}

export function useSetDefaultAddress() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: setDefaultAddress,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['customer', 'addresses'] });
    },
  });
}

export function useDeleteAddress() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: deleteAddress,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['customer', 'addresses'] });
    },
  });
}

export function useCreateOrder() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({
      payload,
      idempotencyKey,
    }: {
      payload: { deliveryAddressId: string; specialInstructions?: string };
      idempotencyKey: string;
    }) => createOrder(payload, idempotencyKey),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['customer', 'cart'] });
      void qc.invalidateQueries({ queryKey: ['customer', 'orders'] });
    },
  });
}

export function useMyOrders(page = 0, size = 10) {
  return useQuery({
    queryKey: ['customer', 'orders', page, size],
    queryFn: () => fetchMyOrders(page, size),
  });
}

export function useMyOrderDetail(id: string | undefined) {
  return useQuery({
    queryKey: ['customer', 'order', id],
    queryFn: () => fetchMyOrderDetail(id!),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useMyOrderHistory(id: string | undefined) {
  return useQuery({
    queryKey: ['customer', 'order-history', id],
    queryFn: () => fetchMyOrderHistory(id!),
    enabled: Boolean(id),
    retry: false,
  });
}

export function useCancelOrder() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: ({ id, reason }: { id: string; reason?: string }) => cancelMyOrder(id, reason),
    onSuccess: (order) => {
      qc.setQueryData(['customer', 'order', order.id], order);
      void qc.invalidateQueries({ queryKey: ['customer', 'order-history', order.id] });
      void qc.invalidateQueries({ queryKey: ['customer', 'orders'] });
      void qc.invalidateQueries({ queryKey: ['payment', 'order', order.id] });
    },
  });
}
