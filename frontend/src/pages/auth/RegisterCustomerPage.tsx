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
import { customerRegisterSchema } from '@/lib/auth-validation';
import { registerCustomerApi } from '@/services/auth.service';
import { useAuthStore } from '@/stores/auth.store';
import { useUiStore } from '@/stores/ui.store';
import { ROLE_DASHBOARD_PATH } from '@/types/auth';
import type { NormalizedApiError } from '@/lib/api-client';
import type { z } from 'zod';

type FormValues = z.infer<typeof customerRegisterSchema>;

export function RegisterCustomerPage() {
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
    resolver: zodResolver(customerRegisterSchema),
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
      const response = await registerCustomerApi(values);
      setSession(response.data.accessToken, response.data.user);
      addToast({
        variant: 'success',
        title: 'Account created',
        description: 'Welcome to Tomato Live!',
      });
      navigate(ROLE_DASHBOARD_PATH.CUSTOMER, { replace: true });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      setServerError(apiErr.message || 'Unable to create your account right now.');
    }
  };

  return (
    <AuthLayout
      title="Create customer account"
      subtitle="Fields marked * are required."
      footer={
        <p className="text-center text-xs text-muted-foreground">
          Already have an account?{' '}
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
          <label htmlFor="cust-name" className="mb-1.5 block text-sm font-medium text-charcoal">
            Full name <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="cust-name"
            type="text"
            autoComplete="name"
            required
            aria-invalid={errors.fullName ? 'true' : 'false'}
            aria-describedby={errors.fullName ? 'cust-name-error' : undefined}
            placeholder="Priya Sharma"
            {...register('fullName')}
          />
          <FieldError id="cust-name-error" message={errors.fullName?.message} />
        </div>

        <div>
          <label htmlFor="cust-email" className="mb-1.5 block text-sm font-medium text-charcoal">
            Email address <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="cust-email"
            type="email"
            autoComplete="username"
            spellCheck={false}
            required
            aria-invalid={errors.email ? 'true' : 'false'}
            aria-describedby={errors.email ? 'cust-email-error' : undefined}
            placeholder="priya@example.com"
            {...register('email')}
          />
          <FieldError id="cust-email-error" message={errors.email?.message} />
        </div>

        <div>
          <label htmlFor="cust-phone" className="mb-1.5 block text-sm font-medium text-charcoal">
            Phone number <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="cust-phone"
            type="tel"
            autoComplete="tel"
            required
            aria-invalid={errors.phoneNumber ? 'true' : 'false'}
            aria-describedby={errors.phoneNumber ? 'cust-phone-error' : undefined}
            placeholder="+919876543210"
            {...register('phoneNumber')}
          />
          <FieldError id="cust-phone-error" message={errors.phoneNumber?.message} />
        </div>

        <div className="space-y-2">
          <label htmlFor="cust-password" className="block text-sm font-medium text-charcoal">
            Password <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <PasswordStrengthMeter id="cust-password-rules" password={passwordValue} />
          <PasswordInput
            id="cust-password"
            autoComplete="new-password"
            required
            aria-invalid={errors.password ? 'true' : 'false'}
            aria-describedby={
              errors.password ? 'cust-password-rules cust-password-error' : 'cust-password-rules'
            }
            placeholder="Create a strong password"
            {...register('password')}
          />
          <FieldError id="cust-password-error" message={errors.password?.message} />
        </div>

        <div>
          <label htmlFor="cust-confirm" className="mb-1.5 block text-sm font-medium text-charcoal">
            Confirm password <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <PasswordInput
            id="cust-confirm"
            autoComplete="new-password"
            required
            aria-invalid={errors.confirmPassword ? 'true' : 'false'}
            aria-describedby={errors.confirmPassword ? 'cust-confirm-error' : undefined}
            placeholder="Re-enter your password"
            {...register('confirmPassword')}
          />
          <FieldError id="cust-confirm-error" message={errors.confirmPassword?.message} />
        </div>

        <Button type="submit" className="w-full" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
          <span>{isSubmitting ? 'Creating account...' : 'Create account'}</span>
        </Button>
      </form>
    </AuthLayout>
  );
}
