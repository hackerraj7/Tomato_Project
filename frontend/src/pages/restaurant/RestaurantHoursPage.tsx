import { useEffect, useState } from 'react';
import { Copy, Loader2, Save } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { useMyOperatingHours, useUpdateOperatingHours } from '@/hooks/useRestaurant';
import { useUiStore } from '@/stores/ui.store';
import { DAYS_OF_WEEK, type DayOfWeek, type OperatingHourEntry } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';

function formatDay(day: DayOfWeek): string {
  return day.charAt(0) + day.slice(1).toLowerCase();
}

function buildInitialSchedule(): OperatingHourEntry[] {
  return DAYS_OF_WEEK.map((day) => ({
    dayOfWeek: day,
    openingTime: '10:00',
    closingTime: '22:30',
    isClosed: false,
    isOvernight: false,
  }));
}

export function RestaurantHoursPage() {
  const { data: hours, isLoading, isError, refetch } = useMyOperatingHours();
  const saveMutation = useUpdateOperatingHours();
  const addToast = useUiStore((s) => s.addToast);
  const [schedule, setSchedule] = useState<OperatingHourEntry[]>(buildInitialSchedule);

  useEffect(() => {
    if (hours && hours.length > 0) {
      setSchedule(
        hours.map((h) => ({
          ...h,
          openingTime: h.openingTime ? h.openingTime.slice(0, 5) : '10:00',
          closingTime: h.closingTime ? h.closingTime.slice(0, 5) : '22:30',
        })),
      );
    }
  }, [hours]);

  const updateRow = (day: DayOfWeek, patch: Partial<OperatingHourEntry>) => {
    setSchedule((prev) =>
      prev.map((row) => {
        if (row.dayOfWeek !== day) return row;
        const next = { ...row, ...patch };
        next.isOvernight =
          !next.isClosed &&
          Boolean(next.openingTime && next.closingTime && next.closingTime < next.openingTime);
        return next;
      }),
    );
  };

  const handleCopyMondayToAll = () => {
    const monday = schedule[0];
    if (!monday) return;
    setSchedule((prev) =>
      prev.map((row) => ({
        ...row,
        openingTime: monday.openingTime,
        closingTime: monday.closingTime,
        isClosed: monday.isClosed,
        isOvernight: monday.isOvernight,
      })),
    );
    addToast({
      variant: 'info',
      title: 'Schedule copied',
      description: "Monday's hours were copied to all seven days. Click Save to apply.",
    });
  };

  const handleSave = async () => {
    try {
      await saveMutation.mutateAsync(
        schedule.map((row) => ({
          dayOfWeek: row.dayOfWeek,
          openingTime: row.isClosed ? null : row.openingTime,
          closingTime: row.isClosed ? null : row.closingTime,
          isClosed: row.isClosed,
          isOvernight: row.isOvernight,
        })),
      );
      addToast({
        variant: 'success',
        title: 'Operating hours saved',
        description: 'Your weekly kitchen schedule has been updated.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to save hours',
        description: apiErr.message || 'Check for invalid or identical open/close times.',
      });
    }
  };

  if (isLoading) {
    return <Skeleton className="h-96 w-full" />;
  }

  if (isError) {
    return (
      <ErrorState
        title="Create your restaurant profile first"
        message="Operating hours are attached to your restaurant profile."
        onRetry={() => void refetch()}
      />
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">Operating Hours</h1>
          <p className="text-sm text-muted-foreground">
            Configure daily kitchen schedules. Closing times earlier than opening times are treated
            as overnight shifts.
          </p>
        </div>
        <div className="flex items-center gap-2">
          <Button variant="outline" size="sm" onClick={handleCopyMondayToAll}>
            <Copy className="h-3.5 w-3.5" aria-hidden="true" />
            Copy Monday to all
          </Button>
          <Button size="sm" disabled={saveMutation.isPending} onClick={() => void handleSave()}>
            {saveMutation.isPending ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
            ) : (
              <Save className="h-3.5 w-3.5" aria-hidden="true" />
            )}
            Save schedule
          </Button>
        </div>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>Weekly Schedule</CardTitle>
          <CardDescription>
            Use the header Open/Closed toggle separately for immediate manual overrides.
          </CardDescription>
        </CardHeader>
        <CardContent className="divide-y divide-border p-0">
          {schedule.map((row) => (
            <div
              key={row.dayOfWeek}
              className="flex flex-col gap-3 px-5 py-3.5 sm:flex-row sm:items-center sm:justify-between"
            >
              <div className="flex items-center gap-2.5 sm:w-44">
                <span className="text-sm font-semibold text-charcoal">
                  {formatDay(row.dayOfWeek)}
                </span>
                {row.isOvernight && <Badge variant="warning">Overnight</Badge>}
                {row.isClosed && <Badge variant="neutral">Closed</Badge>}
              </div>

              <div className="flex flex-wrap items-center gap-3">
                <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-medium text-muted-foreground">
                  <input
                    type="checkbox"
                    checked={row.isClosed}
                    onChange={(e) => updateRow(row.dayOfWeek, { isClosed: e.target.checked })}
                    className="h-4 w-4 rounded border-input accent-brand"
                  />
                  Closed
                </label>

                {!row.isClosed && (
                  <div className="flex items-center gap-2">
                    <input
                      type="time"
                      aria-label={`${formatDay(row.dayOfWeek)} opening time`}
                      value={row.openingTime ?? '10:00'}
                      onChange={(e) => updateRow(row.dayOfWeek, { openingTime: e.target.value })}
                      className="h-9 rounded-lg border border-input bg-white px-2.5 text-sm text-charcoal"
                    />
                    <span className="text-xs text-muted-foreground">to</span>
                    <input
                      type="time"
                      aria-label={`${formatDay(row.dayOfWeek)} closing time`}
                      value={row.closingTime ?? '22:30'}
                      onChange={(e) => updateRow(row.dayOfWeek, { closingTime: e.target.value })}
                      className="h-9 rounded-lg border border-input bg-white px-2.5 text-sm text-charcoal"
                    />
                  </div>
                )}
              </div>
            </div>
          ))}
        </CardContent>
      </Card>
    </div>
  );
}
