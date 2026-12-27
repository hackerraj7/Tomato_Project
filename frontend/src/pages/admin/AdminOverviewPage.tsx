import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  Bike,
  CheckCircle2,
  ClipboardList,
  Database,
  ExternalLink,
  Layers,
  RefreshCw,
  Server,
  Store,
  TriangleAlert,
  Users,
  Wallet,
  WifiOff,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { BarTrendChart, DistributionBarList } from '@/components/admin/SimpleCharts';
import { useDependenciesHealth, useHealthCheck } from '@/hooks/useHealthCheck';
import {
  fetchDashboardSummary,
  fetchOrderAnalytics,
  fetchRevenueAnalytics,
} from '@/services/admin-analytics.service';
import { env } from '@/config/env';

function renderStatusBadge(status: string | undefined) {
  if (status === 'UP' || status === 'AVAILABLE') {
    return (
      <Badge variant="success">
        <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
        {status}
      </Badge>
    );
  }
  if (status === 'NOT_INSTALLED' || status === 'UNKNOWN') {
    return (
      <Badge variant="warning">
        <TriangleAlert className="h-3 w-3" aria-hidden="true" />
        {status.replace('_', ' ')}
      </Badge>
    );
  }
  return (
    <Badge variant="destructive">
      <WifiOff className="h-3 w-3" aria-hidden="true" />
      {status ?? 'DOWN'}
    </Badge>
  );
}

function defaultStartDate() {
  const d = new Date();
  d.setUTCDate(d.getUTCDate() - 13);
  return d.toISOString().slice(0, 10);
}

function defaultEndDate() {
  return new Date().toISOString().slice(0, 10);
}

export function AdminOverviewPage() {
  const [startDate, setStartDate] = useState(defaultStartDate);
  const [endDate, setEndDate] = useState(defaultEndDate);

  const healthQuery = useHealthCheck();
  const depsQuery = useDependenciesHealth();
  const summaryQuery = useQuery({
    queryKey: ['admin', 'summary'],
    queryFn: fetchDashboardSummary,
  });
  const ordersQuery = useQuery({
    queryKey: ['admin', 'analytics', 'orders', startDate, endDate],
    queryFn: () => fetchOrderAnalytics({ startDate, endDate }),
  });
  const revenueQuery = useQuery({
    queryKey: ['admin', 'analytics', 'revenue', startDate, endDate],
    queryFn: () => fetchRevenueAnalytics({ startDate, endDate }),
  });

  const handleRefresh = () => {
    void healthQuery.refetch();
    void depsQuery.refetch();
    void summaryQuery.refetch();
    void ordersQuery.refetch();
    void revenueQuery.refetch();
  };

  const summary = summaryQuery.data;

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">Platform Overview</h1>
          <p className="text-sm text-muted-foreground">
            Real-time database-aggregated metrics (UTC) and infrastructure readiness.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" size="sm" onClick={handleRefresh}>
            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
            Refresh
          </Button>
          <Button size="sm" asChild>
            <a href={`${env.apiBaseUrl}/docs`} target="_blank" rel="noreferrer">
              Swagger UI
              <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
            </a>
          </Button>
        </div>
      </div>

      {/* Live KPI Cards */}
      {summaryQuery.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[1, 2, 3, 4].map((i) => (
            <Skeleton key={i} className="h-24 w-full rounded-xl" />
          ))}
        </div>
      ) : summaryQuery.isError ? (
        <ErrorState
          title="Unable to load admin summary"
          message="Ensure you are signed in as ADMIN and the backend API is running."
          onRetry={() => void summaryQuery.refetch()}
        />
      ) : summary ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <Card>
            <CardContent className="p-4">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Total Orders</span>
                <ClipboardList className="h-4 w-4 text-brand-text" aria-hidden="true" />
              </div>
              <p className="mt-1.5 text-2xl font-bold tabular-nums text-charcoal">
                {summary.totalOrders}
              </p>
              <p className="text-[11px] text-muted-foreground">
                Today: {summary.ordersToday} · Delivered: {summary.completedOrders}
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="p-4">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Gross Paid Volume</span>
                <Wallet className="h-4 w-4 text-success" aria-hidden="true" />
              </div>
              <p className="mt-1.5 text-2xl font-bold tabular-nums text-charcoal">
                ₹{Number(summary.grossSuccessfulPaymentVolume).toFixed(2)}
              </p>
              <p className="text-[11px] text-muted-foreground">
                Net after refunds: ₹{Number(summary.netRevenueAfterRefunds).toFixed(2)}
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="p-4">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Restaurants &amp; Customers</span>
                <Store className="h-4 w-4 text-brand-text" aria-hidden="true" />
              </div>
              <p className="mt-1.5 text-2xl font-bold tabular-nums text-charcoal">
                {summary.activeRestaurants}
              </p>
              <p className="text-[11px] text-muted-foreground">
                Pending approvals: {summary.pendingRestaurantApprovals} · Customers:{' '}
                {summary.totalCustomers}
              </p>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="p-4">
              <div className="flex items-center justify-between text-xs text-muted-foreground">
                <span>Riders &amp; Dispatch</span>
                <Bike className="h-4 w-4 text-brand-text" aria-hidden="true" />
              </div>
              <p className="mt-1.5 text-2xl font-bold tabular-nums text-charcoal">
                {summary.onlineAvailableRiders} / {summary.totalRiders}
              </p>
              <p className="text-[11px] text-muted-foreground">
                Assigned: {summary.dispatchAssigned} · Exhausted: {summary.dispatchExhausted}
              </p>
            </CardContent>
          </Card>
        </div>
      ) : null}

      {/* Date Filter Bar */}
      <div className="flex flex-wrap items-end gap-3 rounded-xl border border-border bg-white p-3.5">
        <div className="space-y-1">
          <label htmlFor="admin-start-date" className="text-[11px] font-semibold text-muted-foreground">
            Start Date (UTC)
          </label>
          <input
            id="admin-start-date"
            type="date"
            value={startDate}
            onChange={(e) => setStartDate(e.target.value)}
            className="h-9 rounded-lg border border-input bg-white px-2.5 text-xs text-charcoal"
          />
        </div>
        <div className="space-y-1">
          <label htmlFor="admin-end-date" className="text-[11px] font-semibold text-muted-foreground">
            End Date (UTC)
          </label>
          <input
            id="admin-end-date"
            type="date"
            value={endDate}
            onChange={(e) => setEndDate(e.target.value)}
            className="h-9 rounded-lg border border-input bg-white px-2.5 text-xs text-charcoal"
          />
        </div>
        {ordersQuery.data && (
          <div className="ml-auto flex flex-wrap items-center gap-4 text-xs text-muted-foreground">
            <span>
              AOV: <strong className="text-charcoal">₹{Number(ordersQuery.data.averageOrderValue).toFixed(2)}</strong>
            </span>
            <span>
              Avg Duration:{' '}
              <strong className="text-charcoal">
                {ordersQuery.data.averageProcessingMinutes !== null
                  ? `${ordersQuery.data.averageProcessingMinutes} min`
                  : '—'}
              </strong>
            </span>
          </div>
        )}
      </div>

      {/* Charts */}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <CardHeader className="pb-2">
            <CardTitle className="text-base">Orders Over Time</CardTitle>
            <CardDescription className="text-xs">
              Daily order volume ({startDate} to {endDate})
            </CardDescription>
          </CardHeader>
          <CardContent>
            {ordersQuery.isLoading ? (
              <Skeleton className="h-40 w-full" />
            ) : (
              <BarTrendChart
                title="Orders over time"
                data={(ordersQuery.data?.ordersOverTime ?? []).map((b) => ({
                  label: b.date,
                  value: b.count,
                }))}
              />
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-2">
            <CardTitle className="text-base">Revenue Over Time (SUCCEEDED Only)</CardTitle>
            <CardDescription className="text-xs">
              Excludes PENDING and FAILED payments
            </CardDescription>
          </CardHeader>
          <CardContent>
            {revenueQuery.isLoading ? (
              <Skeleton className="h-40 w-full" />
            ) : (
              <BarTrendChart
                title="Revenue over time"
                barColorClass="bg-success"
                data={(revenueQuery.data?.revenueOverTime ?? []).map((b) => ({
                  label: b.date,
                  value: Number(b.amount),
                  formattedValue: `₹${Number(b.amount).toFixed(0)}`,
                }))}
              />
            )}
          </CardContent>
        </Card>
      </div>

      {/* Distribution Breakdown */}
      {summary && (
        <div className="grid gap-4 lg:grid-cols-2">
          <Card>
            <CardHeader className="pb-2">
              <CardTitle className="text-base">Orders by Status</CardTitle>
            </CardHeader>
            <CardContent>
              <DistributionBarList
                items={Object.entries(summary.ordersByStatus)
                  .filter(([, count]) => count > 0)
                  .map(([label, value]) => ({ label, value }))}
              />
            </CardContent>
          </Card>

          <Card>
            <CardHeader className="pb-2">
              <CardTitle className="text-base">Payment Totals by Status</CardTitle>
            </CardHeader>
            <CardContent>
              <DistributionBarList
                items={Object.entries(summary.paymentTotalsByStatus)
                  .filter(([, amount]) => Number(amount) > 0)
                  .map(([label, amount]) => ({
                    label,
                    value: Number(amount),
                    formattedValue: `₹${Number(amount).toFixed(2)}`,
                  }))}
              />
            </CardContent>
          </Card>
        </div>
      )}

      {/* Live Infrastructure Cards */}
      <div className="grid gap-4 md:grid-cols-3">
        <Card>
          <CardHeader className="pb-3">
            <div className="flex items-center justify-between">
              <Server className="h-4 w-4 text-brand-text" aria-hidden="true" />
              {healthQuery.isLoading ? (
                <Skeleton className="h-5 w-16" />
              ) : (
                renderStatusBadge(healthQuery.data?.status ?? 'DOWN')
              )}
            </div>
            <CardTitle className="pt-2">Backend API</CardTitle>
            <CardDescription className="font-mono text-xs">GET /api/health</CardDescription>
          </CardHeader>
          <CardContent className="text-xs text-muted-foreground">
            Service: <span className="font-mono text-charcoal">{healthQuery.data?.service ?? '—'}</span>
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-3">
            <div className="flex items-center justify-between">
              <Database className="h-4 w-4 text-brand-text" aria-hidden="true" />
              {depsQuery.isLoading ? (
                <Skeleton className="h-5 w-16" />
              ) : (
                renderStatusBadge(depsQuery.data?.postgresql.status)
              )}
            </div>
            <CardTitle className="pt-2">PostgreSQL</CardTitle>
            <CardDescription className="font-mono text-xs">tomato_live database</CardDescription>
          </CardHeader>
          <CardContent className="flex items-center justify-between text-xs text-muted-foreground">
            <span>PostGIS extension</span>
            {depsQuery.isLoading ? (
              <Skeleton className="h-4 w-20" />
            ) : (
              renderStatusBadge(depsQuery.data?.postgresql.postgis ?? 'UNKNOWN')
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="pb-3">
            <div className="flex items-center justify-between">
              <Layers className="h-4 w-4 text-brand-text" aria-hidden="true" />
              {depsQuery.isLoading ? (
                <Skeleton className="h-5 w-16" />
              ) : (
                renderStatusBadge(depsQuery.data?.redis.status)
              )}
            </div>
            <CardTitle className="pt-2">Redis</CardTitle>
            <CardDescription className="font-mono text-xs">GEO, Streams &amp; Pub/Sub</CardDescription>
          </CardHeader>
          <CardContent className="flex items-center gap-1.5 text-xs text-muted-foreground">
            <Users className="h-3.5 w-3.5" aria-hidden="true" />
            {depsQuery.data?.redis.reason
              ? `Detail: ${depsQuery.data.redis.reason}`
              : 'Live operational dependency'}
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
