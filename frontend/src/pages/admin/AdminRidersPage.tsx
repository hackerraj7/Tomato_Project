import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bike, ShieldCheck, ShieldOff } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ErrorState } from '@/components/common/ErrorState';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import {
  fetchAdminRiders,
  updateAdminRiderSuspension,
  updateAdminRiderVerification,
} from '@/services/admin-analytics.service';
import { useUiStore } from '@/stores/ui.store';
import type { RiderDto } from '@/types/rider';

export function AdminRidersPage() {
  const qc = useQueryClient();
  const addToast = useUiStore((s) => s.addToast);
  const [suspendTarget, setSuspendTarget] = useState<RiderDto | null>(null);

  const query = useQuery({
    queryKey: ['admin', 'riders'],
    queryFn: () => fetchAdminRiders({ page: 0, size: 50 }),
  });

  const verifyMutation = useMutation({
    mutationFn: ({ id, status }: { id: string; status: 'VERIFIED' | 'REJECTED' }) =>
      updateAdminRiderVerification(id, status),
    onSuccess: (r) => {
      void qc.invalidateQueries({ queryKey: ['admin', 'riders'] });
      addToast({ variant: 'success', title: `Rider marked ${r.verificationStatus}` });
    },
  });

  const suspendMutation = useMutation({
    mutationFn: ({ id, suspended }: { id: string; suspended: boolean }) =>
      updateAdminRiderSuspension(id, suspended),
    onSuccess: (r) => {
      setSuspendTarget(null);
      void qc.invalidateQueries({ queryKey: ['admin', 'riders'] });
      addToast({
        variant: 'info',
        title: r.availabilityStatus === 'SUSPENDED' ? 'Rider suspended' : 'Rider reactivated',
      });
    },
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Fleet &amp; Riders</h1>
        <p className="text-sm text-muted-foreground">
          Manage identity verification, availability, capacity, and account suspension (precise GPS
          is omitted from summary tables).
        </p>
      </div>

      {query.isLoading ? (
        <Skeleton className="h-64 w-full rounded-xl" />
      ) : query.isError ? (
        <ErrorState
          title="Unable to load riders"
          message="Verify ADMIN access and backend availability."
          onRetry={() => void query.refetch()}
        />
      ) : !query.data || query.data.content.length === 0 ? (
        <EmptyState
          icon={Bike}
          title="No riders onboarded"
          description="Registered riders who complete their vehicle profile will appear here."
        />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full min-w-[760px] text-left text-xs">
            <thead>
              <tr className="border-b border-border bg-muted/40 font-semibold text-muted-foreground">
                <th scope="col" className="px-4 py-3">Rider</th>
                <th scope="col" className="px-4 py-3">Vehicle</th>
                <th scope="col" className="px-4 py-3">Verification</th>
                <th scope="col" className="px-4 py-3">Availability</th>
                <th scope="col" className="px-4 py-3">Capacity</th>
                <th scope="col" className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {query.data.content.map((rider) => (
                <tr key={rider.id} className="hover:bg-warm/40">
                  <td className="px-4 py-3">
                    <p className="font-semibold text-charcoal">{rider.fullName}</p>
                    <p className="text-[11px] text-muted-foreground">{rider.email}</p>
                  </td>
                  <td className="px-4 py-3">
                    {rider.vehicleType} · <span className="font-mono">{rider.vehicleRegistrationNumber}</span>
                  </td>
                  <td className="px-4 py-3">
                    <Badge
                      variant={
                        rider.verificationStatus === 'VERIFIED'
                          ? 'success'
                          : rider.verificationStatus === 'REJECTED'
                            ? 'destructive'
                            : 'warning'
                      }
                    >
                      {rider.verificationStatus}
                    </Badge>
                  </td>
                  <td className="px-4 py-3">
                    <Badge
                      variant={
                        rider.effectiveAvailabilityStatus === 'AVAILABLE'
                          ? 'success'
                          : rider.effectiveAvailabilityStatus === 'SUSPENDED'
                            ? 'destructive'
                            : 'neutral'
                      }
                    >
                      {rider.effectiveAvailabilityStatus}
                    </Badge>
                  </td>
                  <td className="px-4 py-3 tabular-nums">
                    {rider.activeOrderCount} / {rider.maxOrderCapacity}
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex items-center gap-1.5">
                      {rider.verificationStatus !== 'VERIFIED' && (
                        <Button
                          size="sm"
                          variant="outline"
                          disabled={verifyMutation.isPending}
                          onClick={() => verifyMutation.mutate({ id: rider.id, status: 'VERIFIED' })}
                        >
                          <ShieldCheck className="h-3.5 w-3.5" aria-hidden="true" />
                          Verify
                        </Button>
                      )}
                      <Button
                        size="sm"
                        variant={rider.availabilityStatus === 'SUSPENDED' ? 'outline' : 'ghost'}
                        onClick={() => setSuspendTarget(rider)}
                      >
                        <ShieldOff className="h-3.5 w-3.5" aria-hidden="true" />
                        {rider.availabilityStatus === 'SUSPENDED' ? 'Reactivate' : 'Suspend'}
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(suspendTarget)}
        onOpenChange={(open) => {
          if (!open) setSuspendTarget(null);
        }}
        title={
          suspendTarget?.availabilityStatus === 'SUSPENDED'
            ? `Reactivate ${suspendTarget?.fullName}?`
            : `Suspend ${suspendTarget?.fullName}?`
        }
        description={
          suspendTarget?.availabilityStatus === 'SUSPENDED'
            ? 'The rider will return to OFFLINE status and may go online after granting GPS access.'
            : 'Suspended riders are immediately removed from dispatch eligibility and blocked from going online.'
        }
        confirmLabel={suspendTarget?.availabilityStatus === 'SUSPENDED' ? 'Reactivate' : 'Suspend'}
        destructive={suspendTarget?.availabilityStatus !== 'SUSPENDED'}
        isLoading={suspendMutation.isPending}
        onConfirm={() => {
          if (!suspendTarget) return;
          suspendMutation.mutate({
            id: suspendTarget.id,
            suspended: suspendTarget.availabilityStatus !== 'SUSPENDED',
          });
        }}
      />
    </div>
  );
}
