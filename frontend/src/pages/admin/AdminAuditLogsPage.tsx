import { useQuery } from '@tanstack/react-query';
import { ShieldCheck } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { fetchAdminAuditLogs } from '@/services/admin-analytics.service';

export function AdminAuditLogsPage() {
  const query = useQuery({
    queryKey: ['admin', 'audit-logs'],
    queryFn: () => fetchAdminAuditLogs(0, 40),
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Audit Logs</h1>
        <p className="text-sm text-muted-foreground">
          Immutable log of approvals, rejections, suspensions, and sensitive admin operations.
        </p>
      </div>

      {query.isLoading ? (
        <Skeleton className="h-56 w-full rounded-xl" />
      ) : query.isError ? (
        <ErrorState
          title="Unable to load audit logs"
          message="Try again shortly."
          onRetry={() => void query.refetch()}
        />
      ) : !query.data || query.data.content.length === 0 ? (
        <EmptyState
          icon={ShieldCheck}
          title="No audit events yet"
          description="Administrative actions will be recorded here automatically."
        />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full min-w-[680px] text-left text-xs">
            <thead>
              <tr className="border-b border-border bg-muted/40 font-semibold text-muted-foreground">
                <th scope="col" className="px-4 py-3">Action</th>
                <th scope="col" className="px-4 py-3">Target</th>
                <th scope="col" className="px-4 py-3">Reason</th>
                <th scope="col" className="px-4 py-3">Timestamp</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {query.data.content.map((a) => (
                <tr key={a.id} className="hover:bg-warm/40">
                  <td className="px-4 py-3">
                    <Badge variant="neutral">{a.actionType}</Badge>
                  </td>
                  <td className="px-4 py-3 font-mono text-[11px] text-charcoal">
                    {a.targetEntity} {a.targetId ? `· ${a.targetId.slice(0, 8)}` : ''}
                  </td>
                  <td className="px-4 py-3 text-muted-foreground">{a.reason || '—'}</td>
                  <td className="px-4 py-3 text-muted-foreground">
                    {new Date(a.createdAt).toLocaleString()}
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
