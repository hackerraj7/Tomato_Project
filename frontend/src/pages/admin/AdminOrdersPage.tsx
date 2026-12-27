import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import * as Dialog from '@radix-ui/react-dialog';
import {
  Bike,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  Loader2,
  RefreshCw,
  RotateCcw,
  Search,
  UserPlus,
  X,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import {
  fetchAdminOrders,
  fetchAdminRiders,
  issueAdminOrderRefund,
  manualAssignRiderToOrder,
  retryOrderDispatch,
} from '@/services/admin-analytics.service';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';
import type { AdminOrderMonitorDto } from '@/types/admin';
import type { OrderStatus } from '@/types/customer';
import { cn } from '@/lib/utils';

type QuickFilter = 'ALL' | 'NEEDS_RIDER' | 'CANCELLED' | 'ASSIGNED' | 'DELIVERED';

export function AdminOrdersPage() {
  const [status, setStatus] = useState('');
  const [quickFilter, setQuickFilter] = useState<QuickFilter>('ALL');
  const [search, setSearch] = useState('');
  const [page, setPage] = useState(0);
  const [assignTarget, setAssignTarget] = useState<AdminOrderMonitorDto | null>(null);
  const [refundTarget, setRefundTarget] = useState<AdminOrderMonitorDto | null>(null);
  const [refundReason, setRefundReason] = useState('');
  const queryClient = useQueryClient();
  const addToast = useUiStore((s) => s.addToast);

  const query = useQuery({
    queryKey: ['admin', 'orders', status, search, page],
    queryFn: () => fetchAdminOrders({ status: status || undefined, search, page, size: 50 }),
  });

  const ridersQuery = useQuery({
    queryKey: ['admin', 'riders', 'assignable'],
    queryFn: () => fetchAdminRiders({ page: 0, size: 50 }),
    enabled: Boolean(assignTarget),
  });

  const retryMutation = useMutation({
    mutationFn: (orderId: string) => retryOrderDispatch(orderId),
    onSuccess: (res) => {
      addToast({
        variant: res.status === 'OFFERED' ? 'success' : 'info',
        title: res.status === 'OFFERED' ? 'Dispatch offer sent' : `Dispatch status: ${res.status}`,
        description:
          res.status === 'OFFERED'
            ? 'An offer was sent to the nearest online rider.'
            : 'No online rider with fresh GPS (<60s) was found. Use Assign Rider to assign manually.',
      });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] });
    },
    onError: (err: NormalizedApiError) => {
      addToast({
        variant: 'error',
        title: 'Retry failed',
        description: err.message || 'Unable to retry dispatch right now.',
      });
    },
  });

  const assignMutation = useMutation({
    mutationFn: ({ orderId, riderId }: { orderId: string; riderId: string }) =>
      manualAssignRiderToOrder(orderId, riderId),
    onSuccess: () => {
      addToast({
        variant: 'success',
        title: 'Rider assigned atomically',
        description: `Order ${assignTarget?.orderNumber ?? ''} is now assigned with zero clash.`,
      });
      setAssignTarget(null);
      void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'riders'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] });
    },
    onError: (err: NormalizedApiError) => {
      addToast({
        variant: 'error',
        title: 'Assignment blocked',
        description: err.message || 'Order may already be assigned or rider capacity is full.',
      });
    },
  });

  const refundMutation = useMutation({
    mutationFn: ({ orderId, reason }: { orderId: string; reason: string }) =>
      issueAdminOrderRefund(orderId, reason),
    onSuccess: (res) => {
      addToast({
        variant: 'success',
        title: 'Refund issued',
        description: `₹${Number(res.refundedAmount).toFixed(2)} refunded for order ${res.orderNumber}.`,
      });
      setRefundTarget(null);
      setRefundReason('');
      void queryClient.invalidateQueries({ queryKey: ['admin', 'orders'] });
      void queryClient.invalidateQueries({ queryKey: ['admin', 'dashboard'] });
    },
    onError: (err: NormalizedApiError) => {
      addToast({
        variant: 'error',
        title: 'Refund failed',
        description: err.message || 'Unable to process refund for this order.',
      });
    },
  });

  const allOrders = query.data?.content ?? [];
  const filteredOrders = allOrders.filter((o) => {
    if (quickFilter === 'NEEDS_RIDER') return o.status === 'READY' && !o.assignedRiderId;
    if (quickFilter === 'CANCELLED') return o.status === 'CANCELLED' || o.status === 'REJECTED';
    if (quickFilter === 'ASSIGNED') return Boolean(o.assignedRiderId) && o.status !== 'DELIVERED';
    if (quickFilter === 'DELIVERED') return o.status === 'DELIVERED';
    return true;
  });

  const pendingRefundCount = allOrders.filter((o) => o.refundStatus === 'NOT_PROVIDED').length;
  const needsRiderCount = allOrders.filter((o) => o.status === 'READY' && !o.assignedRiderId).length;
  const assignedActiveCount = allOrders.filter((o) => Boolean(o.assignedRiderId) && o.status !== 'DELIVERED').length;

  const assignableRiders = (ridersQuery.data?.content ?? []).filter(
    (r) =>
      r.verificationStatus === 'VERIFIED' &&
      r.availabilityStatus !== 'SUSPENDED' &&
      r.activeOrderCount < r.maxOrderCapacity,
  );

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="font-display text-xl font-bold tracking-tight text-charcoal">
            Orders, Riders &amp; Refunds Monitor
          </h1>
          <p className="text-sm text-muted-foreground">
            Complete visibility across customers, restaurants, assigned riders, dispatch status, and
            cancellation refunds.
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={() => void query.refetch()}>
          <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
          Refresh
        </Button>
      </div>

      {/* Live Quick-Stat Pills */}
      <div className="flex flex-wrap items-center gap-2">
        {(
          [
            { id: 'ALL', label: `All Orders (${allOrders.length})` },
            { id: 'ASSIGNED', label: `Assigned / Active (${assignedActiveCount})` },
            { id: 'NEEDS_RIDER', label: `Needs Rider (${needsRiderCount})` },
            {
              id: 'CANCELLED',
              label: `Cancelled / Refunds (${pendingRefundCount} pending)`,
            },
            { id: 'DELIVERED', label: 'Delivered' },
          ] as { id: QuickFilter; label: string }[]
        ).map((tab) => (
          <button
            key={tab.id}
            type="button"
            onClick={() => setQuickFilter(tab.id)}
            className={cn(
              'rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all',
              quickFilter === tab.id ? 'btn-bazaar-primary' : 'btn-bazaar-secondary text-muted-foreground',
            )}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <div className="flex flex-wrap gap-3">
        <div className="relative min-w-[200px] max-w-xs flex-1">
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <input
            type="search"
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            placeholder="Search order number..."
            className="h-9 w-full rounded-xl border border-input bg-white pl-9 pr-3 text-sm"
          />
        </div>
        <select
          aria-label="Filter by order status"
          value={status}
          onChange={(e) => {
            setStatus(e.target.value);
            setPage(0);
          }}
          className="h-9 rounded-xl border border-input bg-white px-3 text-xs font-medium text-charcoal"
        >
          <option value="">All statuses</option>
          {['PLACED', 'ACCEPTED', 'PREPARING', 'READY', 'PICKED_UP', 'DELIVERED', 'CANCELLED'].map(
            (s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ),
          )}
        </select>
      </div>

      {query.isLoading ? (
        <Skeleton className="h-64 w-full rounded-xl" />
      ) : query.isError ? (
        <ErrorState
          title="Unable to load orders"
          message="Check backend connectivity and try again."
          onRetry={() => void query.refetch()}
        />
      ) : filteredOrders.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title="No orders match this filter"
          description="Try switching filter tabs or wait for new orders."
        />
      ) : (
        <div className="space-y-4">
          <div className="glass-card overflow-x-auto rounded-2xl">
            <table className="w-full min-w-[1080px] text-left text-xs">
              <thead>
                <tr className="border-b border-border bg-muted/40 font-semibold text-muted-foreground">
                  <th scope="col" className="px-4 py-3">Order</th>
                  <th scope="col" className="px-4 py-3">Customer</th>
                  <th scope="col" className="px-4 py-3">Restaurant</th>
                  <th scope="col" className="px-4 py-3">Assigned Rider</th>
                  <th scope="col" className="px-4 py-3">Order Status</th>
                  <th scope="col" className="px-4 py-3">Payment / Refund</th>
                  <th scope="col" className="px-4 py-3">Dispatch</th>
                  <th scope="col" className="px-4 py-3 text-right">Total</th>
                  <th scope="col" className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {filteredOrders.map((o) => {
                  const needsRider = o.status === 'READY' && !o.assignedRiderId;
                  const isCancelled = o.status === 'CANCELLED' || o.status === 'REJECTED';
                  const refundNotProvided = o.refundStatus === 'NOT_PROVIDED';
                  const refundProvided = o.refundStatus === 'REFUNDED' || o.paymentStatus === 'REFUNDED';

                  return (
                    <tr key={o.id} className="hover:bg-warm/40">
                      <td className="px-4 py-3">
                        <p className="font-mono font-semibold text-charcoal">{o.orderNumber}</p>
                        <p className="text-[11px] text-muted-foreground">
                          {new Date(o.createdAt).toLocaleString()}
                        </p>
                        {isCancelled && o.cancellationReason && (
                          <p className="mt-0.5 max-w-[180px] truncate text-[10px] text-destructive">
                            {o.cancellationReason}
                          </p>
                        )}
                      </td>

                      <td className="px-4 py-3">
                        <p className="font-medium text-charcoal">{o.customerName || 'Customer'}</p>
                        {o.customerEmail && (
                          <p className="text-[11px] text-muted-foreground">{o.customerEmail}</p>
                        )}
                      </td>

                      <td className="px-4 py-3 font-medium text-charcoal">{o.restaurantName}</td>

                      <td className="px-4 py-3">
                        {o.assignedRiderId ? (
                          <div>
                            <p className="inline-flex items-center gap-1 font-semibold text-charcoal">
                              <Bike className="h-3.5 w-3.5 text-brand-text" aria-hidden="true" />
                              {o.assignedRiderName || 'Assigned Rider'}
                            </p>
                            {o.assignedRiderVehicle && (
                              <p className="text-[10px] text-muted-foreground">
                                {o.assignedRiderVehicle}
                              </p>
                            )}
                          </div>
                        ) : (
                          <span className="text-[11px] text-muted-foreground">Unassigned</span>
                        )}
                      </td>

                      <td className="px-4 py-3">
                        <OrderStatusBadge status={o.status as OrderStatus} />
                      </td>

                      <td className="px-4 py-3">
                        <div className="flex flex-col items-start gap-1">
                          <Badge
                            variant={
                              o.paymentStatus === 'SUCCEEDED' ||
                              o.paymentStatus === 'PAID' ||
                              refundProvided
                                ? 'success'
                                : o.paymentStatus === 'FAILED'
                                  ? 'destructive'
                                  : 'warning'
                            }
                          >
                            {o.paymentStatus}
                          </Badge>
                          {isCancelled && (
                            refundProvided ? (
                              <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-success">
                                <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                                Refund Provided
                              </span>
                            ) : refundNotProvided ? (
                              <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-destructive">
                                <RotateCcw className="h-3 w-3" aria-hidden="true" />
                                Refund Not Provided
                              </span>
                            ) : (
                              <span className="text-[10px] text-muted-foreground">No payment taken</span>
                            )
                          )}
                        </div>
                      </td>

                      <td className="px-4 py-3">
                        <Badge
                          variant={
                            o.dispatchStatus === 'ASSIGNED'
                              ? 'success'
                              : o.dispatchStatus === 'EXHAUSTED'
                                ? 'destructive'
                                : 'neutral'
                          }
                        >
                          {o.dispatchStatus} ({o.dispatchAttempts})
                        </Badge>
                      </td>

                      <td className="px-4 py-3 text-right font-bold tabular-nums text-charcoal">
                        ₹{Number(o.total).toFixed(2)}
                      </td>

                      <td className="px-4 py-3 text-right">
                        {needsRider ? (
                          <div className="inline-flex items-center justify-end gap-1.5">
                            <Button
                              variant="outline"
                              size="sm"
                              className="h-7 px-2.5 text-[11px]"
                              disabled={retryMutation.isPending}
                              onClick={() => retryMutation.mutate(o.id)}
                            >
                              {retryMutation.isPending && retryMutation.variables === o.id ? (
                                <Loader2 className="h-3 w-3 animate-spin" aria-hidden="true" />
                              ) : (
                                <RefreshCw className="h-3 w-3" aria-hidden="true" />
                              )}
                              Retry
                            </Button>
                            <Button
                              size="sm"
                              className="h-7 px-2.5 text-[11px]"
                              onClick={() => setAssignTarget(o)}
                            >
                              <UserPlus className="h-3 w-3" aria-hidden="true" />
                              Assign
                            </Button>
                          </div>
                        ) : refundNotProvided ? (
                          <Button
                            variant="outline"
                            size="sm"
                            className="h-7 border-destructive/40 px-2.5 text-[11px] text-destructive hover:bg-red-50"
                            onClick={() => {
                              setRefundTarget(o);
                              setRefundReason(`Refund for cancelled order ${o.orderNumber}`);
                            }}
                          >
                            <RotateCcw className="h-3 w-3" aria-hidden="true" />
                            Issue Refund
                          </Button>
                        ) : refundProvided ? (
                          <span className="text-[11px] font-semibold text-success">Refunded</span>
                        ) : (
                          <span className="text-[11px] text-muted-foreground">—</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {query.data && query.data.totalPages > 1 && (
            <div className="flex items-center justify-between text-xs text-muted-foreground">
              <span>
                Page {query.data.page + 1} of {query.data.totalPages} ({query.data.totalElements}{' '}
                orders)
              </span>
              <div className="flex gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={query.data.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                  Prev
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={query.data.last}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Atomic Manual Rider Assignment Dialog */}
      <Dialog.Root open={Boolean(assignTarget)} onOpenChange={(open) => !open && setAssignTarget(null)}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-black/55 backdrop-blur-sm" />
          <Dialog.Content className="glass-card fixed left-1/2 top-1/2 z-50 w-[94vw] max-w-lg -translate-x-1/2 -translate-y-1/2 rounded-2xl p-6 shadow-card">
            <div className="flex items-start justify-between gap-3 border-b border-border pb-4">
              <div>
                <Dialog.Title className="font-display text-base font-bold text-charcoal">
                  Assign Rider — {assignTarget?.orderNumber}
                </Dialog.Title>
                <Dialog.Description className="mt-0.5 text-xs text-muted-foreground">
                  {assignTarget?.restaurantName} · ₹{Number(assignTarget?.total ?? 0).toFixed(2)}.
                  Uses atomic PostgreSQL locking to prevent clashes and capacity overflow.
                </Dialog.Description>
              </div>
              <Dialog.Close asChild>
                <Button variant="ghost" size="icon" aria-label="Close assign dialog">
                  <X className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Dialog.Close>
            </div>

            <div className="mt-4 max-h-80 space-y-2 overflow-y-auto pr-1">
              {ridersQuery.isLoading ? (
                <Skeleton className="h-24 w-full rounded-xl" />
              ) : assignableRiders.length === 0 ? (
                <EmptyState
                  icon={Bike}
                  title="No verified riders with remaining capacity"
                  description="Verify a rider or wait until an active delivery is completed."
                />
              ) : (
                assignableRiders.map((r) => (
                  <div
                    key={r.id}
                    className="flex items-center justify-between gap-3 rounded-xl border border-border bg-muted/40 p-3"
                  >
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="truncate text-sm font-semibold text-charcoal">{r.fullName}</p>
                        <Badge variant={r.locationFresh ? 'success' : 'warning'}>
                          {r.locationFresh ? 'Live GPS' : 'Stale GPS'}
                        </Badge>
                      </div>
                      <p className="mt-0.5 text-[11px] text-muted-foreground">
                        {r.vehicleType} · {r.vehicleRegistrationNumber} · Load{' '}
                        <span className="font-semibold text-charcoal">
                          {r.activeOrderCount}/{r.maxOrderCapacity}
                        </span>
                      </p>
                    </div>
                    <Button
                      size="sm"
                      disabled={assignMutation.isPending}
                      onClick={() => {
                        if (!assignTarget) return;
                        assignMutation.mutate({ orderId: assignTarget.id, riderId: r.id });
                      }}
                    >
                      {assignMutation.isPending && assignMutation.variables?.riderId === r.id ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                      ) : (
                        'Assign'
                      )}
                    </Button>
                  </div>
                ))
              )}
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>

      {/* Refund Confirmation Dialog */}
      <Dialog.Root open={Boolean(refundTarget)} onOpenChange={(open) => !open && setRefundTarget(null)}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-black/55 backdrop-blur-sm" />
          <Dialog.Content className="glass-card fixed left-1/2 top-1/2 z-50 w-[94vw] max-w-md -translate-x-1/2 -translate-y-1/2 rounded-2xl p-6 shadow-card">
            <div className="flex items-start justify-between gap-3 border-b border-border pb-4">
              <div>
                <Dialog.Title className="font-display text-base font-bold text-charcoal">
                  Issue Refund — {refundTarget?.orderNumber}
                </Dialog.Title>
                <Dialog.Description className="mt-0.5 text-xs text-muted-foreground">
                  Confirm refund of ₹{Number(refundTarget?.total ?? 0).toFixed(2)} to{' '}
                  {refundTarget?.customerName || 'the customer'}. This action is recorded in the
                  immutable audit log.
                </Dialog.Description>
              </div>
              <Dialog.Close asChild>
                <Button variant="ghost" size="icon" aria-label="Close refund dialog">
                  <X className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Dialog.Close>
            </div>

            <div className="mt-4 space-y-3">
              <label htmlFor="refund-reason-input" className="block text-xs font-semibold text-charcoal">
                Refund note / reason
              </label>
              <input
                id="refund-reason-input"
                type="text"
                value={refundReason}
                onChange={(e) => setRefundReason(e.target.value)}
                placeholder="Order cancelled before delivery"
                className="h-10 w-full rounded-xl border border-input bg-white px-3 text-sm text-charcoal"
              />
              <div className="flex justify-end gap-2 pt-2">
                <Button variant="outline" size="sm" onClick={() => setRefundTarget(null)}>
                  Cancel
                </Button>
                <Button
                  size="sm"
                  disabled={refundMutation.isPending}
                  onClick={() => {
                    if (!refundTarget) return;
                    refundMutation.mutate({ orderId: refundTarget.id, reason: refundReason });
                  }}
                >
                  {refundMutation.isPending && (
                    <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                  )}
                  Confirm Refund (₹{Number(refundTarget?.total ?? 0).toFixed(2)})
                </Button>
              </div>
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}
