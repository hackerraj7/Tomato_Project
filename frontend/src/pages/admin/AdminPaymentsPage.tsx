import { useQuery } from '@tanstack/react-query';
import { Wallet } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { DistributionBarList } from '@/components/admin/SimpleCharts';
import { fetchRevenueAnalytics } from '@/services/admin-analytics.service';

export function AdminPaymentsPage() {
  const query = useQuery({
    queryKey: ['admin', 'analytics', 'revenue-page'],
    queryFn: () => fetchRevenueAnalytics(),
  });

  if (query.isLoading) return <Skeleton className="h-64 w-full rounded-xl" />;
  if (query.isError || !query.data) {
    return (
      <ErrorState
        title="Unable to load payment analytics"
        message="Check backend connectivity and ADMIN permissions."
        onRetry={() => void query.refetch()}
      />
    );
  }

  const r = query.data;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Payments &amp; Revenue</h1>
        <p className="text-sm text-muted-foreground">{r.note}</p>
      </div>

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardContent className="p-4">
            <p className="text-xs text-muted-foreground">Gross Paid (SUCCEEDED)</p>
            <p className="mt-1 text-2xl font-bold tabular-nums text-success">
              ₹{Number(r.successfulTotal).toFixed(2)}
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-4">
            <p className="text-xs text-muted-foreground">Refunded (Confirmed)</p>
            <p className="mt-1 text-2xl font-bold tabular-nums text-charcoal">
              ₹{Number(r.refundedTotal).toFixed(2)}
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-4">
            <p className="text-xs text-muted-foreground">Net After Refunds</p>
            <p className="mt-1 text-2xl font-bold tabular-nums text-charcoal">
              ₹{Number(r.netRevenueAfterRefunds).toFixed(2)}
            </p>
          </CardContent>
        </Card>
        <Card>
          <CardContent className="p-4">
            <p className="text-xs text-muted-foreground">Success / Failure Rate</p>
            <p className="mt-1 text-xl font-bold tabular-nums text-charcoal">
              {r.successRatePercent}% / {r.failureRatePercent}%
            </p>
          </CardContent>
        </Card>
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="flex items-center gap-2 text-base">
            <Wallet className="h-4 w-4 text-brand-text" aria-hidden="true" />
            Payment Distribution ({r.startDate} to {r.endDate})
          </CardTitle>
          <CardDescription>
            Avg successful order value: ₹{Number(r.averageSuccessfulOrderValue).toFixed(2)}
          </CardDescription>
        </CardHeader>
        <CardContent>
          <DistributionBarList
            items={[
              { label: 'SUCCEEDED', value: Number(r.successfulTotal), formattedValue: `₹${Number(r.successfulTotal).toFixed(2)}` },
              { label: 'PENDING', value: Number(r.pendingTotal), formattedValue: `₹${Number(r.pendingTotal).toFixed(2)}` },
              { label: 'FAILED', value: Number(r.failedTotal), formattedValue: `₹${Number(r.failedTotal).toFixed(2)}` },
              { label: 'REFUNDED', value: Number(r.refundedTotal), formattedValue: `₹${Number(r.refundedTotal).toFixed(2)}` },
            ]}
          />
        </CardContent>
      </Card>
    </div>
  );
}
