import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { AlertCircle, Loader2 } from 'lucide-react';
import { AuthLayout } from '@/components/auth/AuthLayout';
import { PasswordInput } from '@/components/auth/PasswordInput';
import { FieldError } from '@/components/auth/FieldError';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { loginSchema } from '@/lib/auth-validation';
import { loginApi } from '@/services/auth.service';
import { useAuthStore } from '@/stores/auth.store';
import { useUiStore } from '@/stores/ui.store';
import { ROLE_DASHBOARD_PATH } from '@/types/auth';
import type { NormalizedApiError } from '@/lib/api-client';
import type { z } from 'zod';

type LoginFormValues = z.infer<typeof loginSchema>;

function getSafeRedirect(state: unknown): string | null {
  if (!state || typeof state !== 'object' || !('from' in state)) {
    return null;
  }
  const from = (state as { from?: unknown }).from;
  if (typeof from === 'string' && from.startsWith('/') && !from.startsWith('//')) {
    return from;
  }
  return null;
}

export function LoginPage() {
  const [serverError, setServerError] = useState<string | null>(null);
  const setSession = useAuthStore((s) => s.setSession);
  const addToast = useUiStore((s) => s.addToast);
  const navigate = useNavigate();
  const location = useLocation();

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    mode: 'onTouched',
    defaultValues: { email: '', password: '' },
  });

  const onSubmit = async (values: LoginFormValues) => {
    setServerError(null);
    try {
      const response = await loginApi(values);
      const { accessToken, user } = response.data;
      setSession(accessToken, user);
      addToast({
        variant: 'success',
        title: 'Welcome back',
        description: `Signed in as ${user.fullName}.`,
      });

      const intended = getSafeRedirect(location.state);
      const roleHome = ROLE_DASHBOARD_PATH[user.role];
      navigate(intended ?? roleHome, { replace: true });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      setServerError(apiErr.message || 'Unable to sign in. Please check your credentials.');
    }
  };

  return (
    <AuthLayout
      title="Sign in to Tomato Live"
      subtitle="Enter your email and password to access your account."
      footer={
        <div className="space-y-3 text-center text-xs text-muted-foreground">
          <p className="font-medium text-charcoal">New to Tomato Live? Create an account:</p>
          <div className="flex flex-wrap items-center justify-center gap-x-4 gap-y-2">
            <Link to="/register/customer" className="font-semibold text-brand-text hover:underline">
              Customer
            </Link>
            <Link to="/register/restaurant" className="font-semibold text-brand-text hover:underline">
              Restaurant Partner
            </Link>
            <Link to="/register/rider" className="font-semibold text-brand-text hover:underline">
              Delivery Rider
            </Link>
          </div>
        </div>
      }
    >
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
          <label htmlFor="login-email" className="mb-1.5 block text-sm font-medium text-charcoal">
            Email address <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="login-email"
            type="email"
            autoComplete="username"
            spellCheck={false}
            required
            aria-invalid={errors.email ? 'true' : 'false'}
            aria-describedby={errors.email ? 'login-email-error' : undefined}
            placeholder="you@example.com"
            {...register('email')}
          />
          <FieldError id="login-email-error" message={errors.email?.message} />
        </div>

        <div>
          <div className="mb-1.5 flex items-center justify-between gap-2">
            <label htmlFor="login-password" className="block text-sm font-medium text-charcoal">
              Password <span aria-hidden="true" className="text-brand-text">*</span>
            </label>
            <Link
              to="/forgot-password"
              className="text-xs font-semibold text-brand-text hover:underline"
            >
              Forgot password?
            </Link>
          </div>
          <PasswordInput
            id="login-password"
            autoComplete="current-password"
            required
            aria-invalid={errors.password ? 'true' : 'false'}
            aria-describedby={errors.password ? 'login-password-error' : undefined}
            placeholder="Enter your password"
            {...register('password')}
          />
          <FieldError id="login-password-error" message={errors.password?.message} />
        </div>

        <Button type="submit" className="w-full" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
          <span>{isSubmitting ? 'Signing in...' : 'Sign in'}</span>
        </Button>
      </form>
    </AuthLayout>
  );
}
