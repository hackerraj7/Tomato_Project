import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { AlertCircle, Loader2 } from 'lucide-react';
import { AuthLayout } from '@/components/auth/AuthLayout';
import { PasswordInput } from '@/components/auth/PasswordInput';
import { PasswordStrengthMeter } from '@/components/auth/PasswordStrengthMeter';
import { FieldError } from '@/components/auth/FieldError';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { riderRegisterSchema } from '@/lib/auth-validation';
import { registerRiderApi } from '@/services/auth.service';
import { useAuthStore } from '@/stores/auth.store';
import { useUiStore } from '@/stores/ui.store';
import { ROLE_DASHBOARD_PATH } from '@/types/auth';
import type { NormalizedApiError } from '@/lib/api-client';
import type { z } from 'zod';

type FormValues = z.infer<typeof riderRegisterSchema>;

export function RegisterRiderPage() {
  const [serverError, setServerError] = useState<string | null>(null);
  const setSession = useAuthStore((s) => s.setSession);
  const addToast = useUiStore((s) => s.addToast);
  const navigate = useNavigate();

  const {
    register,
    handleSubmit,
    watch,
    formState: { errors, isSubmitting },
  } = useForm<FormValues>({
    resolver: zodResolver(riderRegisterSchema),
    mode: 'onTouched',
    defaultValues: {
      fullName: '',
      email: '',
      phoneNumber: '',
      password: '',
      confirmPassword: '',
    },
  });

  const passwordValue = watch('password');

  const onSubmit = async (values: FormValues) => {
    setServerError(null);
    try {
      const response = await registerRiderApi(values);
      setSession(response.data.accessToken, response.data.user);
      addToast({
        variant: 'success',
        title: 'Rider account created',
        description: 'Welcome to the Tomato Live delivery fleet.',
      });
      navigate(ROLE_DASHBOARD_PATH.RIDER, { replace: true });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      setServerError(apiErr.message || 'Unable to register rider account right now.');
    }
  };

  return (
    <AuthLayout
      title="Join as a delivery rider"
      subtitle="Fields marked * are required."
      footer={
        <p className="text-center text-xs text-muted-foreground">
          Already registered?{' '}
          <Link to="/login" className="font-semibold text-brand-text hover:underline">
            Sign in
          </Link>
        </p>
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
          <label htmlFor="rider-name" className="mb-1.5 block text-sm font-medium text-charcoal">
            Full name <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rider-name"
            type="text"
            autoComplete="name"
            required
            aria-invalid={errors.fullName ? 'true' : 'false'}
            aria-describedby={errors.fullName ? 'rider-name-error' : undefined}
            placeholder="Rohan Verma"
            {...register('fullName')}
          />
          <FieldError id="rider-name-error" message={errors.fullName?.message} />
        </div>

        <div>
          <label htmlFor="rider-email" className="mb-1.5 block text-sm font-medium text-charcoal">
            Email address <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rider-email"
            type="email"
            autoComplete="username"
            spellCheck={false}
            required
            aria-invalid={errors.email ? 'true' : 'false'}
            aria-describedby={errors.email ? 'rider-email-error' : undefined}
            placeholder="rohan@example.com"
            {...register('email')}
          />
          <FieldError id="rider-email-error" message={errors.email?.message} />
        </div>

        <div>
          <label htmlFor="rider-phone" className="mb-1.5 block text-sm font-medium text-charcoal">
            Mobile number <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rider-phone"
            type="tel"
            autoComplete="tel"
            required
            aria-invalid={errors.phoneNumber ? 'true' : 'false'}
            aria-describedby={errors.phoneNumber ? 'rider-phone-error' : undefined}
            placeholder="+919876543212"
            {...register('phoneNumber')}
          />
          <FieldError id="rider-phone-error" message={errors.phoneNumber?.message} />
        </div>

        <div className="space-y-2">
          <label htmlFor="rider-password" className="block text-sm font-medium text-charcoal">
            Password <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <PasswordStrengthMeter id="rider-password-rules" password={passwordValue} />
          <PasswordInput
            id="rider-password"
            autoComplete="new-password"
            required
            aria-invalid={errors.password ? 'true' : 'false'}
            aria-describedby={
              errors.password ? 'rider-password-rules rider-password-error' : 'rider-password-rules'
            }
            placeholder="Create a strong password"
            {...register('password')}
          />
          <FieldError id="rider-password-error" message={errors.password?.message} />
        </div>

        <div>
          <label htmlFor="rider-confirm" className="mb-1.5 block text-sm font-medium text-charcoal">
            Confirm password <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <PasswordInput
            id="rider-confirm"
            autoComplete="new-password"
            required
            aria-invalid={errors.confirmPassword ? 'true' : 'false'}
            aria-describedby={errors.confirmPassword ? 'rider-confirm-error' : undefined}
            placeholder="Re-enter your password"
            {...register('confirmPassword')}
          />
          <FieldError id="rider-confirm-error" message={errors.confirmPassword?.message} />
        </div>

        <Button type="submit" className="w-full" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
          <span>{isSubmitting ? 'Creating rider account...' : 'Create rider account'}</span>
        </Button>
      </form>
    </AuthLayout>
  );
}
