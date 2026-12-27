import { Link, useParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  Bike,
  CheckCircle2,
  Clock,
  Navigation,
  RefreshCw,
  Wifi,
  WifiOff,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import { TrackingMap } from '@/components/tracking/TrackingMap';
import { useOrderTrackingStream } from '@/hooks/useOrderTrackingStream';
import type { OrderStatus } from '@/types/customer';

function statusNarrative(status: OrderStatus, hasRider: boolean, hasFreshGps: boolean): string {
  switch (status) {
    case 'PLACED':
      return 'Order placed and awaiting restaurant acceptance.';
    case 'ACCEPTED':
      return 'Restaurant accepted your order and will begin preparation shortly.';
    case 'PREPARING':
      return 'The kitchen is preparing your food.';
    case 'READY':
      return hasRider
        ? 'Order is ready and your assigned rider is heading to the restaurant.'
        : 'Order is ready and waiting for rider assignment.';
    case 'PICKED_UP':
    case 'OUT_FOR_DELIVERY':
      return hasFreshGps
        ? 'Rider has picked up your order and is approaching your destination.'
        : 'Rider has picked up your order. Live GPS is temporarily unavailable.';
    case 'DELIVERED':
      return 'Order delivered. Enjoy your meal!';
    case 'CANCELLED':
    case 'REJECTED':
      return 'This order was cancelled. Live tracking has ended.';
    default:
      return 'Tracking your order.';
  }
}

export function CustomerOrderTrackingPage() {
  const { id } = useParams<{ id: string }>();
  const { snapshot, connectionState, errorMessage, refreshSnapshot } = useOrderTrackingStream(id);

  if (connectionState === 'unauthorized') {
    return (
      <ErrorState
        title="Tracking unavailable"
        message={errorMessage || 'You are not authorized to view live tracking for this order.'}
      />
    );
  }

  if (!snapshot && (connectionState === 'connecting' || connectionState === 'reconnecting')) {
    return <Skeleton className="h-96 w-full rounded-2xl" />;
  }

  if (!snapshot) {
    return (
      <ErrorState
        title="Unable to connect to live tracking"
        message={errorMessage || 'Please check your connection and try again.'}
        onRetry={() => void refreshSnapshot()}
      />
    );
  }

  const riderFresh = Boolean(snapshot.assignedRider?.location?.fresh);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Button variant="ghost" size="icon" asChild aria-label="Back to order details">
            <Link to={`/customer/orders/${snapshot.orderId}`}>
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            </Link>
          </Button>
          <div>
            <h1 className="text-xl font-bold tracking-tight text-charcoal">
              Live Tracking · {snapshot.orderNumber}
            </h1>
            <p className="text-xs text-muted-foreground">
              {statusNarrative(snapshot.status, Boolean(snapshot.assignedRider), riderFresh)}
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <OrderStatusBadge status={snapshot.status} />
          <Badge
            variant={
              connectionState === 'connected'
                ? 'success'
                : connectionState === 'reconnecting' || connectionState === 'connecting'
                  ? 'warning'
                  : connectionState === 'ended'
                    ? 'neutral'
                    : 'destructive'
            }
          >
            {connectionState === 'connected' ? (
              <Wifi className="h-3 w-3" aria-hidden="true" />
            ) : (
              <WifiOff className="h-3 w-3" aria-hidden="true" />
            )}
            {connectionState === 'connected' && 'Live'}
            {connectionState === 'connecting' && 'Connecting'}
            {connectionState === 'reconnecting' && 'Reconnecting'}
            {connectionState === 'ended' && 'Tracking ended'}
            {connectionState === 'error' && 'Disconnected'}
          </Badge>
          <Button
            variant="outline"
            size="icon"
            aria-label="Refresh tracking snapshot"
            className="h-8 w-8"
            onClick={() => void refreshSnapshot()}
          >
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          </Button>
        </div>
      </div>

      {/* ETA Card */}
      <Card>
        <CardHeader className="pb-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <CardTitle className="flex items-center gap-2 text-base">
                <Clock className="h-4 w-4 text-brand-text" aria-hidden="true" />
                Estimated Arrival Time
              </CardTitle>
              <CardDescription>{snapshot.eta.disclaimer}</CardDescription>
            </div>
            {snapshot.eta.available && snapshot.eta.estimatedDurationMinutes !== null ? (
              <div className="text-right">
                <p className="text-2xl font-bold tabular-nums text-charcoal">
                  ~{snapshot.eta.estimatedDurationMinutes} min
                </p>
                {snapshot.eta.estimatedArrivalAt && (
                  <p className="text-xs text-muted-foreground">
                    Around {new Date(snapshot.eta.estimatedArrivalAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}
                  </p>
                )}
              </div>
            ) : (
              <Badge variant="neutral">ETA unavailable</Badge>
            )}
          </div>
        </CardHeader>
        <CardContent className="pt-0 text-xs text-muted-foreground">
          {snapshot.eta.available ? (
            <p>
              Approx. route distance:{' '}
              {snapshot.eta.distanceMeters
                ? `${(snapshot.eta.distanceMeters / 1000).toFixed(1)} km`
                : '—'}{' '}
              ({snapshot.eta.distanceBasis}) · Updated{' '}
              {new Date(snapshot.eta.calculatedAt).toLocaleTimeString()}
            </p>
          ) : (
            <p className="flex items-center gap-1.5 text-warning">
              <AlertTriangle className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              {snapshot.eta.reason || 'Waiting for location data to calculate ETA.'}
            </p>
          )}
        </CardContent>
      </Card>

      {/* OpenStreetMap Live View */}
      <TrackingMap
        restaurant={snapshot.restaurant}
        delivery={snapshot.delivery}
        assignedRider={snapshot.assignedRider}
      />

      {/* Assigned Rider Card (strictly hidden before assignment) */}
      {snapshot.assignedRider ? (
        <Card>
          <CardContent className="flex flex-wrap items-center justify-between gap-3 p-4">
            <div className="flex items-center gap-3">
              <span className="flex h-10 w-10 items-center justify-center rounded-full bg-brand-soft text-brand-text">
                <Bike className="h-5 w-5" aria-hidden="true" />
              </span>
              <div>
                <p className="text-sm font-bold text-charcoal">{snapshot.assignedRider.name}</p>
                <p className="text-xs text-muted-foreground">
                  {snapshot.assignedRider.vehicleType} ·{' '}
                  {snapshot.assignedRider.vehicleRegistrationNumber}
                </p>
              </div>
            </div>
            <div className="text-right text-xs text-muted-foreground">
              {riderFresh && snapshot.assignedRider.location?.recordedAt ? (
                <p className="flex items-center gap-1 font-medium text-success">
                  <Navigation className="h-3.5 w-3.5" aria-hidden="true" />
                  Updated {new Date(snapshot.assignedRider.location.recordedAt).toLocaleTimeString()}
                </p>
              ) : (
                <p className="text-warning">Rider location temporarily unavailable</p>
              )}
            </div>
          </CardContent>
        </Card>
      ) : snapshot.trackingActive ? (
        <Card>
          <CardContent className="flex items-center gap-2.5 p-4 text-xs text-muted-foreground">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-muted-foreground" aria-hidden="true" />
            Rider location will appear here once a delivery partner is assigned.
          </CardContent>
        </Card>
      ) : null}
    </div>
  );
}
