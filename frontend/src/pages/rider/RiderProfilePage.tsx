import { useEffect } from 'react';
import { useForm } from 'react-hook-form';
import { z } from 'zod';
import { zodResolver } from '@hookform/resolvers/zod';
import { Bike, Loader2, ShieldCheck } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { FieldError } from '@/components/auth/FieldError';
import {
  useCreateRiderProfile,
  useMyRiderProfile,
  useUpdateRiderProfile,
} from '@/hooks/useRider';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';
import type { RiderVehicleType } from '@/types/rider';

const VEHICLE_OPTIONS: { value: RiderVehicleType; label: string }[] = [
  { value: 'MOTORCYCLE', label: 'Motorcycle' },
  { value: 'SCOOTER', label: 'Scooter' },
  { value: 'EV_BIKE', label: 'Electric Bike' },
  { value: 'BICYCLE', label: 'Bicycle' },
  { value: 'CAR', label: 'Car' },
];

const profileSchema = z.object({
  vehicleType: z.enum(['BICYCLE', 'SCOOTER', 'MOTORCYCLE', 'CAR', 'EV_BIKE']),
  vehicleRegistrationNumber: z
    .string()
    .trim()
    .min(2, 'Registration number is required')
    .max(40, 'Registration number must not exceed 40 characters'),
  maxOrderCapacity: z.coerce
    .number()
    .int('Must be a whole number')
    .min(1, 'Capacity must be at least 1')
    .max(10, 'Capacity cannot exceed 10'),
});

type ProfileFormValues = z.infer<typeof profileSchema>;

export function RiderProfilePage() {
  const { data: rider, isLoading, isError, error } = useMyRiderProfile();
  const createMutation = useCreateRiderProfile();
  const updateMutation = useUpdateRiderProfile();
  const addToast = useUiStore((s) => s.addToast);

  const isMissingProfile =
    isError && (error as unknown as NormalizedApiError | undefined)?.status === 404;

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ProfileFormValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      vehicleType: 'MOTORCYCLE',
      vehicleRegistrationNumber: '',
      maxOrderCapacity: 2,
    },
  });

  useEffect(() => {
    if (rider) {
      reset({
        vehicleType: rider.vehicleType,
        vehicleRegistrationNumber: rider.vehicleRegistrationNumber,
        maxOrderCapacity: rider.maxOrderCapacity,
      });
    }
  }, [rider, reset]);

  const onSubmit = async (values: ProfileFormValues) => {
    try {
      if (rider) {
        await updateMutation.mutateAsync(values);
        addToast({ variant: 'success', title: 'Rider profile updated' });
      } else {
        await createMutation.mutateAsync(values);
        addToast({
          variant: 'success',
          title: 'Rider profile created',
          description: 'You can now grant GPS access and go online from the dashboard.',
        });
      }
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to save profile',
        description: apiErr.message || 'Please check your inputs and try again.',
      });
    }
  };

  if (isLoading) return <Skeleton className="h-72 w-full rounded-2xl" />;

  const busy = createMutation.isPending || updateMutation.isPending;

  return (
    <div className="space-y-4">
      <Card>
        <CardHeader className="p-4 pb-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <CardTitle className="flex items-center gap-2 text-base">
                <Bike className="h-4 w-4 text-brand-text" aria-hidden="true" />
                {isMissingProfile || !rider ? 'Complete Rider Profile' : 'Rider Profile'}
              </CardTitle>
              <CardDescription className="text-xs">
                Configure your delivery vehicle and carrying capacity.
              </CardDescription>
            </div>
            {rider && (
              <Badge
                variant={
                  rider.verificationStatus === 'VERIFIED'
                    ? 'success'
                    : rider.verificationStatus === 'REJECTED'
                      ? 'destructive'
                      : 'warning'
                }
              >
                <ShieldCheck className="h-3 w-3" aria-hidden="true" />
                {rider.verificationStatus}
              </Badge>
            )}
          </div>
        </CardHeader>

        <CardContent className="p-4 pt-3">
          <form onSubmit={(e) => void handleSubmit(onSubmit)(e)} className="space-y-4">
            <div className="space-y-1.5">
              <label htmlFor="vehicleType" className="text-xs font-medium text-charcoal">
                Vehicle type
              </label>
              <select
                id="vehicleType"
                {...register('vehicleType')}
                className="flex h-10 w-full rounded-lg border border-border bg-white px-3 text-sm text-charcoal focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                {VEHICLE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              <FieldError id="vehicleType-error" message={errors.vehicleType?.message} />
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="vehicleRegistrationNumber"
                className="text-xs font-medium text-charcoal"
              >
                Vehicle registration number
              </label>
              <Input
                id="vehicleRegistrationNumber"
                placeholder="TS09AB1234"
                {...register('vehicleRegistrationNumber')}
              />
              <FieldError id="vehicleRegistrationNumber-error" message={errors.vehicleRegistrationNumber?.message} />
            </div>

            <div className="space-y-1.5">
              <label htmlFor="maxOrderCapacity" className="text-xs font-medium text-charcoal">
                Max concurrent order capacity (1–10)
              </label>
              <Input
                id="maxOrderCapacity"
                type="number"
                min={1}
                max={10}
                {...register('maxOrderCapacity')}
              />
              <FieldError id="maxOrderCapacity-error" message={errors.maxOrderCapacity?.message} />
            </div>

            <Button type="submit" disabled={busy} className="w-full">
              {busy && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              {rider ? 'Save profile changes' : 'Create rider profile'}
            </Button>
          </form>
        </CardContent>
      </Card>
    </div>
  );
}
