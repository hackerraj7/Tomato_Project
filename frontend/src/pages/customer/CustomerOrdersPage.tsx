import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ChevronLeft, ChevronRight, ClipboardList, Eye } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { OrderStatusBadge } from '@/components/order/OrderStatusBadge';
import { useMyOrders } from '@/hooks/useCustomer';

export function CustomerOrdersPage() {
  const [page, setPage] = useState(0);
  const { data, isLoading, isError, refetch } = useMyOrders(page, 10);

  if (isLoading) return <Skeleton className="h-72 w-full rounded-2xl" />;
  if (isError) {
    return (
      <ErrorState
        title="Unable to load orders"
        message="Check that the backend API is running and try again."
        onRetry={() => void refetch()}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">My Orders</h1>
        <p className="text-sm text-muted-foreground">
          Review your placed orders, item snapshots, and pending payment status.
        </p>
      </div>

      {!data || data.content.length === 0 ? (
        <EmptyState
          icon={ClipboardList}
          title="No orders yet"
          description="Place your first order from any approved open restaurant."
          action={
            <Button asChild>
              <Link to="/customer">Browse restaurants</Link>
            </Button>
          }
        />
      ) : (
        <div className="space-y-4">
          <div className="overflow-x-auto rounded-xl border border-border bg-white">
            <table className="w-full min-w-[680px] text-left text-sm">
              <thead>
                <tr className="border-b border-border bg-muted/40 text-xs font-semibold text-muted-foreground">
                  <th scope="col" className="px-4 py-3">Order</th>
                  <th scope="col" className="px-4 py-3">Restaurant</th>
                  <th scope="col" className="px-4 py-3">Date</th>
                  <th scope="col" className="px-4 py-3">Order Status</th>
                  <th scope="col" className="px-4 py-3">Payment</th>
                  <th scope="col" className="px-4 py-3 text-right">Total</th>
                  <th scope="col" className="px-4 py-3 text-right">Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {data.content.map((order) => (
                  <tr key={order.id} className="hover:bg-warm/40">
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-charcoal">
                      {order.orderNumber}
                    </td>
                    <td className="px-4 py-3">
                      <p className="font-medium text-charcoal">{order.restaurantName}</p>
                      <p className="text-xs text-muted-foreground">{order.itemCount} item(s)</p>
                    </td>
                    <td className="px-4 py-3 text-xs text-muted-foreground">
                      {new Date(order.createdAt).toLocaleString()}
                    </td>
                    <td className="px-4 py-3">
                      <OrderStatusBadge status={order.status} />
                      {order.refundRequired && (
                        <p className="mt-1 text-[11px] font-medium text-warning">
                          Refund required
                        </p>
                      )}
                    </td>
                    <td className="px-4 py-3">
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
                    </td>
                    <td className="px-4 py-3 text-right font-bold tabular-nums text-charcoal">
                      ₹{Number(order.total).toFixed(2)}
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button variant="outline" size="sm" asChild>
                        <Link to={`/customer/orders/${order.id}`}>
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          View
                        </Link>
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {data.totalPages > 1 && (
            <div className="flex items-center justify-between text-xs text-muted-foreground">
              <span>
                Page {data.page + 1} of {data.totalPages} ({data.totalElements} orders)
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={data.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                  Previous
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={data.last}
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
    </div>
  );
}
