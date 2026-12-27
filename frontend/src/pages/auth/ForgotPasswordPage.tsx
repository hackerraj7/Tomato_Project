import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import { AuthLayout } from '@/components/auth/AuthLayout';
import { FieldError } from '@/components/auth/FieldError';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { forgotPasswordSchema } from '@/lib/auth-validation';
import { forgotPasswordApi } from '@/services/auth.service';
import type { NormalizedApiError } from '@/lib/api-client';
import type { z } from 'zod';

type FormValues = z.infer<typeof forgotPasswordSchema>;

export function ForgotPasswordPage() {
  const [submittedMessage, setSubmittedMessage] = useState<string | null>(null);
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(forgotPasswordSchema),
    mode: 'onTouched',
    defaultValues: { email: '' },
  });

  const onSubmit = async (values: FormValues) => {
    setServerError(null);
    try {
      const response = await forgotPasswordApi(values);
      setSubmittedMessage(
        response.message ??
          'If an account exists for that email address, a password reset link has been sent.',
      );
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      setServerError(apiErr.message || 'Unable to process password reset request.');
    }
  };

  return (
    <AuthLayout
      title="Reset your password"
      subtitle="Enter your email address and we will send a single-use reset link."
      footer={
        <p className="text-center text-xs text-muted-foreground">
          Remembered your password?{' '}
          <Link to="/login" className="font-semibold text-brand-text hover:underline">
            Back to sign in
          </Link>
        </p>
      }
    >
      {submittedMessage ? (
        <div
          role="status"
          className="space-y-4 rounded-xl border border-success/30 bg-success-soft p-4 text-sm text-charcoal"
        >
          <div className="flex items-start gap-2.5">
            <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-success" aria-hidden="true" />
            <div className="space-y-1">
              <p className="font-semibold">Check your inbox</p>
              <p className="text-xs leading-relaxed text-muted-foreground">{submittedMessage}</p>
              <p className="text-[11px] text-muted-foreground">
                Development mode: reset links are written to the backend server log by the mock
                email service.
              </p>
            </div>
          </div>
          <Button variant="outline" asChild className="w-full">
            <Link to="/login">Return to sign in</Link>
          </Button>
        </div>
      ) : (
        <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
          {serverError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-destructive/30 bg-red-50 px-3.5 py-2.5 text-xs font-medium text-destructive"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{serverError}</span>
            </div>
          )}

          <div>
            <label htmlFor="forgot-email" className="mb-1.5 block text-sm font-medium text-charcoal">
              Email address <span aria-hidden="true" className="text-brand-text">*</span>
            </label>
            <Input
              id="forgot-email"
              type="email"
              autoComplete="email"
              spellCheck={false}
              required
              aria-invalid={errors.email ? 'true' : 'false'}
              aria-describedby={errors.email ? 'forgot-email-error' : undefined}
              placeholder="you@example.com"
              {...register('email')}
            />
            <FieldError id="forgot-email-error" message={errors.email?.message} />
          </div>

          <Button type="submit" className="w-full" disabled={isSubmitting}>
            {isSubmitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
            <span>{isSubmitting ? 'Sending...' : 'Send reset link'}</span>
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
