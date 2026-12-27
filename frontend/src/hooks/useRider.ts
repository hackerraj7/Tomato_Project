import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  createMyRiderProfile,
  fetchMyRiderOrders,
  fetchMyRiderProfile,
  updateMyRiderAvailability,
  updateMyRiderProfile,
} from '@/services/rider.service';
import type { RiderAvailabilityPayload, RiderProfilePayload } from '@/types/rider';

export function useMyRiderProfile() {
  return useQuery({
    queryKey: ['rider', 'me'],
    queryFn: fetchMyRiderProfile,
    retry: false,
  });
}

export function useMyRiderOrders(page = 0, size = 20, enabled = true) {
  return useQuery({
    queryKey: ['rider', 'orders', page, size],
    queryFn: () => fetchMyRiderOrders(page, size),
    enabled,
  });
}

export function useCreateRiderProfile() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: RiderProfilePayload) => createMyRiderProfile(payload),
    onSuccess: (rider) => {
      qc.setQueryData(['rider', 'me'], rider);
    },
  });
}

export function useUpdateRiderProfile() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: RiderProfilePayload) => updateMyRiderProfile(payload),
    onSuccess: (rider) => {
      qc.setQueryData(['rider', 'me'], rider);
    },
  });
}

export function useUpdateRiderAvailability() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: RiderAvailabilityPayload) => updateMyRiderAvailability(payload),
    onSuccess: (rider) => {
      qc.setQueryData(['rider', 'me'], rider);
    },
  });
}
