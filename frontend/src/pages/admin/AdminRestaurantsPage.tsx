import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ChevronLeft, ChevronRight, Eye, Search, Store } from 'lucide-react';
import { Input } from '@/components/ui/input';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { ApprovalStatusBadge } from '@/components/restaurant/ApprovalStatusBadge';
import { useAdminRestaurants } from '@/hooks/useRestaurant';
import type { ApprovalStatus } from '@/types/restaurant';

export function AdminRestaurantsPage() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [city, setCity] = useState('');
  const [approvalStatus, setApprovalStatus] = useState<ApprovalStatus | ''>('');

  const { data, isLoading, isError, refetch } = useAdminRestaurants({
    page,
    size: 15,
    approvalStatus,
    city,
    search,
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Partner Restaurants</h1>
        <p className="text-sm text-muted-foreground">
          Review restaurant applications, approve or reject storefronts, and suspend non-compliant
          kitchens.
        </p>
      </div>

      <div className="grid gap-3 rounded-xl border border-border bg-white p-4 sm:grid-cols-3">
        <div className="relative">
          <label htmlFor="admin-rest-search" className="visually-hidden">
            Search restaurants
          </label>
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            id="admin-rest-search"
            type="search"
            placeholder="Search name, email, or city..."
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            className="pl-9"
          />
        </div>

        <Input
          aria-label="Filter by city"
          placeholder="Filter by exact city..."
          value={city}
          onChange={(e) => {
            setCity(e.target.value);
            setPage(0);
          }}
        />

        <select
          aria-label="Filter by approval status"
          value={approvalStatus}
          onChange={(e) => {
            setApprovalStatus(e.target.value as ApprovalStatus | '');
            setPage(0);
          }}
          className="h-10 rounded-lg border border-input bg-white px-3 text-sm text-charcoal"
        >
          <option value="">All approval statuses</option>
          <option value="PENDING">Pending</option>
          <option value="APPROVED">Approved</option>
          <option value="REJECTED">Rejected</option>
          <option value="SUSPENDED">Suspended</option>
        </select>
      </div>

      {isLoading ? (
        <Skeleton className="h-72 w-full" />
      ) : isError ? (
        <ErrorState
          title="Unable to load restaurants"
          message="Ensure the backend API is running and you are signed in as ADMIN."
          onRetry={() => void refetch()}
        />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={Store}
          title="No matching restaurants"
          description="Restaurant applications submitted by owners will appear here for review."
        />
      ) : (
        <div className="space-y-4">
          <div className="overflow-x-auto rounded-xl border border-border bg-white">
            <table className="w-full min-w-[720px] text-left text-sm">
              <thead>
                <tr className="border-b border-border bg-muted/40 text-xs font-semibold text-muted-foreground">
                  <th scope="col" className="px-4 py-3">Restaurant</th>
                  <th scope="col" className="px-4 py-3">City</th>
                  <th scope="col" className="px-4 py-3">Cuisines</th>
                  <th scope="col" className="px-4 py-3">Approval</th>
                  <th scope="col" className="px-4 py-3">Storefront</th>
                  <th scope="col" className="px-4 py-3 text-right">Review</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {data.content.map((r) => (
                  <tr key={r.id} className="hover:bg-warm/40">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-charcoal">{r.restaurantName}</p>
                      <p className="text-xs text-muted-foreground">{r.email}</p>
                    </td>
                    <td className="px-4 py-3 text-xs text-charcoal">
                      {r.city}, {r.state}
                    </td>
                    <td className="px-4 py-3 text-xs text-muted-foreground">
                      {r.cuisineTypes.join(', ') || '—'}
                    </td>
                    <td className="px-4 py-3">
                      <ApprovalStatusBadge status={r.approvalStatus} />
                    </td>
                    <td className="px-4 py-3">
                      <Badge variant={r.isOpen ? 'success' : 'neutral'}>
                        {r.isOpen ? 'Open' : 'Closed'}
                      </Badge>
                    </td>
                    <td className="px-4 py-3 text-right">
                      <Button variant="outline" size="sm" asChild>
                        <Link to={`/admin/restaurants/${r.id}`}>
                          <Eye className="h-3.5 w-3.5" aria-hidden="true" />
                          Inspect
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
                Page {data.page + 1} of {data.totalPages} ({data.totalElements} restaurants)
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
