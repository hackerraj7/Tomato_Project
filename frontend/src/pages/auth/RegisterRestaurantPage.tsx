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
import { restaurantRegisterSchema } from '@/lib/auth-validation';
import { registerRestaurantApi } from '@/services/auth.service';
import { useAuthStore } from '@/stores/auth.store';
import { useUiStore } from '@/stores/ui.store';
import { ROLE_DASHBOARD_PATH } from '@/types/auth';
import type { NormalizedApiError } from '@/lib/api-client';
import type { z } from 'zod';

type FormValues = z.infer<typeof restaurantRegisterSchema>;

export function RegisterRestaurantPage() {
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
    resolver: zodResolver(restaurantRegisterSchema),
    mode: 'onTouched',
    defaultValues: {
      fullName: '',
      restaurantName: '',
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
      const response = await registerRestaurantApi(values);
      setSession(response.data.accessToken, response.data.user);
      addToast({
        variant: 'success',
        title: 'Partner account created',
        description: `${values.restaurantName} is ready in the Restaurant Console.`,
      });
      navigate(ROLE_DASHBOARD_PATH.RESTAURANT, { replace: true });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      setServerError(apiErr.message || 'Unable to register your restaurant right now.');
    }
  };

  return (
    <AuthLayout
      tone="business"
      title="Register partner restaurant"
      subtitle="Create your kitchen operator account. Fields marked * are required."
      footer={
        <p className="text-center text-xs text-muted-foreground">
          Already partnered?{' '}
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
          <label htmlFor="rest-owner" className="mb-1.5 block text-sm font-medium text-charcoal">
            Owner full name <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rest-owner"
            type="text"
            autoComplete="name"
            required
            aria-invalid={errors.fullName ? 'true' : 'false'}
            aria-describedby={errors.fullName ? 'rest-owner-error' : undefined}
            placeholder="Meera Nair"
            {...register('fullName')}
          />
          <FieldError id="rest-owner-error" message={errors.fullName?.message} />
        </div>

        <div>
          <label htmlFor="rest-name" className="mb-1.5 block text-sm font-medium text-charcoal">
            Restaurant name <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rest-name"
            type="text"
            autoComplete="organization"
            required
            aria-invalid={errors.restaurantName ? 'true' : 'false'}
            aria-describedby={errors.restaurantName ? 'rest-name-error' : undefined}
            placeholder="Spice Courtyard Kitchen"
            {...register('restaurantName')}
          />
          <FieldError id="rest-name-error" message={errors.restaurantName?.message} />
        </div>

        <div>
          <label htmlFor="rest-email" className="mb-1.5 block text-sm font-medium text-charcoal">
            Business email <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rest-email"
            type="email"
            autoComplete="username"
            spellCheck={false}
            required
            aria-invalid={errors.email ? 'true' : 'false'}
            aria-describedby={errors.email ? 'rest-email-error' : undefined}
            placeholder="ops@spicecourtyard.com"
            {...register('email')}
          />
          <FieldError id="rest-email-error" message={errors.email?.message} />
        </div>

        <div>
          <label htmlFor="rest-phone" className="mb-1.5 block text-sm font-medium text-charcoal">
            Contact phone <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <Input
            id="rest-phone"
            type="tel"
            autoComplete="tel"
            required
            aria-invalid={errors.phoneNumber ? 'true' : 'false'}
            aria-describedby={errors.phoneNumber ? 'rest-phone-error' : undefined}
            placeholder="+919876543211"
            {...register('phoneNumber')}
          />
          <FieldError id="rest-phone-error" message={errors.phoneNumber?.message} />
        </div>

        <div className="space-y-2">
          <label htmlFor="rest-password" className="block text-sm font-medium text-charcoal">
            Password <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <PasswordStrengthMeter id="rest-password-rules" password={passwordValue} />
          <PasswordInput
            id="rest-password"
            autoComplete="new-password"
            required
            aria-invalid={errors.password ? 'true' : 'false'}
            aria-describedby={
              errors.password ? 'rest-password-rules rest-password-error' : 'rest-password-rules'
            }
            placeholder="Create a strong password"
            {...register('password')}
          />
          <FieldError id="rest-password-error" message={errors.password?.message} />
        </div>

        <div>
          <label htmlFor="rest-confirm" className="mb-1.5 block text-sm font-medium text-charcoal">
            Confirm password <span aria-hidden="true" className="text-brand-text">*</span>
          </label>
          <PasswordInput
            id="rest-confirm"
            autoComplete="new-password"
            required
            aria-invalid={errors.confirmPassword ? 'true' : 'false'}
            aria-describedby={errors.confirmPassword ? 'rest-confirm-error' : undefined}
            placeholder="Re-enter your password"
            {...register('confirmPassword')}
          />
          <FieldError id="rest-confirm-error" message={errors.confirmPassword?.message} />
        </div>

        <Button type="submit" className="w-full" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
          <span>{isSubmitting ? 'Creating partner account...' : 'Create partner account'}</span>
        </Button>
      </form>
    </AuthLayout>
  );
}
