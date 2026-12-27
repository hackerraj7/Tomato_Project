import { useState } from 'react';
import * as Dialog from '@radix-ui/react-dialog';
import {
  CheckCircle2,
  ChefHat,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  Loader2,
  PackageCheck,
  RefreshCw,
  X,
  XCircle,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import { OrderTimeline } from '@/components/order/OrderTimeline';
import {
  useAcceptRestaurantOrder,
  useRejectRestaurantOrder,
  useRestaurantOrderDetail,
  useRestaurantOrderHistory,
  useRestaurantOrders,
  useUpdateRestaurantOrderStatus,
} from '@/hooks/useRestaurantOrders';
import { useRestaurantOrderDispatch } from '@/hooks/useDispatch';
import { useUiStore } from '@/stores/ui.store';
import type { OrderStatus } from '@/types/customer';
import type { NormalizedApiError } from '@/lib/api-client';

type FilterTab = {
  id: string;
  label: string;
  statuses?: OrderStatus[];
};

const FILTER_TABS: FilterTab[] = [
  { id: 'all', label: 'All' },
  { id: 'incoming', label: 'Incoming', statuses: ['PLACED'] },
  { id: 'accepted', label: 'Accepted', statuses: ['ACCEPTED'] },
  { id: 'preparing', label: 'Preparing', statuses: ['PREPARING'] },
  { id: 'ready', label: 'Ready', statuses: ['READY'] },
  { id: 'history', label: 'History', statuses: ['PICKED_UP', 'DELIVERED', 'CANCELLED', 'REJECTED'] },
];

export function RestaurantOrdersPage() {
  const [activeTab, setActiveTab] = useState<string>('all');
  const [page, setPage] = useState(0);
  const [selectedOrderId, setSelectedOrderId] = useState<string | undefined>(undefined);
  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState('');
  const [rejectError, setRejectError] = useState<string | null>(null);

  const addToast = useUiStore((s) => s.addToast);
  const currentTab = FILTER_TABS.find((t) => t.id === activeTab) ?? FILTER_TABS[0]!;

  const ordersQuery = useRestaurantOrders({
    status: currentTab.statuses,
    page,
    size: 20,
  });

  const list = ordersQuery.data?.content ?? [];
  const effectiveSelectedId =
    selectedOrderId && list.some((o) => o.id === selectedOrderId)
      ? selectedOrderId
      : list[0]?.id;

  const detailQuery = useRestaurantOrderDetail(effectiveSelectedId);
  const historyQuery = useRestaurantOrderHistory(effectiveSelectedId);
  const dispatchQuery = useRestaurantOrderDispatch(
    effectiveSelectedId,
    detailQuery.data?.status === 'READY' || detailQuery.data?.status === 'PICKED_UP',
  );

  const acceptMutation = useAcceptRestaurantOrder();
  const rejectMutation = useRejectRestaurantOrder();
  const statusMutation = useUpdateRestaurantOrderStatus();

  const busy = acceptMutation.isPending || rejectMutation.isPending || statusMutation.isPending;

  const handleAccept = async (orderId: string) => {
    try {
      await acceptMutation.mutateAsync(orderId);
      addToast({ variant: 'success', title: 'Order accepted', description: 'Order moved to ACCEPTED.' });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Cannot accept order',
        description: apiErr.message || 'Ensure payment is SUCCEEDED and refresh.',
      });
    }
  };

  const handleStatusChange = async (orderId: string, nextStatus: OrderStatus) => {
    try {
      await statusMutation.mutateAsync({ orderId, status: nextStatus });
      addToast({
        variant: 'success',
        title: 'Order updated',
        description: `Order transitioned to ${nextStatus}.`,
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Status update failed',
        description: apiErr.message || 'Please refresh and try again.',
      });
    }
  };

  const handleRejectSubmit = async () => {
    if (!effectiveSelectedId) return;
    if (!rejectReason.trim()) {
      setRejectError('Please provide a clear reason for rejecting this order.');
      return;
    }
    setRejectError(null);
    try {
      await rejectMutation.mutateAsync({
        orderId: effectiveSelectedId,
        reason: rejectReason.trim(),
      });
      setRejectOpen(false);
      setRejectReason('');
      addToast({
        variant: 'info',
        title: 'Order rejected',
        description: 'Order moved to CANCELLED and customer was notified.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Rejection failed',
        description: apiErr.message || 'Please refresh and try again.',
      });
    }
  };

  const selected = detailQuery.data;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">Kitchen Orders</h1>
          <p className="text-sm text-muted-foreground">
            Accept paid orders, manage preparation stages, and mark food ready for pickup.
          </p>
        </div>
        <Button
          variant="outline"
          size="sm"
          onClick={() => void ordersQuery.refetch()}
          disabled={ordersQuery.isFetching}
        >
          <RefreshCw
            className={`h-3.5 w-3.5 ${ordersQuery.isFetching ? 'animate-spin' : ''}`}
            aria-hidden="true"
          />
          Refresh
        </Button>
      </div>

      {/* Status Filter Tabs */}
      <div
        role="tablist"
        aria-label="Filter restaurant orders by status"
        className="flex flex-wrap gap-2"
      >
        {FILTER_TABS.map((tab) => {
          const active = tab.id === activeTab;
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => {
                setActiveTab(tab.id);
                setPage(0);
              }}
              className={`rounded-lg border px-3 py-1.5 text-xs font-semibold transition-colors ${
                active
                  ? 'border-brand bg-brand text-white'
                  : 'border-border bg-white text-charcoal hover:bg-warm'
              }`}
            >
              {tab.label}
            </button>
          );
        })}
      </div>

      {ordersQuery.isLoading ? (
        <Skeleton className="h-72 w-full rounded-2xl" />
      ) : ordersQuery.isError ? (
        <ErrorState
          title="Unable to load restaurant orders"
          message="Verify your restaurant profile exists and the backend API is running."
          onRetry={() => void ordersQuery.refetch()}
        />
      ) : list.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title="No orders in this queue"
          description="Orders matching this status filter will appear here automatically."
        />
      ) : (
        <div className="grid gap-6 lg:grid-cols-[1fr_1.15fr]">
          {/* Order Queue List */}
          <div className="space-y-3">
            <div className="overflow-hidden rounded-xl border border-border bg-white divide-y divide-border">
              {list.map((order) => {
                const isSelected = order.id === effectiveSelectedId;
                return (
                  <button
                    key={order.id}
                    type="button"
                    onClick={() => setSelectedOrderId(order.id)}
                    className={`w-full px-4 py-3.5 text-left transition-colors ${
                      isSelected ? 'bg-brand-soft/45' : 'hover:bg-warm/50'
                    }`}
                  >
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="font-mono text-xs font-bold text-charcoal">
                        {order.orderNumber}
                      </span>
                      <OrderStatusBadge status={order.status} />
                    </div>
                    <div className="mt-1.5 flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                      <span>
                        {order.itemCount} item(s) ·{' '}
                        <span className="font-semibold text-charcoal tabular-nums">
                          ₹{Number(order.total).toFixed(2)}
                        </span>
                      </span>
                      <Badge
                        variant={
                          order.paymentStatus === 'SUCCEEDED' || order.paymentStatus === 'PAID'
                            ? 'success'
                            : order.paymentStatus === 'FAILED'
                              ? 'destructive'
                              : 'warning'
                        }
                      >
                        {order.paymentStatus}
                      </Badge>
                    </div>
                    {order.refundRequired && (
                      <p className="mt-1 text-[11px] font-medium text-warning">
                        Refund required
                      </p>
                    )}
                    <p className="mt-1 text-[11px] text-muted-foreground">
                      {new Date(order.createdAt).toLocaleString()}
                    </p>
                  </button>
                );
              })}
            </div>

            {ordersQuery.data && ordersQuery.data.totalPages > 1 && (
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>
                  Page {ordersQuery.data.page + 1} of {ordersQuery.data.totalPages}
                </span>
                <div className="flex items-center gap-2">
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={ordersQuery.data.first}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                  >
                    <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                    Prev
                  </Button>
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={ordersQuery.data.last}
                    onClick={() => setPage((p) => p + 1)}
                  >
                    Next
                    <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            )}
          </div>

          {/* Selected Order Detail & Actions */}
          <div>
            {detailQuery.isLoading || !selected ? (
              <Skeleton className="h-96 w-full rounded-2xl" />
            ) : (
              <Card>
                <CardHeader>
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div>
                      <CardTitle>Order {selected.orderNumber}</CardTitle>
                      <CardDescription>
                        Customer: {selected.deliveryRecipientName} · {selected.deliveryPhone}
                      </CardDescription>
                    </div>
                    <div className="flex flex-wrap gap-1.5">
                      <OrderStatusBadge status={selected.status} />
                      <Badge
                        variant={
                          selected.paymentStatus === 'SUCCEEDED' || selected.paymentStatus === 'PAID'
                            ? 'success'
                            : selected.paymentStatus === 'FAILED'
                              ? 'destructive'
                              : 'warning'
                        }
                      >
                        Payment: {selected.paymentStatus}
                      </Badge>
                    </div>
                  </div>
                </CardHeader>

                <CardContent className="space-y-5">
                  {/* Action Controls */}
                  <div className="flex flex-wrap gap-2 rounded-xl border border-border bg-warm/40 p-3">
                    {selected.status === 'PLACED' && (
                      <>
                        <Button
                          size="sm"
                          disabled={busy || !selected.eligibleForAcceptance}
                          onClick={() => void handleAccept(selected.id)}
                          title={
                            selected.eligibleForAcceptance
                              ? 'Accept paid order'
                              : 'Payment must be SUCCEEDED before accepting'
                          }
                        >
                          {acceptMutation.isPending ? (
                            <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                          ) : (
                            <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
                          )}
                          Accept order
                        </Button>
                        <Button
                          variant="outline"
                          size="sm"
                          className="border-destructive/40 text-destructive hover:bg-red-50"
                          disabled={busy}
                          onClick={() => {
                            setRejectReason('');
                            setRejectError(null);
                            setRejectOpen(true);
                          }}
                        >
                          <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                          Reject order
                        </Button>
                        {!selected.eligibleForAcceptance && (
                          <p className="w-full text-[11px] font-medium text-warning">
                            Awaiting payment confirmation (SUCCEEDED) before acceptance is allowed.
                          </p>
                        )}
                      </>
                    )}

                    {selected.status === 'ACCEPTED' && (
                      <>
                        <Button
                          variant="outline"
                          size="sm"
                          disabled={busy}
                          onClick={() => void handleStatusChange(selected.id, 'PREPARING')}
                        >
                          {statusMutation.isPending ? (
                            <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                          ) : (
                            <ChefHat className="h-3.5 w-3.5" aria-hidden="true" />
                          )}
                          Start preparing
                        </Button>
                        <Button
                          size="sm"
                          disabled={busy}
                          onClick={() => void handleStatusChange(selected.id, 'READY')}
                        >
                          <PackageCheck className="h-3.5 w-3.5" aria-hidden="true" />
                          Mark READY
                        </Button>
                        <Button
                          variant="outline"
                          size="sm"
                          className="border-destructive/40 text-destructive hover:bg-red-50"
                          disabled={busy}
                          onClick={() => {
                            setRejectReason('');
                            setRejectError(null);
                            setRejectOpen(true);
                          }}
                        >
                          <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                          Cancel
                        </Button>
                      </>
                    )}

                    {selected.status === 'PREPARING' && (
                      <>
                        <Button
                          size="sm"
                          disabled={busy}
                          onClick={() => void handleStatusChange(selected.id, 'READY')}
                        >
                          {statusMutation.isPending ? (
                            <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                          ) : (
                            <PackageCheck className="h-3.5 w-3.5" aria-hidden="true" />
                          )}
                          Mark READY
                        </Button>
                        <Button
                          variant="outline"
                          size="sm"
                          className="border-destructive/40 text-destructive hover:bg-red-50"
                          disabled={busy}
                          onClick={() => {
                            setRejectReason('');
                            setRejectError(null);
                            setRejectOpen(true);
                          }}
                        >
                          <XCircle className="h-3.5 w-3.5" aria-hidden="true" />
                          Cancel
                        </Button>
                      </>
                    )}

                    {selected.status === 'READY' && (
                      <div className="w-full space-y-1 text-xs">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="font-semibold text-success">READY for pickup</span>
                          {dispatchQuery.data && (
                            <Badge
                              variant={
                                dispatchQuery.data.status === 'ASSIGNED'
                                  ? 'success'
                                  : dispatchQuery.data.status === 'EXHAUSTED'
                                    ? 'destructive'
                                    : dispatchQuery.data.status === 'OFFERED'
                                      ? 'warning'
                                      : 'neutral'
                              }
                            >
                              Dispatch: {dispatchQuery.data.status}
                            </Badge>
                          )}
                        </div>
                        {dispatchQuery.data?.status === 'ASSIGNED' && dispatchQuery.data.assignedRiderName && (
                          <p className="text-charcoal">
                            Assigned rider: <strong>{dispatchQuery.data.assignedRiderName}</strong>
                            {dispatchQuery.data.assignedRiderVehicle
                              ? ` (${dispatchQuery.data.assignedRiderVehicle})`
                              : ''}
                          </p>
                        )}
                        {dispatchQuery.data?.status === 'EXHAUSTED' && (
                          <p className="text-destructive">
                            No eligible rider found yet. Admin can monitor or retry dispatch.
                          </p>
                        )}
                        {dispatchQuery.data?.status === 'PENDING' && (
                          <p className="text-muted-foreground">Waiting for async dispatch worker.</p>
                        )}
                      </div>
                    )}

                    {(selected.status === 'PICKED_UP' ||
                      selected.status === 'DELIVERED' ||
                      selected.status === 'CANCELLED' ||
                      selected.status === 'REJECTED') && (
                      <div className="space-y-1 text-xs text-muted-foreground">
                        <p>No further kitchen actions available in {selected.status} status.</p>
                        {selected.cancellationReason && (
                          <p className="text-destructive">Reason: {selected.cancellationReason}</p>
                        )}
                        {selected.refundRequired && (
                          <p className="font-medium text-warning">
                            Refund required — flagged for payment provider confirmation.
                          </p>
                        )}
                      </div>
                    )}
                  </div>

                  {/* Items Snapshot */}
                  <div>
                    <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                      Items ({selected.items.reduce((sum, i) => sum + i.quantity, 0)})
                    </h3>
                    <ul className="divide-y divide-border rounded-lg border border-border text-sm">
                      {selected.items.map((item) => (
                        <li
                          key={item.id}
                          className="flex items-center justify-between gap-3 px-3.5 py-2.5"
                        >
                          <span className="font-medium text-charcoal">
                            {item.quantity} × {item.itemName}
                          </span>
                          <span className="font-semibold tabular-nums text-charcoal">
                            ₹{Number(item.subtotal).toFixed(2)}
                          </span>
                        </li>
                      ))}
                    </ul>
                    <div className="mt-2 flex justify-between px-1 text-sm font-bold text-charcoal">
                      <span>Order Total</span>
                      <span className="tabular-nums">₹{Number(selected.total).toFixed(2)}</span>
                    </div>
                    {selected.specialInstructions && (
                      <p className="mt-2 rounded-lg border border-border bg-muted/30 px-3 py-2 text-xs text-charcoal">
                        <strong>Customer note:</strong> {selected.specialInstructions}
                      </p>
                    )}
                  </div>

                  {/* Lifecycle Timeline */}
                  <OrderTimeline
                    currentStatus={selected.status}
                    history={historyQuery.data ?? []}
                  />
                </CardContent>
              </Card>
            )}
          </div>
        </div>
      )}

      {/* Reject Order Dialog (Reason Mandatory) */}
      <Dialog.Root open={rejectOpen} onOpenChange={setRejectOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40" />
          <Dialog.Content className="fixed left-1/2 top-1/2 z-50 w-[calc(100%-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 rounded-2xl border border-border bg-white p-6 shadow-card">
            <div className="flex items-start justify-between gap-4">
              <div>
                <Dialog.Title className="text-base font-semibold text-charcoal">
                  Reject / Cancel order {selected?.orderNumber}?
                </Dialog.Title>
                <Dialog.Description className="mt-1 text-sm text-muted-foreground">
                  This transitions the order to CANCELLED. A reason is mandatory.
                  {selected &&
                    (selected.paymentStatus === 'SUCCEEDED' || selected.paymentStatus === 'PAID') &&
                    ' Because payment succeeded, a refund requirement will be flagged.'}
                </Dialog.Description>
              </div>
              <Dialog.Close asChild>
                <Button variant="ghost" size="icon" aria-label="Close reject dialog" className="h-8 w-8">
                  <X className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Dialog.Close>
            </div>

            <div className="mt-4 space-y-1.5">
              <label htmlFor="reject-reason" className="text-xs font-medium text-charcoal">
                Rejection reason *
              </label>
              <textarea
                id="reject-reason"
                value={rejectReason}
                onChange={(e) => {
                  setRejectReason(e.target.value);
                  if (rejectError) setRejectError(null);
                }}
                maxLength={400}
                rows={3}
                placeholder="Ingredient out of stock, kitchen closing early..."
                className="w-full rounded-lg border border-border px-3 py-2 text-sm text-charcoal focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              />
              {rejectError && (
                <p role="alert" className="text-xs font-medium text-destructive">
                  {rejectError}
                </p>
              )}
            </div>

            <div className="mt-6 flex items-center justify-end gap-2">
              <Button
                variant="outline"
                onClick={() => setRejectOpen(false)}
                disabled={rejectMutation.isPending}
              >
                Keep order
              </Button>
              <Button
                variant="destructive"
                onClick={() => void handleRejectSubmit()}
                disabled={rejectMutation.isPending}
              >
                {rejectMutation.isPending && (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                )}
                Confirm rejection
              </Button>
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}
