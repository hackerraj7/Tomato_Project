import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import * as Dialog from '@radix-ui/react-dialog';
import {
  AlertTriangle,
  ArrowLeft,
  Clock,
  Loader2,
  MapPin,
  Navigation,
  Store,
  X,
  XCircle,
} from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { PaymentPanel } from '@/components/customer/PaymentPanel';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import { OrderTimeline } from '@/components/order/OrderTimeline';
import { useCancelOrder, useMyOrderDetail, useMyOrderHistory } from '@/hooks/useCustomer';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

export function CustomerOrderDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { data: order, isLoading, isError, refetch } = useMyOrderDetail(id);
  const { data: history = [] } = useMyOrderHistory(id);
  const cancelMutation = useCancelOrder();
  const addToast = useUiStore((s) => s.addToast);

  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState('');

  const handleConfirmCancel = async () => {
    if (!order) return;
    try {
      await cancelMutation.mutateAsync({ id: order.id, reason: cancelReason });
      setCancelOpen(false);
      setCancelReason('');
      addToast({
        variant: 'info',
        title: 'Order cancelled',
        description:
          order.paymentStatus === 'SUCCEEDED' || order.paymentStatus === 'PAID'
            ? 'Your cancellation is recorded. A refund has been flagged for review.'
            : 'Your order has been cancelled.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to cancel order',
        description: apiErr.message || 'This order can no longer be cancelled.',
      });
    }
  };

  if (isLoading) return <Skeleton className="h-96 w-full rounded-2xl" />;
  if (isError || !order) {
    return (
      <ErrorState
        title="Order not found"
        message="Unable to load this order. Make sure you are signed into the account that placed it."
        onRetry={() => void refetch()}
      />
    );
  }

  const canCancel = order.status === 'PLACED';
  const isCancelled = order.status === 'CANCELLED' || order.status === 'REJECTED';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Button variant="ghost" size="icon" asChild aria-label="Back to order history">
            <Link to="/customer/orders">
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            </Link>
          </Button>
          <div>
            <h1 className="text-xl font-bold tracking-tight text-charcoal">
              Order {order.orderNumber}
            </h1>
            <p className="text-xs text-muted-foreground">
              Placed on {new Date(order.createdAt).toLocaleString()}
            </p>
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <OrderStatusBadge status={order.status} />
          <Badge
            variant={
              order.paymentStatus === 'SUCCEEDED' || order.paymentStatus === 'PAID'
                ? 'success'
                : order.paymentStatus === 'FAILED'
                  ? 'destructive'
                  : 'warning'
            }
          >
            <Clock className="h-3 w-3" aria-hidden="true" />
            Payment: {order.paymentStatus}
          </Badge>
          {!isCancelled && order.status !== 'DELIVERED' && (
            <Button size="sm" asChild>
              <Link to={`/customer/orders/${order.id}/track`}>
                <Navigation className="h-3.5 w-3.5" aria-hidden="true" />
                Track live
              </Link>
            </Button>
          )}
          {canCancel && (
            <Button
              variant="outline"
              size="sm"
              className="border-destructive/40 text-destructive hover:bg-red-50"
              onClick={() => setCancelOpen(true)}
            >
              <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
              Cancel order
            </Button>
          )}
        </div>
      </div>

      {/* Cancellation / Refund Status Notice */}
      {isCancelled && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-destructive/30 bg-red-50 p-4 text-sm text-destructive"
        >
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
          <div className="space-y-1">
            <p className="font-semibold">
              {order.cancelledByRole === 'RESTAURANT'
                ? 'Order rejected by restaurant'
                : 'Order cancelled'}
            </p>
            {order.cancellationReason && (
              <p className="text-xs">Reason: {order.cancellationReason}</p>
            )}
            {order.cancelledAt && (
              <p className="text-xs text-destructive/80">
                Cancelled at {new Date(order.cancelledAt).toLocaleString()}
              </p>
            )}
            {order.refundRequired && (
              <p className="mt-1 rounded-md border border-warning/40 bg-warning-soft px-2.5 py-1.5 text-xs font-medium text-charcoal">
                Refund required: Payment was already captured. A refund will be processed separately
                once confirmed by the payment provider.
              </p>
            )}
          </div>
        </div>
      )}

      {/* Lifecycle Timeline & History */}
      <Card>
        <CardHeader>
          <CardTitle>Order Progress &amp; Timeline</CardTitle>
        </CardHeader>
        <CardContent>
          <OrderTimeline currentStatus={order.status} history={history} />
        </CardContent>
      </Card>

      {!isCancelled && <PaymentPanel orderId={order.id} />}

      <div className="grid gap-6 lg:grid-cols-[1.4fr_0.9fr]">
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <Store className="h-4 w-4 text-brand-text" aria-hidden="true" />
              {order.restaurantName}
            </CardTitle>
          </CardHeader>
          <CardContent className="divide-y divide-border p-0">
            {order.items.map((item) => (
              <div key={item.id} className="flex items-center justify-between gap-4 px-5 py-3.5 text-sm">
                <div className="min-w-0">
                  <p className="truncate font-semibold text-charcoal">{item.itemName}</p>
                  <p className="text-xs text-muted-foreground tabular-nums">
                    Qty {item.quantity} × ₹{Number(item.unitPrice).toFixed(2)} (snapshot)
                  </p>
                </div>
                <span className="font-bold tabular-nums text-charcoal">
                  ₹{Number(item.subtotal).toFixed(2)}
                </span>
              </div>
            ))}
          </CardContent>
        </Card>

        <div className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Order Totals</CardTitle>
            </CardHeader>
            <CardContent className="space-y-2 text-sm">
              <div className="flex justify-between">
                <span className="text-muted-foreground">Subtotal</span>
                <span className="tabular-nums">₹{Number(order.subtotal).toFixed(2)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Delivery fee</span>
                <span className="tabular-nums">₹{Number(order.deliveryFee).toFixed(2)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Tax</span>
                <span className="tabular-nums">₹{Number(order.taxAmount).toFixed(2)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Discount</span>
                <span className="tabular-nums">₹{Number(order.discountAmount).toFixed(2)}</span>
              </div>
              <div className="flex justify-between border-t border-border pt-3 text-base font-bold text-charcoal">
                <span>Total</span>
                <span className="tabular-nums">₹{Number(order.total).toFixed(2)}</span>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle className="flex items-center gap-2 text-sm">
                <MapPin className="h-4 w-4 text-brand-text" aria-hidden="true" />
                Delivery Address
              </CardTitle>
            </CardHeader>
            <CardContent className="space-y-1 text-xs text-muted-foreground">
              <p className="font-semibold text-charcoal">
                {order.deliveryRecipientName} · {order.deliveryPhone}
              </p>
              <p>{order.deliveryAddressLine}</p>
              {order.specialInstructions && (
                <p className="pt-1 italic">Note: “{order.specialInstructions}”</p>
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      <div className="flex flex-wrap gap-2">
        <Button asChild>
          <Link to="/customer/orders">View order history</Link>
        </Button>
        <Button variant="outline" asChild>
          <Link to="/customer">Order again</Link>
        </Button>
      </div>

      {/* Cancel Order Confirmation Dialog */}
      <Dialog.Root open={cancelOpen} onOpenChange={setCancelOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40" />
          <Dialog.Content className="fixed left-1/2 top-1/2 z-50 w-[calc(100%-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 rounded-2xl border border-border bg-white p-6 shadow-card">
            <div className="flex items-start justify-between gap-4">
              <div>
                <Dialog.Title className="text-base font-semibold text-charcoal">
                  Cancel order {order.orderNumber}?
                </Dialog.Title>
                <Dialog.Description className="mt-1 text-sm text-muted-foreground">
                  Orders can only be cancelled before the restaurant accepts them.
                  {(order.paymentStatus === 'SUCCEEDED' || order.paymentStatus === 'PAID') &&
                    ' Since you already paid, this order will be flagged as refund required.'}
                </Dialog.Description>
              </div>
              <Dialog.Close asChild>
                <Button variant="ghost" size="icon" aria-label="Close cancel dialog" className="h-8 w-8">
                  <X className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Dialog.Close>
            </div>

            <div className="mt-4 space-y-1.5">
              <label htmlFor="cancel-reason" className="text-xs font-medium text-charcoal">
                Reason (optional)
              </label>
              <textarea
                id="cancel-reason"
                value={cancelReason}
                onChange={(e) => setCancelReason(e.target.value)}
                maxLength={400}
                rows={3}
                placeholder="Changed mind, ordered wrong item..."
                className="w-full rounded-lg border border-border px-3 py-2 text-sm text-charcoal focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              />
            </div>

            <div className="mt-6 flex items-center justify-end gap-2">
              <Button
                variant="outline"
                onClick={() => setCancelOpen(false)}
                disabled={cancelMutation.isPending}
              >
                Keep order
              </Button>
              <Button
                variant="destructive"
                onClick={() => void handleConfirmCancel()}
                disabled={cancelMutation.isPending}
              >
                {cancelMutation.isPending && (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                )}
                Confirm cancellation
              </Button>
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}
