import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, MessageSquare } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { fetchAdminSupportSummaries } from '@/services/admin-analytics.service';

export function AdminSupportPage() {
  const query = useQuery({
    queryKey: ['admin', 'support-summaries'],
    queryFn: () => fetchAdminSupportSummaries(0, 30),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Support Oversight</h1>
        <p className="text-sm text-muted-foreground">
          Conversation summaries and human-support escalations (private message bodies remain
          hidden; access is audit-logged).
        </p>
      </div>

      {query.isLoading ? (
        <Skeleton className="h-56 w-full rounded-xl" />
      ) : query.isError ? (
        <ErrorState
          title="Unable to load support summaries"
          message="Try again shortly."
          onRetry={() => void query.refetch()}
        />
      ) : !query.data || query.data.content.length === 0 ? (
        <EmptyState
          icon={MessageSquare}
          title="No support conversations yet"
          description="Escalations and customer AI support sessions will appear here."
        />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full min-w-[660px] text-left text-xs">
            <thead>
              <tr className="border-b border-border bg-muted/40 font-semibold text-muted-foreground">
                <th scope="col" className="px-4 py-3">Topic</th>
                <th scope="col" className="px-4 py-3">Intent</th>
                <th scope="col" className="px-4 py-3">Escalation</th>
                <th scope="col" className="px-4 py-3">Order Ref</th>
                <th scope="col" className="px-4 py-3">Updated</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {query.data.content.map((c) => (
                <tr key={c.id} className="hover:bg-warm/40">
                  <td className="px-4 py-3 font-medium text-charcoal">{c.title}</td>
                  <td className="px-4 py-3">
                    <Badge variant="neutral">{c.lastIntent ?? 'UNKNOWN'}</Badge>
                  </td>
                  <td className="px-4 py-3">
                    {c.requiresHumanSupport ? (
                      <Badge variant="warning">
                        <AlertTriangle className="h-3 w-3" aria-hidden="true" />
                        Needs Human
                      </Badge>
                    ) : (
                      <span className="text-muted-foreground">Resolved / AI</span>
                    )}
                  </td>
                  <td className="px-4 py-3 font-mono text-[11px] text-muted-foreground">
                    {c.orderId ? c.orderId.slice(0, 8) : '—'}
                  </td>
                  <td className="px-4 py-3 text-muted-foreground">
                    {new Date(c.updatedAt).toLocaleString()}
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
