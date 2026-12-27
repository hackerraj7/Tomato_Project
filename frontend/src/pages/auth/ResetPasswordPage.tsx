import { useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import { AuthLayout } from '@/components/auth/AuthLayout';
import { PasswordInput } from '@/components/auth/PasswordInput';
import { PasswordStrengthMeter } from '@/components/auth/PasswordStrengthMeter';
import { FieldError } from '@/components/auth/FieldError';
import { Button } from '@/components/ui/button';
import { resetPasswordSchema } from '@/lib/auth-validation';
import { resetPasswordApi } from '@/services/auth.service';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';
import type { z } from 'zod';

type FormValues = z.infer<typeof resetPasswordSchema>;

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token')?.trim() ?? '';
  const [serverError, setServerError] = useState<string | null>(null);
  const [done, setDone] = useState(false);
  const addToast = useUiStore((s) => s.addToast);
  const navigate = useNavigate();

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(resetPasswordSchema),
    mode: 'onTouched',
    defaultValues: { newPassword: '', confirmPassword: '' },
  });

  const passwordValue = watch('newPassword');

  const onSubmit = async (values: FormValues) => {
    setServerError(null);
    if (!token) {
      setServerError('Missing password reset token. Please request a new reset link.');
      return;
    }

    try {
      await resetPasswordApi({
        token,
        newPassword: values.newPassword,
        confirmPassword: values.confirmPassword,
      });
      setDone(true);
      addToast({
        variant: 'success',
        title: 'Password updated',
        description: 'Sign in with your new password.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      setServerError(apiErr.message || 'This reset link is invalid or has expired.');
    }
  };

  return (
    <AuthLayout
      title="Set a new password"
      subtitle="Choose a strong password to protect your account."
      footer={
        <p className="text-center text-xs text-muted-foreground">
          Need a fresh link?{' '}
          <Link to="/forgot-password" className="font-semibold text-brand-text hover:underline">
            Request password reset
          </Link>
        </p>
      }
    >
      {done ? (
        <div role="status" className="space-y-4 rounded-xl border border-success/30 bg-success-soft p-4">
          <div className="flex items-start gap-2.5">
            <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-success" aria-hidden="true" />
            <div>
              <p className="text-sm font-semibold text-charcoal">Password reset complete</p>
              <p className="mt-0.5 text-xs text-muted-foreground">
                Previous sessions have been revoked for security.
              </p>
            </div>
          </div>
          <Button className="w-full" onClick={() => navigate('/login', { replace: true })}>
            Go to sign in
          </Button>
        </div>
      ) : (
        <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
          {!token && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-warning/30 bg-warning-soft px-3.5 py-2.5 text-xs font-medium text-warning"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>No reset token found in the URL. Request a new password reset link first.</span>
            </div>
          )}

          {serverError && (
            <div
              role="alert"
              className="flex items-start gap-2.5 rounded-lg border border-destructive/30 bg-red-50 px-3.5 py-2.5 text-xs font-medium text-destructive"
            >
              <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
              <span>{serverError}</span>
            </div>
          )}

          <div className="space-y-2">
            <label htmlFor="reset-password" className="block text-sm font-medium text-charcoal">
              New password <span aria-hidden="true" className="text-brand-text">*</span>
            </label>
            <PasswordStrengthMeter id="reset-password-rules" password={passwordValue} />
            <PasswordInput
              id="reset-password"
              autoComplete="new-password"
              required
              aria-invalid={errors.newPassword ? 'true' : 'false'}
              aria-describedby={
                errors.newPassword
                  ? 'reset-password-rules reset-password-error'
                  : 'reset-password-rules'
              }
              placeholder="Enter new password"
              {...register('newPassword')}
            />
            <FieldError id="reset-password-error" message={errors.newPassword?.message} />
          </div>

          <div>
            <label htmlFor="reset-confirm" className="mb-1.5 block text-sm font-medium text-charcoal">
              Confirm new password <span aria-hidden="true" className="text-brand-text">*</span>
            </label>
            <PasswordInput
              id="reset-confirm"
              autoComplete="new-password"
              required
              aria-invalid={errors.confirmPassword ? 'true' : 'false'}
              aria-describedby={errors.confirmPassword ? 'reset-confirm-error' : undefined}
              placeholder="Re-enter new password"
              {...register('confirmPassword')}
            />
            <FieldError id="reset-confirm-error" message={errors.confirmPassword?.message} />
          </div>

          <Button type="submit" className="w-full" disabled={isSubmitting || !token}>
            {isSubmitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
            <span>{isSubmitting ? 'Updating password...' : 'Reset password'}</span>
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
