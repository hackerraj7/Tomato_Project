import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  Loader2,
  PauseCircle,
  PlayCircle,
  XCircle,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { ApprovalStatusBadge } from '@/components/restaurant/ApprovalStatusBadge';
import { FoodTypeBadge } from '@/components/restaurant/FoodTypeBadge';
import {
  useAdminActiveMutation,
  useAdminApprovalMutation,
  useAdminRestaurantDetail,
} from '@/hooks/useRestaurant';
import { useUiStore } from '@/stores/ui.store';
import type { ApprovalStatus } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';

export function AdminRestaurantDetailPage() {
  const { id } = useParams<{ id: string }>();
  const { data, isLoading, isError, refetch } = useAdminRestaurantDetail(id);
  const approvalMutation = useAdminApprovalMutation();
  const activeMutation = useAdminActiveMutation();
  const addToast = useUiStore((s) => s.addToast);
  const [notes, setNotes] = useState('');

  if (isLoading) return <Skeleton className="h-96 w-full" />;
  if (isError || !data) {
    return (
      <ErrorState
        title="Restaurant not found"
        message="Unable to load restaurant details."
        onRetry={() => void refetch()}
      />
    );
  }

  const { restaurant, categoryCount, menuItemCount, menuItems, auditLogs } = data;

  const handleApproval = async (approvalStatus: ApprovalStatus) => {
    try {
      await approvalMutation.mutateAsync({
        id: restaurant.id,
        approvalStatus,
        notes: notes.trim() || undefined,
      });
      setNotes('');
      addToast({
        variant: 'success',
        title: `Status changed to ${approvalStatus}`,
        description: restaurant.restaurantName,
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Action failed', description: apiErr.message });
    }
  };

  const handleToggleActive = async () => {
    try {
      await activeMutation.mutateAsync({
        id: restaurant.id,
        isActive: !restaurant.isActive,
        reason: notes.trim() || undefined,
      });
      setNotes('');
      addToast({
        variant: 'success',
        title: restaurant.isActive ? 'Restaurant deactivated' : 'Restaurant reactivated',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Action failed', description: apiErr.message });
    }
  };

  const busy = approvalMutation.isPending || activeMutation.isPending;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Button variant="ghost" size="icon" asChild aria-label="Back to restaurants list">
            <Link to="/admin/restaurants">
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            </Link>
          </Button>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-xl font-bold tracking-tight text-charcoal">
                {restaurant.restaurantName}
              </h1>
              <ApprovalStatusBadge status={restaurant.approvalStatus} />
            </div>
            <p className="text-sm text-muted-foreground">
              {restaurant.city}, {restaurant.state} · {restaurant.email}
            </p>
          </div>
        </div>
        <Badge variant={restaurant.isActive ? 'success' : 'neutral'}>
          {restaurant.isActive ? 'Active' : 'Inactive'}
        </Badge>
      </div>

      {/* Review Controls */}
      <Card>
        <CardHeader>
          <CardTitle>Moderation &amp; Approval Controls</CardTitle>
          <CardDescription>Every decision is written to the restaurant audit log.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <div>
            <label htmlFor="admin-notes" className="mb-1.5 block text-xs font-medium text-charcoal">
              Reviewer note / reason (optional)
            </label>
            <Input
              id="admin-notes"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              placeholder="e.g. Verified FSSAI & address, or reason for suspension..."
            />
          </div>

          <div className="flex flex-wrap gap-2">
            <Button
              size="sm"
              disabled={busy}
              onClick={() => void handleApproval('APPROVED')}
            >
              {busy ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
              ) : (
                <CheckCircle2 className="h-3.5 w-3.5" aria-hidden="true" />
              )}
              Approve
            </Button>
            <Button
              variant="outline"
              size="sm"
              disabled={busy}
              onClick={() => void handleApproval('REJECTED')}
            >
              <XCircle className="h-3.5 w-3.5 text-destructive" aria-hidden="true" />
              Reject
            </Button>
            <Button
              variant="destructive"
              size="sm"
              disabled={busy}
              onClick={() => void handleApproval('SUSPENDED')}
            >
              <PauseCircle className="h-3.5 w-3.5" aria-hidden="true" />
              Suspend
            </Button>
            <Button
              variant="outline"
              size="sm"
              disabled={busy}
              onClick={() => void handleToggleActive()}
            >
              <PlayCircle className="h-3.5 w-3.5" aria-hidden="true" />
              {restaurant.isActive ? 'Deactivate' : 'Reactivate'}
            </Button>
          </div>
        </CardContent>
      </Card>

      <div className="grid gap-4 md:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle>Store Details</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2 text-xs">
            <p><span className="text-muted-foreground">Address:</span> {restaurant.addressLine}, {restaurant.city}, {restaurant.state} {restaurant.postalCode}</p>
            <p><span className="text-muted-foreground">Phone:</span> {restaurant.phoneNumber}</p>
            <p><span className="text-muted-foreground">Cuisines:</span> {restaurant.cuisineTypes.join(', ') || '—'}</p>
            <p><span className="text-muted-foreground">Avg prep time:</span> {restaurant.averagePreparationMinutes} mins</p>
            <p><span className="text-muted-foreground">Minimum order:</span> ₹{Number(restaurant.minimumOrderAmount).toFixed(2)}</p>
            <p><span className="text-muted-foreground">Categories / Items:</span> {categoryCount} / {menuItemCount}</p>
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle>Audit History</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2 text-xs">
            {auditLogs.length === 0 ? (
              <p className="text-muted-foreground">No moderation actions recorded yet.</p>
            ) : (
              auditLogs.map((log) => (
                <div key={log.id} className="rounded-lg border border-border bg-warm/50 p-2.5">
                  <p className="font-semibold text-charcoal">
                    {log.action}: {log.previousStatus ?? '—'} → {log.newStatus ?? '—'}
                  </p>
                  {log.reason && <p className="mt-0.5 text-muted-foreground">{log.reason}</p>}
                  <p className="mt-0.5 text-[11px] text-muted-foreground">
                    {new Date(log.createdAt).toLocaleString()}
                  </p>
                </div>
              ))
            )}
          </CardContent>
        </Card>
      </div>

      {/* Menu Preview */}
      <Card>
        <CardHeader>
          <CardTitle>Submitted Menu ({menuItems.length})</CardTitle>
        </CardHeader>
        <CardContent className="overflow-x-auto p-0">
          {menuItems.length === 0 ? (
            <p className="p-5 text-xs text-muted-foreground">No active menu items added yet.</p>
          ) : (
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-y border-border bg-muted/40 font-semibold text-muted-foreground">
                  <th scope="col" className="px-5 py-2.5">Item</th>
                  <th scope="col" className="px-5 py-2.5">Category</th>
                  <th scope="col" className="px-5 py-2.5">Type</th>
                  <th scope="col" className="px-5 py-2.5">Price</th>
                  <th scope="col" className="px-5 py-2.5">Stock</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {menuItems.map((item) => (
                  <tr key={item.id}>
                    <td className="px-5 py-3 font-medium text-charcoal">{item.itemName}</td>
                    <td className="px-5 py-3 text-muted-foreground">{item.categoryName}</td>
                    <td className="px-5 py-3"><FoodTypeBadge foodType={item.foodType} /></td>
                    <td className="px-5 py-3 font-medium tabular-nums">₹{Number(item.price).toFixed(2)}</td>
                    <td className="px-5 py-3">
                      <Badge variant={item.isAvailable ? 'success' : 'neutral'}>
                        {item.isAvailable ? 'Available' : 'Unavailable'}
                      </Badge>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
