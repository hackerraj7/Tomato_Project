import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  BellRing,
  CheckCircle2,
  Clock,
  Loader2,
  MapPin,
  RefreshCw,
  Store,
  XCircle,
} from 'lucide-react';
import { Card, CardContent } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { useMyRiderProfile } from '@/hooks/useRider';
import {
  useAcceptRiderOffer,
  useDeclineRiderOffer,
  useRiderOffers,
} from '@/hooks/useDispatch';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

function formatDistance(meters: number): string {
  if (meters >= 1000) return `${(meters / 1000).toFixed(1)} km`;
  return `${Math.round(meters)} m`;
}

export function RiderOffersPage() {
  const profileQuery = useMyRiderProfile();
  const rider = profileQuery.data;
  const offersQuery = useRiderOffers(rider?.id);
  const acceptMutation = useAcceptRiderOffer(rider?.id);
  const declineMutation = useDeclineRiderOffer(rider?.id);
  const addToast = useUiStore((s) => s.addToast);

  const [nowMs, setNowMs] = useState(() => Date.now());
  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, []);

  const busy = acceptMutation.isPending || declineMutation.isPending;

  const handleAccept = async (offerId: string) => {
    try {
      await acceptMutation.mutateAsync(offerId);
      addToast({
        variant: 'success',
        title: 'Offer accepted',
        description: 'Order is now assigned to you. Proceed to the restaurant for pickup.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Offer unavailable',
        description: apiErr.message || 'This offer expired or was already assigned.',
      });
      void offersQuery.refetch();
    }
  };

  const handleDecline = async (offerId: string) => {
    try {
      await declineMutation.mutateAsync(offerId);
      addToast({
        variant: 'info',
        title: 'Offer declined',
        description: 'Looking for the next nearby eligible rider.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to decline offer',
        description: apiErr.message || 'Offer may have already expired.',
      });
      void offersQuery.refetch();
    }
  };

  if (profileQuery.isLoading) {
    return <Skeleton className="h-48 w-full rounded-2xl" />;
  }

  if (!rider) {
    return (
      <EmptyState
        icon={BellRing}
        title="Complete your profile first"
        description="Set up your vehicle details and go online to receive live delivery offers."
        action={
          <Button asChild>
            <Link to="/rider/profile">Go to profile</Link>
          </Button>
        }
      />
    );
  }

  const offers = offersQuery.data?.offers ?? [];

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div>
          <h1 className="text-lg font-bold text-charcoal">Delivery Offers</h1>
          <p className="text-xs text-muted-foreground">
            30-second atomic dispatch offers for your active zone.
          </p>
        </div>
        <Button
          variant="outline"
          size="icon"
          aria-label="Refresh offers"
          className="h-8 w-8"
          onClick={() => void offersQuery.refetch()}
          disabled={offersQuery.isFetching}
        >
          <RefreshCw
            className={`h-3.5 w-3.5 ${offersQuery.isFetching ? 'animate-spin' : ''}`}
            aria-hidden="true"
          />
        </Button>
      </div>

      {offersQuery.isLoading ? (
        <Skeleton className="h-40 w-full rounded-2xl" />
      ) : offersQuery.isError ? (
        <ErrorState
          title="Unable to load delivery offers"
          message="Check your connection and retry."
          onRetry={() => void offersQuery.refetch()}
        />
      ) : offers.length === 0 ? (
        <EmptyState
          icon={BellRing}
          title="No active offers"
          description={
            rider.availabilityStatus === 'AVAILABLE'
              ? 'You are online and eligible. New READY order offers will appear here automatically.'
              : 'Go online from the Rider Shift screen to receive delivery offers.'
          }
          action={
            <Button variant="outline" size="sm" asChild>
              <Link to="/rider">Open Rider Shift</Link>
            </Button>
          }
        />
      ) : (
        <div className="space-y-3">
          {offers.map((offer) => {
            const remaining = Math.max(
              0,
              Math.ceil((new Date(offer.expires_at).getTime() - nowMs) / 1000),
            );
            const expired = remaining <= 0;

            return (
              <Card key={offer.offer_id} className={expired ? 'opacity-70' : 'border-brand/40'}>
                <CardContent className="p-4 space-y-3">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="flex items-center gap-1.5 text-sm font-bold text-charcoal">
                        <Store className="h-4 w-4 text-brand-text" aria-hidden="true" />
                        {offer.restaurant_name || 'Restaurant pickup'}
                      </p>
                      <p className="mt-0.5 font-mono text-xs text-muted-foreground">
                        Order {offer.order_number || offer.order_id.slice(0, 8)}
                      </p>
                    </div>
                    <Badge variant={expired ? 'destructive' : remaining <= 10 ? 'warning' : 'success'}>
                      <Clock className="h-3 w-3" aria-hidden="true" />
                      {expired ? 'Expired' : `${remaining}s left`}
                    </Badge>
                  </div>

                  <div className="flex items-center gap-2 text-xs text-muted-foreground">
                    <MapPin className="h-3.5 w-3.5 text-brand-text" aria-hidden="true" />
                    <span>{formatDistance(offer.distance_meters)} from your position</span>
                  </div>

                  <div className="grid grid-cols-2 gap-2 pt-1">
                    <Button
                      size="sm"
                      disabled={busy || expired}
                      onClick={() => void handleAccept(offer.offer_id)}
                    >
                      {acceptMutation.isPending ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                      ) : (
                        <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                      )}
                      Accept
                    </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={busy || expired}
                      onClick={() => void handleDecline(offer.offer_id)}
                    >
                      <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                      Decline
                    </Button>
                  </div>
                </CardContent>
              </Card>
            );
          })}
        </div>
      )}
    </div>
  );
}
