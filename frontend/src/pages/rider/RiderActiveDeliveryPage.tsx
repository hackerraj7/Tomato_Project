import { Link } from 'react-router-dom';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  CheckCircle2,
  Loader2,
  MapPin,
  Navigation,
  PackageCheck,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import { TrackingMap } from '@/components/tracking/TrackingMap';
import { useMyRiderOrders, useMyRiderProfile } from '@/hooks/useRider';
import { useOrderTrackingStream } from '@/hooks/useOrderTrackingStream';
import { confirmRiderDelivery, confirmRiderPickup } from '@/services/tracking.service';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

export function RiderActiveDeliveryPage() {
  const qc = useQueryClient();
  const addToast = useUiStore((s) => s.addToast);
  const profileQuery = useMyRiderProfile();
  const ordersQuery = useMyRiderOrders(0, 10, Boolean(profileQuery.data));

  const activeOrder = ordersQuery.data?.content.find(
    (o) => o.status === 'READY' || o.status === 'PICKED_UP' || o.status === 'OUT_FOR_DELIVERY',
  );

  const tracking = useOrderTrackingStream(activeOrder?.id);

  const pickupMutation = useMutation({
    mutationFn: (orderId: string) => confirmRiderPickup(orderId),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['rider', 'orders'] });
      void tracking.refreshSnapshot();
      addToast({ variant: 'success', title: 'Pickup confirmed', description: 'Order moved to PICKED_UP.' });
    },
    onError: (err) => {
      const apiErr = err as unknown as NormalizedApiError;
      addToast({ variant: 'error', title: 'Cannot confirm pickup', description: apiErr.message });
    },
  });

  const deliverMutation = useMutation({
    mutationFn: (orderId: string) => confirmRiderDelivery(orderId),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['rider', 'orders'] });
      void qc.invalidateQueries({ queryKey: ['rider', 'me'] });
      void tracking.refreshSnapshot();
      addToast({ variant: 'success', title: 'Delivery completed', description: 'Order moved to DELIVERED.' });
    },
    onError: (err) => {
      const apiErr = err as unknown as NormalizedApiError;
      addToast({ variant: 'error', title: 'Cannot complete delivery', description: apiErr.message });
    },
  });

  if (profileQuery.isLoading || ordersQuery.isLoading) {
    return <Skeleton className="h-64 w-full rounded-2xl" />;
  }

  if (!activeOrder) {
    return (
      <div className="space-y-4">
        <div>
          <h1 className="text-lg font-bold text-charcoal">Active Delivery</h1>
          <p className="text-xs text-muted-foreground">
            Pickup confirmation, delivery destination map, and drop-off completion.
          </p>
        </div>

        <EmptyState
          icon={Navigation}
          title="No active delivery"
          description="Accept an offer to view pickup details, customer destination, and confirm pickup/delivery."
          action={
            <Button variant="outline" size="sm" asChild>
              <Link to="/rider/offers">Check delivery offers</Link>
            </Button>
          }
        />
      </div>
    );
  }

  const snap = tracking.snapshot;
  const currentStatus = snap?.status ?? activeOrder.status;
  const busy = pickupMutation.isPending || deliverMutation.isPending;

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h1 className="text-lg font-bold text-charcoal">Active Delivery</h1>
          <p className="font-mono text-xs text-muted-foreground">{activeOrder.orderNumber}</p>
        </div>
        <OrderStatusBadge status={currentStatus} />
      </div>

      <Card>
        <CardHeader className="p-4 pb-2">
          <CardTitle className="text-sm">{activeOrder.restaurantName}</CardTitle>
          <CardDescription className="flex items-start gap-1.5 text-xs">
            <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-brand-text" aria-hidden="true" />
            <span>{snap?.delivery.addressLine ?? 'Loading delivery destination...'}</span>
          </CardDescription>
        </CardHeader>
        <CardContent className="p-4 pt-2 space-y-3">
          {snap && (
            <TrackingMap
              restaurant={snap.restaurant}
              delivery={snap.delivery}
              assignedRider={snap.assignedRider}
            />
          )}

          {currentStatus === 'READY' && (
            <Button
              disabled={busy}
              onClick={() => pickupMutation.mutate(activeOrder.id)}
              className="w-full"
            >
              {pickupMutation.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              ) : (
                <PackageCheck className="h-4 w-4" aria-hidden="true" />
              )}
              Confirm Pickup (READY → PICKED_UP)
            </Button>
          )}

          {(currentStatus === 'PICKED_UP' || currentStatus === 'OUT_FOR_DELIVERY') && (
            <Button
              disabled={busy}
              onClick={() => deliverMutation.mutate(activeOrder.id)}
              className="w-full"
            >
              {deliverMutation.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              ) : (
                <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
              )}
              Confirm Delivery (PICKED_UP → DELIVERED)
            </Button>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
