import { CheckCircle2, Circle, Clock, XCircle } from 'lucide-react';
import type { OrderStatus, OrderStatusHistoryDto } from '@/types/customer';

const LIFECYCLE_STEPS: { status: OrderStatus; label: string }[] = [
  { status: 'PLACED', label: 'Placed' },
  { status: 'ACCEPTED', label: 'Accepted' },
  { status: 'READY', label: 'Ready' },
  { status: 'PICKED_UP', label: 'Picked up' },
  { status: 'DELIVERED', label: 'Delivered' },
];

function stepIndexFor(status: OrderStatus): number {
  if (status === 'PREPARING') return 1; // Kitchen active stage between ACCEPTED and READY
  if (status === 'OUT_FOR_DELIVERY') return 3;
  return LIFECYCLE_STEPS.findIndex((s) => s.status === status);
}

interface OrderTimelineProps {
  currentStatus: OrderStatus;
  history: OrderStatusHistoryDto[];
}

export function OrderTimeline({ currentStatus, history }: OrderTimelineProps) {
  const isCancelled = currentStatus === 'CANCELLED' || currentStatus === 'REJECTED';
  const activeIdx = stepIndexFor(currentStatus);

  return (
    <div className="space-y-5">
      {/* Stepper Progression */}
      {!isCancelled ? (
        <ol
          aria-label="Order lifecycle progress"
          className="grid grid-cols-5 gap-2"
        >
          {LIFECYCLE_STEPS.map((step, idx) => {
            const completed = activeIdx > idx || currentStatus === 'DELIVERED';
            const current = activeIdx === idx && currentStatus !== 'DELIVERED';
            return (
              <li key={step.status} className="flex flex-col items-center gap-1.5 text-center">
                <div
                  className={`flex h-7 w-7 items-center justify-center rounded-full border text-xs ${
                    completed
                      ? 'border-success bg-success text-white'
                      : current
                        ? 'border-brand bg-brand-soft text-brand-text'
                        : 'border-border bg-white text-muted-foreground'
                  }`}
                >
                  {completed ? (
                    <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                  ) : current ? (
                    <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                  ) : (
                    <Circle className="h-3.5 w-3.5" aria-hidden="true" />
                  )}
                </div>
                <span
                  className={`text-[11px] font-medium leading-tight ${
                    completed || current ? 'text-charcoal' : 'text-muted-foreground'
                  }`}
                >
                  {step.label}
                </span>
              </li>
            );
          })}
        </ol>
      ) : (
        <div
          role="status"
          className="flex items-center gap-2 rounded-lg border border-destructive/30 bg-red-50 px-3 py-2 text-xs font-medium text-destructive"
        >
          <XCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
          Order lifecycle ended in {currentStatus}.
        </div>
      )}

      {/* Detailed Audit History */}
      <div className="space-y-2 border-t border-border pt-4">
        <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
          Status History
        </h3>
        {history.length === 0 ? (
          <p className="text-xs text-muted-foreground">No status transitions recorded yet.</p>
        ) : (
          <ol className="space-y-3">
            {history.map((entry) => (
              <li key={entry.id} className="flex items-start justify-between gap-3 text-xs">
                <div className="min-w-0">
                  <p className="font-semibold text-charcoal">
                    {entry.previousStatus ? `${entry.previousStatus} → ` : ''}
                    {entry.newStatus}
                    <span className="ml-1.5 font-normal text-muted-foreground">
                      ({entry.actorRole})
                    </span>
                  </p>
                  {entry.reason && (
                    <p className="mt-0.5 text-muted-foreground">{entry.reason}</p>
                  )}
                </div>
                <time className="shrink-0 tabular-nums text-muted-foreground">
                  {new Date(entry.createdAt).toLocaleString()}
                </time>
              </li>
            ))}
          </ol>
        )}
      </div>
    </div>
  );
}
