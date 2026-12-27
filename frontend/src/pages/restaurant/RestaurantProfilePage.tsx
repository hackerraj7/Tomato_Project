import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { Loader2, Pencil, Save, X } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';
import { FieldError } from '@/components/auth/FieldError';
import { ApprovalStatusBadge } from '@/components/restaurant/ApprovalStatusBadge';
import { ImageUploader } from '@/components/restaurant/ImageUploader';
import {
  useCreateRestaurant,
  useMyRestaurant,
  useUpdateRestaurant,
} from '@/hooks/useRestaurant';
import { useAuthStore } from '@/stores/auth.store';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

const profileSchema = z.object({
  restaurantName: z.string().trim().min(2, 'Restaurant name is required.').max(150),
  description: z.string().trim().max(1000).optional(),
  email: z.string().trim().email('Enter a valid email address.'),
  phoneNumber: z
    .string()
    .trim()
    .regex(/^\+?[0-9]{10,15}$/, 'Enter a valid phone number (10–15 digits).'),
  addressLine: z.string().trim().min(3, 'Street address is required.').max(255),
  city: z.string().trim().min(2, 'City is required.').max(100),
  state: z.string().trim().min(2, 'State is required.').max(100),
  postalCode: z.string().trim().min(3, 'Postal code is required.').max(20),
  country: z.string().trim().min(2).max(80),
  cuisineTypesText: z.string().trim().min(2, 'Add at least one cuisine (comma-separated).'),
  averagePreparationMinutes: z.coerce
    .number()
    .int()
    .min(5, 'Must be at least 5 minutes.')
    .max(180, 'Must not exceed 180 minutes.'),
  minimumOrderAmount: z.coerce.number().min(0, 'Cannot be negative.'),
});

type ProfileFormValues = z.infer<typeof profileSchema>;

export function RestaurantProfilePage() {
  const user = useAuthStore((s) => s.user);
  const addToast = useUiStore((s) => s.addToast);
  const { data: restaurant, isLoading, isError, error } = useMyRestaurant();
  const createMutation = useCreateRestaurant();
  const updateMutation = useUpdateRestaurant();
  const [logoUrl, setLogoUrl] = useState<string | null>(null);
  const [bannerUrl, setBannerUrl] = useState<string | null>(null);
  const [isEditMode, setIsEditMode] = useState(false);

  const notFound = isError && (error as unknown as NormalizedApiError)?.status === 404;
  const isEditingExisting = Boolean(restaurant);
  const showForm = !isEditingExisting || isEditMode;

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<ProfileFormValues>({
    resolver: zodResolver(profileSchema),
    defaultValues: {
      restaurantName: user?.restaurantName ?? '',
      description: '',
      email: user?.email ?? '',
      phoneNumber: user?.phoneNumber ?? '',
      addressLine: '',
      city: '',
      state: '',
      postalCode: '',
      country: 'India',
      cuisineTypesText: '',
      averagePreparationMinutes: 25,
      minimumOrderAmount: 99,
    },
  });

  useEffect(() => {
    if (restaurant) {
      reset({
        restaurantName: restaurant.restaurantName,
        description: restaurant.description ?? '',
        email: restaurant.email,
        phoneNumber: restaurant.phoneNumber,
        addressLine: restaurant.addressLine,
        city: restaurant.city,
        state: restaurant.state,
        postalCode: restaurant.postalCode,
        country: restaurant.country || 'India',
        cuisineTypesText: restaurant.cuisineTypes.join(', '),
        averagePreparationMinutes: restaurant.averagePreparationMinutes,
        minimumOrderAmount: Number(restaurant.minimumOrderAmount),
      });
      setLogoUrl(restaurant.restaurantImageUrl);
      setBannerUrl(restaurant.bannerImageUrl);
    }
  }, [restaurant, reset]);

  const onSubmit = async (values: ProfileFormValues) => {
    const payload = {
      restaurantName: values.restaurantName,
      description: values.description || undefined,
      email: values.email,
      phoneNumber: values.phoneNumber,
      addressLine: values.addressLine,
      city: values.city,
      state: values.state,
      postalCode: values.postalCode,
      country: values.country,
      cuisineTypes: values.cuisineTypesText
        .split(',')
        .map((s) => s.trim())
        .filter(Boolean),
      averagePreparationMinutes: values.averagePreparationMinutes,
      minimumOrderAmount: values.minimumOrderAmount,
    };

    try {
      if (isEditingExisting) {
        await updateMutation.mutateAsync(payload);
        setIsEditMode(false);
        addToast({
          variant: 'success',
          title: 'Profile updated',
          description: 'Your restaurant changes are saved.',
        });
      } else {
        await createMutation.mutateAsync(payload);
        addToast({
          variant: 'success',
          title: 'Restaurant profile created',
          description: 'Your application is now pending admin approval.',
        });
      }
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Save failed',
        description: apiErr.message || 'Please review the form fields and try again.',
      });
    }
  };

  if (isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-8 w-56" />
        <Skeleton className="h-96 w-full" />
      </div>
    );
  }

  const isSaving = createMutation.isPending || updateMutation.isPending;

  const handleCancelEdit = () => {
    if (restaurant) {
      reset({
        restaurantName: restaurant.restaurantName,
        description: restaurant.description ?? '',
        email: restaurant.email,
        phoneNumber: restaurant.phoneNumber,
        addressLine: restaurant.addressLine,
        city: restaurant.city,
        state: restaurant.state,
        postalCode: restaurant.postalCode,
        country: restaurant.country || 'India',
        cuisineTypesText: restaurant.cuisineTypes.join(', '),
        averagePreparationMinutes: restaurant.averagePreparationMinutes,
        minimumOrderAmount: Number(restaurant.minimumOrderAmount),
      });
    }
    setIsEditMode(false);
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">
            {isEditingExisting ? 'Restaurant Profile' : 'Create Restaurant Profile'}
          </h1>
          <p className="text-sm text-muted-foreground">
            {notFound
              ? 'Submit your kitchen details for administrator review.'
              : 'Manage your public storefront details, cuisine tags, and brand imagery.'}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {restaurant && <ApprovalStatusBadge status={restaurant.approvalStatus} />}
          {isEditingExisting && !isEditMode && (
            <Button type="button" size="sm" onClick={() => setIsEditMode(true)}>
              <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
              Edit Profile
            </Button>
          )}
          {isEditingExisting && isEditMode && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={isSaving}
              onClick={handleCancelEdit}
            >
              <X className="h-3.5 w-3.5" aria-hidden="true" />
              Cancel
            </Button>
          )}
        </div>
      </div>

      {restaurant?.approvalNotes && (
        <div className="rounded-lg border border-warning/30 bg-warning-soft px-4 py-3 text-xs text-warning">
          <strong>Reviewer note:</strong> {restaurant.approvalNotes}
        </div>
      )}

      {isEditingExisting && restaurant && !showForm && (
        <>
          <Card>
            <CardHeader>
              <CardTitle>Brand Imagery</CardTitle>
              <CardDescription>
                Your public storefront logo and banner shown to customers.
              </CardDescription>
            </CardHeader>
            <CardContent className="grid gap-6 md:grid-cols-[220px_1fr]">
              <div className="space-y-2">
                <p className="text-sm font-medium text-charcoal">Restaurant Logo</p>
                <div className="aspect-square overflow-hidden rounded-xl border border-border bg-muted/30">
                  {logoUrl ? (
                    <img
                      src={logoUrl}
                      alt={`${restaurant.restaurantName} logo`}
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full w-full items-center justify-center text-xs text-muted-foreground">
                      No logo uploaded
                    </div>
                  )}
                </div>
              </div>
              <div className="space-y-2">
                <p className="text-sm font-medium text-charcoal">Banner Image</p>
                <div className="aspect-[21/9] overflow-hidden rounded-xl border border-border bg-muted/30">
                  {bannerUrl ? (
                    <img
                      src={bannerUrl}
                      alt={`${restaurant.restaurantName} banner`}
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full w-full items-center justify-center text-xs text-muted-foreground">
                      No banner uploaded
                    </div>
                  )}
                </div>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <CardTitle>Store Information</CardTitle>
              <CardDescription>Click Edit Profile above to update these details.</CardDescription>
            </CardHeader>
            <CardContent>
              <dl className="grid gap-x-8 gap-y-5 text-sm md:grid-cols-2">
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Restaurant name</dt>
                  <dd className="mt-1 font-semibold text-charcoal">{restaurant.restaurantName}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Cuisine types</dt>
                  <dd className="mt-1.5 flex flex-wrap gap-1.5">
                    {restaurant.cuisineTypes.length > 0 ? (
                      restaurant.cuisineTypes.map((cuisine) => (
                        <Badge key={cuisine} variant="neutral">
                          {cuisine}
                        </Badge>
                      ))
                    ) : (
                      <span className="text-muted-foreground">—</span>
                    )}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Contact email</dt>
                  <dd className="mt-1 text-charcoal">{restaurant.email}</dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Contact phone</dt>
                  <dd className="mt-1 text-charcoal">{restaurant.phoneNumber}</dd>
                </div>
                <div className="md:col-span-2">
                  <dt className="text-xs font-medium text-muted-foreground">Description</dt>
                  <dd className="mt-1 leading-relaxed text-charcoal">
                    {restaurant.description || 'No description provided yet.'}
                  </dd>
                </div>
                <div className="md:col-span-2">
                  <dt className="text-xs font-medium text-muted-foreground">Address</dt>
                  <dd className="mt-1 text-charcoal">
                    {restaurant.addressLine}, {restaurant.city}, {restaurant.state}{' '}
                    {restaurant.postalCode}, {restaurant.country}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Avg preparation time</dt>
                  <dd className="mt-1 text-charcoal">
                    {restaurant.averagePreparationMinutes} mins
                  </dd>
                </div>
                <div>
                  <dt className="text-xs font-medium text-muted-foreground">Minimum order amount</dt>
                  <dd className="mt-1 tabular-nums text-charcoal">
                    ₹{Number(restaurant.minimumOrderAmount).toFixed(2)}
                  </dd>
                </div>
              </dl>
            </CardContent>
          </Card>
        </>
      )}

      {showForm && isEditingExisting && (
        <Card>
          <CardHeader>
            <CardTitle>Brand Imagery</CardTitle>
            <CardDescription>
              Validated server-side (magic bytes check, PNG/JPEG/WebP/GIF, max 5 MB).
            </CardDescription>
          </CardHeader>
          <CardContent className="grid gap-6 md:grid-cols-[220px_1fr]">
            <ImageUploader
              label="Restaurant Logo"
              imageType="LOGO"
              value={logoUrl}
              onChange={setLogoUrl}
              aspectClass="aspect-square"
            />
            <ImageUploader
              label="Banner Image"
              imageType="BANNER"
              value={bannerUrl}
              onChange={setBannerUrl}
              aspectClass="aspect-[21/9]"
            />
          </CardContent>
        </Card>
      )}

      {showForm && (
      <Card>
        <CardHeader>
          <CardTitle>Store Information</CardTitle>
          <CardDescription>Fields marked * are required.</CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-5">
            <div className="grid gap-4 md:grid-cols-2">
              <div>
                <label htmlFor="prof-name" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Restaurant name <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-name" {...register('restaurantName')} />
                <FieldError id="prof-name-err" message={errors.restaurantName?.message} />
              </div>

              <div>
                <label htmlFor="prof-cuisines" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Cuisine types <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input
                  id="prof-cuisines"
                  placeholder="North Indian, Biryani, Chinese"
                  {...register('cuisineTypesText')}
                />
                <FieldError id="prof-cuisines-err" message={errors.cuisineTypesText?.message} />
              </div>

              <div>
                <label htmlFor="prof-email" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Contact email <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-email" type="email" {...register('email')} />
                <FieldError id="prof-email-err" message={errors.email?.message} />
              </div>

              <div>
                <label htmlFor="prof-phone" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Contact phone <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-phone" type="tel" {...register('phoneNumber')} />
                <FieldError id="prof-phone-err" message={errors.phoneNumber?.message} />
              </div>
            </div>

            <div>
              <label htmlFor="prof-desc" className="mb-1.5 block text-sm font-medium text-charcoal">
                Description
              </label>
              <textarea
                id="prof-desc"
                rows={3}
                className="flex w-full rounded-lg border border-input bg-white px-3 py-2 text-sm text-charcoal placeholder:text-muted-foreground/80"
                placeholder="Tell customers about your kitchen and signature dishes..."
                {...register('description')}
              />
              <FieldError id="prof-desc-err" message={errors.description?.message} />
            </div>

            <div className="grid gap-4 md:grid-cols-2">
              <div className="md:col-span-2">
                <label htmlFor="prof-addr" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Street address <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-addr" {...register('addressLine')} />
                <FieldError id="prof-addr-err" message={errors.addressLine?.message} />
              </div>

              <div>
                <label htmlFor="prof-city" className="mb-1.5 block text-sm font-medium text-charcoal">
                  City <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-city" {...register('city')} />
                <FieldError id="prof-city-err" message={errors.city?.message} />
              </div>

              <div>
                <label htmlFor="prof-state" className="mb-1.5 block text-sm font-medium text-charcoal">
                  State <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-state" {...register('state')} />
                <FieldError id="prof-state-err" message={errors.state?.message} />
              </div>

              <div>
                <label htmlFor="prof-zip" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Postal code <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-zip" {...register('postalCode')} />
                <FieldError id="prof-zip-err" message={errors.postalCode?.message} />
              </div>

              <div>
                <label htmlFor="prof-country" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Country <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="prof-country" {...register('country')} />
                <FieldError id="prof-country-err" message={errors.country?.message} />
              </div>

              <div>
                <label htmlFor="prof-prep" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Avg preparation time (mins) <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input
                  id="prof-prep"
                  type="number"
                  min={5}
                  max={180}
                  {...register('averagePreparationMinutes')}
                />
                <FieldError id="prof-prep-err" message={errors.averagePreparationMinutes?.message} />
              </div>

              <div>
                <label htmlFor="prof-min" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Minimum order amount (₹) <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input
                  id="prof-min"
                  type="number"
                  step="0.01"
                  min={0}
                  {...register('minimumOrderAmount')}
                />
                <FieldError id="prof-min-err" message={errors.minimumOrderAmount?.message} />
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border pt-4">
              {isEditingExisting && (
                <Button
                  type="button"
                  variant="outline"
                  disabled={isSaving}
                  onClick={handleCancelEdit}
                >
                  Cancel
                </Button>
              )}
              <Button type="submit" disabled={isSaving}>
                {isSaving ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Save className="h-4 w-4" aria-hidden="true" />
                )}
                {isEditingExisting ? 'Save changes' : 'Create restaurant profile'}
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
      )}
    </div>
  );
}
