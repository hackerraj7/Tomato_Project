import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  Bike,
  ClipboardList,
  Loader2,
  MapPin,
  Power,
  RefreshCw,
  ShieldAlert,
} from 'lucide-react';
import { Card, CardContent } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { RiderLocationMap } from '@/components/rider/RiderLocationMap';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import {
  useMyRiderOrders,
  useMyRiderProfile,
  useUpdateRiderAvailability,
} from '@/hooks/useRider';
import { useRiderLocationSync } from '@/hooks/useRiderLocationSync';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

export function RiderHomePage() {
  const profileQuery = useMyRiderProfile();
  const availabilityMutation = useUpdateRiderAvailability();
  const addToast = useUiStore((s) => s.addToast);

  const rider = profileQuery.data;
  const isMissingProfile =
    profileQuery.isError &&
    (profileQuery.error as unknown as NormalizedApiError | undefined)?.status === 404;

  const isStoredOnline = rider?.availabilityStatus === 'AVAILABLE';
  const isSuspended = rider?.availabilityStatus === 'SUSPENDED';

  const gps = useRiderLocationSync({
    riderId: rider?.id,
    isOnline: Boolean(isStoredOnline && !isSuspended),
    intervalMs: 5000,
  });

  const ordersQuery = useMyRiderOrders(0, 10, Boolean(rider));

  const handleToggleOnline = async () => {
    if (!rider || isSuspended) return;

    if (isStoredOnline) {
      try {
        await availabilityMutation.mutateAsync({ availabilityStatus: 'OFFLINE' });
        addToast({
          variant: 'info',
          title: 'You are now Offline',
          description: 'Location sharing stopped.',
        });
      } catch (err) {
        const apiErr = err as NormalizedApiError;
        addToast({
          variant: 'error',
          title: 'Could not go offline',
          description: apiErr.message || 'Please try again.',
        });
      }
      return;
    }

    // Require valid GPS permission + fix before going AVAILABLE
    const fix = await gps.requestPermissionFix();
    if (!fix) {
      addToast({
        variant: 'error',
        title: 'Location permission required',
        description: 'Enable GPS location access before going online.',
      });
      return;
    }

    try {
      await availabilityMutation.mutateAsync({
        availabilityStatus: 'AVAILABLE',
        hasLocationPermission: true,
        latitude: fix.latitude,
        longitude: fix.longitude,
        accuracy: fix.accuracy,
      });
      addToast({
        variant: 'success',
        title: 'You are now Online',
        description: 'Sharing live GPS updates every 5 seconds.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Cannot go online',
        description: apiErr.message || 'Please check your rider status and active orders.',
      });
    }
  };

  if (profileQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-36 w-full rounded-2xl" />
        <Skeleton className="h-56 w-full rounded-2xl" />
      </div>
    );
  }

  if (isMissingProfile) {
    return (
      <EmptyState
        icon={Bike}
        title="Set up your rider profile"
        description="Add your vehicle details and carrying capacity before going online or sharing GPS location."
        action={
          <Button asChild>
            <Link to="/rider/profile">
              Complete profile
              <ArrowRight className="h-4 w-4" aria-hidden="true" />
            </Link>
          </Button>
        }
      />
    );
  }

  if (profileQuery.isError || !rider) {
    return (
      <ErrorState
        title="Unable to load rider dashboard"
        message="Check that the backend API is running and try again."
        onRetry={() => void profileQuery.refetch()}
      />
    );
  }

  const displayLat = gps.latestFix?.latitude ?? rider.currentLatitude;
  const displayLng = gps.latestFix?.longitude ?? rider.currentLongitude;
  const displayAccuracy = gps.latestFix?.accuracy ?? rider.currentAccuracyMeters;

  return (
    <div className="space-y-4">
      {isSuspended && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-destructive/30 bg-red-50 p-3.5 text-xs text-destructive"
        >
          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <div>
            <p className="font-semibold">Account Suspended</p>
            <p className="mt-0.5">
              Your rider account is suspended and cannot go online or receive deliveries. Contact
              operations support.
            </p>
          </div>
        </div>
      )}

      {/* Shift & Availability Card */}
      <Card>
        <CardContent className="p-4 space-y-4">
          <div className="flex items-start justify-between gap-3">
            <div>
              <h1 className="text-lg font-bold text-charcoal">Rider Shift</h1>
              <p className="mt-0.5 text-xs text-muted-foreground">
                {rider.vehicleType} · {rider.vehicleRegistrationNumber}
              </p>
            </div>
            <Badge
              variant={
                rider.effectiveAvailabilityStatus === 'AVAILABLE'
                  ? 'success'
                  : rider.effectiveAvailabilityStatus === 'SUSPENDED'
                    ? 'destructive'
                    : rider.effectiveAvailabilityStatus === 'BUSY'
                      ? 'warning'
                      : 'neutral'
              }
            >
              <Power className="h-3 w-3" aria-hidden="true" />
              {rider.effectiveAvailabilityStatus}
            </Badge>
          </div>

          <Button
            type="button"
            variant={isStoredOnline ? 'outline' : 'default'}
            disabled={availabilityMutation.isPending || isSuspended}
            onClick={() => void handleToggleOnline()}
            className="w-full"
          >
            {availabilityMutation.isPending ? (
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
            ) : (
              <Power className="h-4 w-4" aria-hidden="true" />
            )}
            {isStoredOnline ? 'Go Offline' : 'Go Online (requires GPS)'}
          </Button>

          <div className="grid grid-cols-3 gap-2 border-t border-border pt-3 text-xs">
            <div>
              <p className="text-muted-foreground">Active</p>
              <p className="mt-0.5 text-base font-bold tabular-nums text-charcoal">
                {rider.activeOrderCount}
              </p>
            </div>
            <div>
              <p className="text-muted-foreground">Capacity</p>
              <p className="mt-0.5 text-base font-bold tabular-nums text-charcoal">
                {rider.maxOrderCapacity}
              </p>
            </div>
            <div>
              <p className="text-muted-foreground">Verification</p>
              <p className="mt-0.5 text-xs font-semibold text-charcoal">
                {rider.verificationStatus}
              </p>
            </div>
          </div>
        </CardContent>
      </Card>

      {/* GPS Sync Status & Map */}
      <Card>
        <CardContent className="p-4 space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 text-xs font-semibold text-charcoal">
              <MapPin className="h-4 w-4 text-brand-text" aria-hidden="true" />
              Live GPS Location
            </div>
            <div className="flex items-center gap-2">
              <Badge
                variant={
                  gps.syncStatus === 'synced'
                    ? 'success'
                    : gps.syncStatus === 'syncing'
                      ? 'warning'
                      : gps.syncStatus === 'permission_denied' || gps.syncStatus === 'error'
                        ? 'destructive'
                        : gps.syncStatus === 'stale'
                          ? 'warning'
                          : 'neutral'
                }
              >
                {gps.syncStatus === 'synced' && 'Synced'}
                {gps.syncStatus === 'syncing' && 'Syncing...'}
                {gps.syncStatus === 'stale' && 'Stale (>60s)'}
                {gps.syncStatus === 'permission_denied' && 'Permission denied'}
                {gps.syncStatus === 'error' && 'Sync error'}
                {gps.syncStatus === 'idle' && 'Paused'}
              </Badge>
              {isStoredOnline && (
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  aria-label="Sync GPS location now"
                  className="h-7 w-7"
                  onClick={() => void gps.pushFixNow()}
                >
                  <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              )}
            </div>
          </div>

          {gps.lastError && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-lg border border-warning/40 bg-warning-soft px-3 py-2 text-xs text-charcoal"
            >
              <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-warning" aria-hidden="true" />
              <span>{gps.lastError}</span>
            </div>
          )}

          <RiderLocationMap
            latitude={displayLat}
            longitude={displayLng}
            accuracyMeters={displayAccuracy}
          />

          <p className="text-[11px] text-muted-foreground">
            Last server ping:{' '}
            {rider.lastSeenAt
              ? new Date(rider.lastSeenAt).toLocaleString()
              : 'Not received yet'}
            {!rider.dispatchEligible && isStoredOnline && (
              <span className="ml-1 font-medium text-warning">
                (Marked offline for dispatch after 60s without GPS)
              </span>
            )}
          </p>
        </CardContent>
      </Card>

      {/* Assigned Orders */}
      <Card>
        <CardContent className="p-4 space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="flex items-center gap-1.5 text-sm font-semibold text-charcoal">
              <ClipboardList className="h-4 w-4 text-brand-text" aria-hidden="true" />
              Assigned Orders
            </h2>
            <span className="text-xs text-muted-foreground">
              {ordersQuery.data?.totalElements ?? 0} total
            </span>
          </div>

          {ordersQuery.isLoading ? (
            <Skeleton className="h-20 w-full rounded-xl" />
          ) : !ordersQuery.data || ordersQuery.data.content.length === 0 ? (
            <p className="rounded-lg border border-dashed border-border bg-muted/20 px-3 py-5 text-center text-xs text-muted-foreground">
              No assigned orders yet. New offers appear automatically when nearby orders are ready.
            </p>
          ) : (
            <ul className="divide-y divide-border text-xs">
              {ordersQuery.data.content.map((order) => (
                <li key={order.id} className="flex items-center justify-between gap-2 py-2.5">
                  <div>
                    <p className="font-mono font-semibold text-charcoal">{order.orderNumber}</p>
                    <p className="text-muted-foreground">
                      {order.restaurantName} · {order.itemCount} item(s)
                    </p>
                  </div>
                  <OrderStatusBadge status={order.status} />
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
