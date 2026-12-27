import { AlertCircle, CheckCircle2, Info, TriangleAlert, X } from 'lucide-react';
import { useUiStore, type ToastVariant } from '@/stores/ui.store';
import { cn } from '@/lib/utils';

const VARIANT_CONFIG: Record<
  ToastVariant,
  { icon: typeof Info; className: string; iconClass: string; label: string }
> = {
  info: {
    icon: Info,
    className: 'border-border bg-white text-charcoal',
    iconClass: 'text-charcoal',
    label: 'Notice',
  },
  success: {
    icon: CheckCircle2,
    className: 'border-success/30 bg-white text-charcoal',
    iconClass: 'text-success',
    label: 'Success',
  },
  warning: {
    icon: TriangleAlert,
    className: 'border-warning/30 bg-white text-charcoal',
    iconClass: 'text-warning',
    label: 'Warning',
  },
  error: {
    icon: AlertCircle,
    className: 'border-destructive/30 bg-white text-charcoal',
    iconClass: 'text-destructive',
    label: 'Error',
  },
};

export function ToastContainer() {
  const toasts = useUiStore((s) => s.toasts);
  const dismissToast = useUiStore((s) => s.dismissToast);
  const latest = toasts.at(-1);

  return (
    <>
      <div className="visually-hidden" aria-live="polite" aria-atomic="true">
        {latest ? `${latest.title}${latest.description ? `: ${latest.description}` : ''}` : ''}
      </div>

      <div
        role="region"
        aria-label="Notifications"
        className="pointer-events-none fixed inset-x-4 bottom-4 z-50 flex flex-col items-end gap-2 sm:inset-x-auto sm:right-5 sm:bottom-5 sm:w-96"
      >
        {toasts.map((toast) => {
          const config = VARIANT_CONFIG[toast.variant];
          const Icon = config.icon;
          return (
            <div
              key={toast.id}
              className={cn(
                'pointer-events-auto flex w-full items-start gap-3 rounded-xl border p-3.5 shadow-card',
                config.className,
              )}
            >
              <Icon className={cn('mt-0.5 h-4 w-4 shrink-0', config.iconClass)} aria-hidden="true" />
              <div className="min-w-0 flex-1">
                <p className="text-sm font-semibold leading-snug text-charcoal">{toast.title}</p>
                {toast.description && (
                  <p className="mt-0.5 text-xs leading-relaxed text-muted-foreground">
                    {toast.description}
                  </p>
                )}
              </div>
              <button
                type="button"
                onClick={() => dismissToast(toast.id)}
                aria-label={`Dismiss ${config.label}: ${toast.title}`}
                className="flex h-7 w-7 shrink-0 items-center justify-center rounded-md text-muted-foreground hover:bg-muted hover:text-charcoal"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </button>
            </div>
          );
        })}
      </div>
    </>
  );
}
