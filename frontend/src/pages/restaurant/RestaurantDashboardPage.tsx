import { Link } from 'react-router-dom';
import {
  ArrowRight,
  BookOpen,
  CheckCircle2,
  ClipboardList,
  Clock,
  FolderKanban,
  Plus,
  Store,
  XCircle,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { ApprovalStatusBadge } from '@/components/restaurant/ApprovalStatusBadge';
import { useMyRestaurantSummary } from '@/hooks/useRestaurant';

export function RestaurantDashboardPage() {
  const { data: summary, isLoading, isError, refetch } = useMyRestaurantSummary();

  if (isLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-10 w-64" />
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[1, 2, 3, 4].map((i) => (
            <Skeleton key={i} className="h-28 w-full" />
          ))}
        </div>
      </div>
    );
  }

  if (isError || !summary) {
    return (
      <ErrorState
        title="Unable to load kitchen summary"
        message="Check that the backend API is running and try again."
        onRetry={() => void refetch()}
      />
    );
  }

  if (!summary.hasRestaurantProfile) {
    return (
      <div className="space-y-6">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">Welcome to Kitchen Console</h1>
          <p className="text-sm text-muted-foreground">
            Complete your restaurant profile to unlock menu management and submit for approval.
          </p>
        </div>

        <EmptyState
          icon={Store}
          phaseBadge="Step 1 of Onboarding"
          title="No restaurant profile created yet"
          description="Set up your restaurant name, contact info, address, cuisines, logo, and preparation time so administrators can review and approve your storefront."
          action={
            <Button asChild>
              <Link to="/restaurant/profile">
                <Plus className="h-4 w-4" aria-hidden="true" />
                Create restaurant profile
              </Link>
            </Button>
          }
        />
      </div>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-xl font-bold tracking-tight text-charcoal">Kitchen Dashboard</h1>
            <ApprovalStatusBadge status={summary.approvalStatus} />
          </div>
          <p className="mt-0.5 text-sm text-muted-foreground">
            Real-time catalogue counts and storefront readiness pulled from PostgreSQL.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button variant="outline" asChild>
            <Link to="/restaurant/hours">
              <Clock className="h-4 w-4" aria-hidden="true" />
              Hours
            </Link>
          </Button>
          <Button asChild>
            <Link to="/restaurant/menu/new">
              <Plus className="h-4 w-4" aria-hidden="true" />
              Add menu item
            </Link>
          </Button>
        </div>
      </div>

      {/* Real API Stats Grid */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card>
          <CardContent className="p-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Profile completion</span>
              <Store className="h-4 w-4 text-brand-text" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold text-charcoal">
              {summary.profileCompletionPercent}%
            </p>
            <div className="mt-2 h-1.5 w-full overflow-hidden rounded-full bg-muted">
              <div
                className="h-full bg-brand-hover transition-all"
                style={{ width: `${summary.profileCompletionPercent}%` }}
              />
            </div>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="p-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Menu items</span>
              <BookOpen className="h-4 w-4 text-brand-text" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold text-charcoal">{summary.totalMenuItems}</p>
            <p className="mt-1 text-xs text-muted-foreground">
              Across {summary.totalCategories} categor{summary.totalCategories === 1 ? 'y' : 'ies'}
            </p>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="p-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Available now</span>
              <CheckCircle2 className="h-4 w-4 text-success" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold text-charcoal">{summary.availableMenuItems}</p>
            <p className="mt-1 text-xs text-muted-foreground">Orderable when open</p>
          </CardContent>
        </Card>

        <Card>
          <CardContent className="p-5">
            <div className="flex items-center justify-between text-xs font-medium text-muted-foreground">
              <span>Unavailable</span>
              <XCircle className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
            </div>
            <p className="mt-2 text-2xl font-bold text-charcoal">{summary.unavailableMenuItems}</p>
            <p className="mt-1 text-xs text-muted-foreground">Marked out of stock</p>
          </CardContent>
        </Card>
      </div>

      {/* Quick Operational Links */}
      <div className="grid gap-4 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <FolderKanban className="h-4 w-4 text-brand-text" aria-hidden="true" />
              Catalogue Management
            </CardTitle>
            <CardDescription>
              Organize dishes by category, pricing, dietary type, and real-time availability.
            </CardDescription>
          </CardHeader>
          <CardContent className="flex flex-wrap gap-2">
            <Button variant="outline" size="sm" asChild>
              <Link to="/restaurant/menu">
                Manage Menu Items
                <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            </Button>
            <Button variant="outline" size="sm" asChild>
              <Link to="/restaurant/categories">Manage Categories</Link>
            </Button>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle className="flex items-center gap-2">
              <ClipboardList className="h-4 w-4 text-brand-text" aria-hidden="true" />
              Kitchen Orders Queue
            </CardTitle>
            <CardDescription>
              Review incoming paid orders, accept or reject with a reason, update preparation stages,
              and mark dishes ready for rider pickup.
            </CardDescription>
          </CardHeader>
          <CardContent>
            <Button variant="outline" size="sm" asChild>
              <Link to="/restaurant/orders">
                Open kitchen orders
                <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            </Button>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
