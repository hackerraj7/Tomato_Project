import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  acceptRiderOffer,
  declineRiderOffer,
  fetchRestaurantOrderDispatch,
  fetchRiderOffers,
} from '@/services/dispatch.service';

export function useRiderOffers(riderId: string | undefined) {
  return useQuery({
    queryKey: ['rider', 'offers', riderId],
    queryFn: () => fetchRiderOffers(riderId!),
    enabled: Boolean(riderId),
    refetchInterval: 4000,
  });
}

export function useAcceptRiderOffer(riderId: string | undefined) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (offerId: string) => acceptRiderOffer(riderId!, offerId),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['rider', 'offers', riderId] });
      void qc.invalidateQueries({ queryKey: ['rider', 'orders'] });
      void qc.invalidateQueries({ queryKey: ['rider', 'me'] });
    },
  });
}

export function useDeclineRiderOffer(riderId: string | undefined) {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (offerId: string) => declineRiderOffer(riderId!, offerId),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['rider', 'offers', riderId] });
    },
  });
}

export function useRestaurantOrderDispatch(orderId: string | undefined, enabled: boolean) {
  return useQuery({
    queryKey: ['restaurant', 'order-dispatch', orderId],
    queryFn: () => fetchRestaurantOrderDispatch(orderId!),
    enabled: Boolean(orderId) && enabled,
    refetchInterval: 5000,
  });
}
