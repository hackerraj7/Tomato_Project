import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { Search, Users } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { fetchAdminCustomers } from '@/services/admin-analytics.service';

export function AdminCustomersPage() {
  const [search, setSearch] = useState('');
  const query = useQuery({
    queryKey: ['admin', 'customers', search],
    queryFn: () => fetchAdminCustomers({ search, page: 0, size: 30 }),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Customers</h1>
        <p className="text-sm text-muted-foreground">
          Registered customer accounts and order history counts (no secrets or password hashes).
        </p>
      </div>

      <div className="relative max-w-xs">
        <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" aria-hidden="true" />
        <input
          type="search"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          placeholder="Search name or email..."
          className="h-9 w-full rounded-lg border border-input bg-white pl-9 pr-3 text-sm"
        />
      </div>

      {query.isLoading ? (
        <Skeleton className="h-56 w-full rounded-xl" />
      ) : query.isError ? (
        <ErrorState
          title="Unable to load customers"
          message="Try again shortly."
          onRetry={() => void query.refetch()}
        />
      ) : !query.data || query.data.content.length === 0 ? (
        <EmptyState icon={Users} title="No customers found" description="No registered customer accounts match your search." />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full min-w-[640px] text-left text-xs">
            <thead>
              <tr className="border-b border-border bg-muted/40 font-semibold text-muted-foreground">
                <th scope="col" className="px-4 py-3">Customer</th>
                <th scope="col" className="px-4 py-3">Phone</th>
                <th scope="col" className="px-4 py-3">Status</th>
                <th scope="col" className="px-4 py-3 text-right">Orders</th>
                <th scope="col" className="px-4 py-3">Joined</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {query.data.content.map((c) => (
                <tr key={c.id} className="hover:bg-warm/40">
                  <td className="px-4 py-3">
                    <p className="font-semibold text-charcoal">{c.fullName}</p>
                    <p className="text-[11px] text-muted-foreground">{c.email}</p>
                  </td>
                  <td className="px-4 py-3 text-muted-foreground">{c.phoneNumber || '—'}</td>
                  <td className="px-4 py-3">
                    <Badge variant={c.accountStatus === 'ACTIVE' ? 'success' : 'warning'}>
                      {c.accountStatus}
                    </Badge>
                  </td>
                  <td className="px-4 py-3 text-right font-semibold tabular-nums">{c.orderCount}</td>
                  <td className="px-4 py-3 text-muted-foreground">
                    {new Date(c.createdAt).toLocaleDateString()}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
