import { useRef, useState } from 'react';
import {
  CheckCircle2,
  Clock,
  CreditCard,
  Loader2,
  RefreshCw,
  ShieldCheck,
  XCircle,
} from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import {
  useCreatePaymentIntent,
  useOrderPayments,
  useSimulateMockPayment,
} from '@/hooks/usePayment';
import { useUiStore } from '@/stores/ui.store';
import { PAYMENT_METHOD_OPTIONS, type PaymentMethod } from '@/types/payment';
import type { NormalizedApiError } from '@/lib/api-client';

function makeKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `pay-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function PaymentPanel({ orderId }: { orderId: string }) {
  const { data: summary, isLoading } = useOrderPayments(orderId);
  const createIntent = useCreatePaymentIntent(orderId);
  const simulateOutcome = useSimulateMockPayment(orderId);
  const addToast = useUiStore((s) => s.addToast);

  const [selectedMethod, setSelectedMethod] = useState<PaymentMethod>('UPI');
  const attemptKeyRef = useRef<string>(makeKey());

  const handleInitiate = async () => {
    try {
      await createIntent.mutateAsync({
        paymentMethod: selectedMethod,
        idempotencyKey: attemptKeyRef.current,
      });
      addToast({
        variant: 'info',
        title: 'Payment initiated',
        description: 'Complete the mock payment authorization below to send a signed webhook.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to initiate payment',
        description: apiErr.message || 'Please try again.',
      });
    }
  };

  const handleSimulate = async (succeed: boolean) => {
    try {
      const res = await simulateOutcome.mutateAsync(succeed);
      attemptKeyRef.current = makeKey();
      addToast({
        variant: succeed ? 'success' : 'warning',
        title: succeed ? 'Payment succeeded' : 'Payment failed',
        description: `Signed webhook processed (${res.eventId}).`,
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Webhook simulation failed',
        description: apiErr.message || 'Ensure PAYMENT_WEBHOOK_SECRET is configured on the backend.',
      });
    }
  };

  if (isLoading) return <Skeleton className="h-64 w-full rounded-2xl" />;
  if (!summary) return null;

  const isSucceeded =
    summary.orderPaymentStatus === 'SUCCEEDED' || summary.orderPaymentStatus === 'PAID';
  const isFailed = summary.orderPaymentStatus === 'FAILED';
  const hasPendingIntent = summary.latestPayment?.status === 'PENDING';
  const busy = createIntent.isPending || simulateOutcome.isPending;

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2">
              <CreditCard className="h-4 w-4 text-brand-text" aria-hidden="true" />
              Payment
            </CardTitle>
            <CardDescription>
              Amount due: ₹{Number(summary.orderTotal).toFixed(2)} {summary.currency} · Verified via
              HMAC-SHA256 webhook
            </CardDescription>
          </div>

          {isSucceeded ? (
            <Badge variant="success">
              <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
              SUCCEEDED
            </Badge>
          ) : isFailed ? (
            <Badge variant="destructive">
              <XCircle className="h-3 w-3" aria-hidden="true" />
              FAILED
            </Badge>
          ) : (
            <Badge variant="warning">
              <Clock className="h-3 w-3" aria-hidden="true" />
              PENDING
            </Badge>
          )}
        </div>
      </CardHeader>

      <CardContent className="space-y-5">
        {isSucceeded && (
          <div
            role="status"
            className="flex items-start gap-2.5 rounded-xl border border-success/30 bg-success-soft p-4 text-sm text-charcoal"
          >
            <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-success" aria-hidden="true" />
            <div>
              <p className="font-semibold">Payment confirmed</p>
              <p className="mt-0.5 text-xs text-muted-foreground">
                Your order remains in <strong>PLACED</strong> status and is now eligible for
                restaurant acceptance in Phase 6.
              </p>
            </div>
          </div>
        )}

        {isFailed && !hasPendingIntent && (
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-xl border border-destructive/30 bg-red-50 p-4 text-sm text-destructive"
          >
            <XCircle className="mt-0.5 h-5 w-5 shrink-0" aria-hidden="true" />
            <div>
              <p className="font-semibold">Payment failed</p>
              <p className="mt-0.5 text-xs">
                {summary.latestPayment?.failureReason ||
                  'Your previous attempt did not complete. Choose a method below to retry safely.'}
              </p>
            </div>
          </div>
        )}

        {/* Method Selection & Initiate/Retry */}
        {!isSucceeded && !hasPendingIntent && (
          <div className="space-y-4">
            <fieldset className="space-y-2">
              <legend className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                Select payment method
              </legend>
              <div className="grid gap-2.5 sm:grid-cols-2">
                {PAYMENT_METHOD_OPTIONS.map((opt) => {
                  const active = selectedMethod === opt.value;
                  return (
                    <label
                      key={opt.value}
                      className={`flex cursor-pointer items-start gap-2.5 rounded-xl border p-3 transition-colors ${
                        active ? 'border-brand bg-brand-soft/40' : 'border-border bg-white hover:bg-warm/50'
                      }`}
                    >
                      <input
                        type="radio"
                        name="paymentMethod"
                        value={opt.value}
                        checked={active}
                        onChange={() => setSelectedMethod(opt.value)}
                        className="mt-0.5 accent-brand"
                      />
                      <span className="text-xs">
                        <span className="block font-semibold text-charcoal">{opt.label}</span>
                        <span className="text-muted-foreground">{opt.hint}</span>
                      </span>
                    </label>
                  );
                })}
              </div>
            </fieldset>

            <Button disabled={busy} onClick={() => void handleInitiate()} className="w-full sm:w-auto">
              {createIntent.isPending ? (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              ) : isFailed ? (
                <RefreshCw className="h-4 w-4" aria-hidden="true" />
              ) : (
                <ShieldCheck className="h-4 w-4" aria-hidden="true" />
              )}
              {isFailed ? 'Retry payment' : `Pay ₹${Number(summary.orderTotal).toFixed(2)}`}
            </Button>
          </div>
        )}

        {/* Processing / Dev Mock Webhook Action */}
        {!isSucceeded && hasPendingIntent && summary.latestPayment && (
          <div className="space-y-3 rounded-xl border border-warning/30 bg-warning-soft p-4">
            <div className="flex items-start gap-2.5">
              <Loader2 className="mt-0.5 h-4 w-4 animate-spin text-warning" aria-hidden="true" />
              <div className="text-xs text-charcoal">
                <p className="font-semibold">
                  Payment processing ({summary.latestPayment.paymentMethod})
                </p>
                <p className="mt-0.5 text-muted-foreground">
                  Intent ID: <span className="font-mono">{summary.latestPayment.providerPaymentId}</span>
                </p>
                <p className="mt-1 text-muted-foreground">
                  Development mock gateway: trigger a signed HMAC-SHA256 webhook event below.
                </p>
              </div>
            </div>
            <div className="flex flex-wrap gap-2">
              <Button size="sm" disabled={busy} onClick={() => void handleSimulate(true)}>
                {simulateOutcome.isPending && (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                )}
                Simulate Payment Success
              </Button>
              <Button
                variant="outline"
                size="sm"
                disabled={busy}
                onClick={() => void handleSimulate(false)}
              >
                Simulate Payment Failure
              </Button>
            </div>
          </div>
        )}

        {/* Transaction History */}
        {summary.transactions.length > 0 && (
          <div className="border-t border-border pt-4">
            <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
              Transaction History
            </h3>
            <ul className="divide-y divide-border text-xs">
              {summary.transactions.map((tx) => (
                <li key={tx.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                  <div>
                    <p className="font-mono font-medium text-charcoal">{tx.providerPaymentId}</p>
                    <p className="text-muted-foreground">
                      {tx.paymentMethod} · {new Date(tx.createdAt).toLocaleString()}
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="font-semibold tabular-nums">
                      ₹{Number(tx.amount).toFixed(2)}
                    </span>
                    <Badge
                      variant={
                        tx.status === 'SUCCEEDED'
                          ? 'success'
                          : tx.status === 'FAILED'
                            ? 'destructive'
                            : 'warning'
                      }
                    >
                      {tx.status}
                    </Badge>
                  </div>
                </li>
              ))}
            </ul>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
