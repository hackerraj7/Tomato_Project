import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { ArrowLeft, Loader2, Save } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Skeleton } from '@/components/ui/skeleton';
import { FieldError } from '@/components/auth/FieldError';
import { EmptyState } from '@/components/common/EmptyState';
import { ImageUploader } from '@/components/restaurant/ImageUploader';
import {
  useCreateMenuItem,
  useMyCategories,
  useMyMenuItem,
  useUpdateMenuItem,
} from '@/hooks/useRestaurant';
import { useUiStore } from '@/stores/ui.store';
import type { FoodType } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';

const menuItemSchema = z
  .object({
    categoryId: z.string().min(1, 'Please select a category.'),
    itemName: z.string().trim().min(2, 'Item name is required.').max(150),
    description: z.string().trim().max(1000).optional(),
    price: z.coerce.number().positive('Price must be greater than zero.'),
    discountedPrice: z
      .union([z.coerce.number().min(0, 'Cannot be negative.'), z.literal('')])
      .optional(),
    foodType: z.enum(['VEG', 'NON_VEG', 'VEGAN', 'EGG']),
    preparationTimeMinutes: z.coerce.number().int().min(1).max(180),
    isAvailable: z.boolean(),
    isFeatured: z.boolean(),
  })
  .refine(
    (data) =>
      data.discountedPrice === '' ||
      data.discountedPrice === undefined ||
      Number(data.discountedPrice) <= data.price,
    {
      message: 'Discounted price cannot exceed original price.',
      path: ['discountedPrice'],
    },
  );

type FormValues = z.infer<typeof menuItemSchema>;

export function MenuItemFormPage() {
  const { id } = useParams<{ id: string }>();
  const isEdit = Boolean(id);
  const navigate = useNavigate();
  const addToast = useUiStore((s) => s.addToast);

  const { data: categories, isLoading: catsLoading } = useMyCategories();
  const { data: existingItem, isLoading: itemLoading } = useMyMenuItem(id);
  const createMutation = useCreateMenuItem();
  const updateMutation = useUpdateMenuItem();
  const [imageUrl, setImageUrl] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(menuItemSchema),
    defaultValues: {
      categoryId: '',
      itemName: '',
      description: '',
      price: 199,
      discountedPrice: '',
      foodType: 'VEG',
      preparationTimeMinutes: 15,
      isAvailable: true,
      isFeatured: false,
    },
  });

  useEffect(() => {
    if (existingItem) {
      reset({
        categoryId: existingItem.categoryId,
        itemName: existingItem.itemName,
        description: existingItem.description ?? '',
        price: Number(existingItem.price),
        discountedPrice:
          existingItem.discountedPrice != null ? Number(existingItem.discountedPrice) : '',
        foodType: existingItem.foodType as FoodType,
        preparationTimeMinutes: existingItem.preparationTimeMinutes,
        isAvailable: existingItem.isAvailable,
        isFeatured: existingItem.isFeatured,
      });
      setImageUrl(existingItem.imageUrl);
    }
  }, [existingItem, reset]);

  const onSubmit = async (values: FormValues) => {
    const payload = {
      categoryId: values.categoryId,
      itemName: values.itemName,
      description: values.description || undefined,
      price: values.price,
      discountedPrice:
        values.discountedPrice === '' || values.discountedPrice === undefined
          ? null
          : Number(values.discountedPrice),
      imageUrl,
      foodType: values.foodType,
      preparationTimeMinutes: values.preparationTimeMinutes,
      isAvailable: values.isAvailable,
      isFeatured: values.isFeatured,
      isActive: true,
    };

    try {
      if (isEdit && id) {
        await updateMutation.mutateAsync({ id, payload });
        addToast({ variant: 'success', title: 'Menu item updated' });
      } else {
        await createMutation.mutateAsync(payload);
        addToast({ variant: 'success', title: 'Menu item created' });
      }
      navigate('/restaurant/menu');
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Save failed',
        description: apiErr.message || 'Check your inputs and try again.',
      });
    }
  };

  if (catsLoading || (isEdit && itemLoading)) {
    return <Skeleton className="h-96 w-full" />;
  }

  if (!categories || categories.length === 0) {
    return (
      <div className="space-y-4">
        <Button variant="ghost" size="sm" asChild>
          <Link to="/restaurant/menu">
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            Back to Menu
          </Link>
        </Button>
        <EmptyState
          icon={Save}
          title="Create a category first"
          description="Every menu item must belong to a category in your restaurant."
          action={
            <Button asChild>
              <Link to="/restaurant/categories">Go to Categories</Link>
            </Button>
          }
        />
      </div>
    );
  }

  const isSaving = createMutation.isPending || updateMutation.isPending;

  return (
    <div className="space-y-6">
      <div className="flex items-center gap-3">
        <Button variant="ghost" size="icon" asChild aria-label="Back to menu">
          <Link to="/restaurant/menu">
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          </Link>
        </Button>
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">
            {isEdit ? 'Edit Menu Item' : 'Add Menu Item'}
          </h1>
          <p className="text-sm text-muted-foreground">
            Prices are stored as exact decimal amounts in INR.
          </p>
        </div>
      </div>

      <form onSubmit={handleSubmit(onSubmit)} noValidate className="grid gap-6 lg:grid-cols-[1.5fr_0.9fr]">
        <Card>
          <CardHeader>
            <CardTitle>Item Details</CardTitle>
            <CardDescription>Fields marked * are required.</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="sm:col-span-2">
                <label htmlFor="item-name" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Food name <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="item-name" placeholder="Paneer Biryani" {...register('itemName')} />
                <FieldError id="item-name-err" message={errors.itemName?.message} />
              </div>

              <div>
                <label htmlFor="item-cat" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Category <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <select
                  id="item-cat"
                  {...register('categoryId')}
                  className="flex h-10 w-full rounded-lg border border-input bg-white px-3 text-sm text-charcoal"
                >
                  <option value="">Select category...</option>
                  {categories.map((cat) => (
                    <option key={cat.id} value={cat.id}>
                      {cat.categoryName}
                    </option>
                  ))}
                </select>
                <FieldError id="item-cat-err" message={errors.categoryId?.message} />
              </div>

              <div>
                <label htmlFor="item-type" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Food type <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <select
                  id="item-type"
                  {...register('foodType')}
                  className="flex h-10 w-full rounded-lg border border-input bg-white px-3 text-sm text-charcoal"
                >
                  <option value="VEG">Veg</option>
                  <option value="NON_VEG">Non-Veg</option>
                  <option value="VEGAN">Vegan</option>
                  <option value="EGG">Egg</option>
                </select>
              </div>

              <div>
                <label htmlFor="item-price" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Price (₹) <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input id="item-price" type="number" step="0.01" min="0.01" {...register('price')} />
                <FieldError id="item-price-err" message={errors.price?.message} />
              </div>

              <div>
                <label htmlFor="item-discount" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Discounted price (₹)
                </label>
                <Input
                  id="item-discount"
                  type="number"
                  step="0.01"
                  min="0"
                  placeholder="Optional"
                  {...register('discountedPrice')}
                />
                <FieldError id="item-discount-err" message={errors.discountedPrice?.message} />
              </div>

              <div>
                <label htmlFor="item-prep" className="mb-1.5 block text-sm font-medium text-charcoal">
                  Prep time (minutes) <span aria-hidden="true" className="text-brand-text">*</span>
                </label>
                <Input
                  id="item-prep"
                  type="number"
                  min="1"
                  max="180"
                  {...register('preparationTimeMinutes')}
                />
                <FieldError id="item-prep-err" message={errors.preparationTimeMinutes?.message} />
              </div>
            </div>

            <div>
              <label htmlFor="item-desc" className="mb-1.5 block text-sm font-medium text-charcoal">
                Description
              </label>
              <textarea
                id="item-desc"
                rows={3}
                className="flex w-full rounded-lg border border-input bg-white px-3 py-2 text-sm text-charcoal"
                placeholder="Ingredients, spice level, portion size..."
                {...register('description')}
              />
            </div>

            <div className="flex flex-wrap gap-6 pt-2">
              <label className="inline-flex cursor-pointer items-center gap-2 text-sm font-medium text-charcoal">
                <input
                  type="checkbox"
                  {...register('isAvailable')}
                  className="h-4 w-4 rounded border-input accent-brand"
                />
                Available for ordering
              </label>
              <label className="inline-flex cursor-pointer items-center gap-2 text-sm font-medium text-charcoal">
                <input
                  type="checkbox"
                  {...register('isFeatured')}
                  className="h-4 w-4 rounded border-input accent-brand"
                />
                Highlight as featured dish
              </label>
            </div>
          </CardContent>
        </Card>

        <div className="space-y-4">
          <Card>
            <CardHeader>
              <CardTitle>Food Photograph</CardTitle>
              <CardDescription>Optional dish photo shown on customer menus.</CardDescription>
            </CardHeader>
            <CardContent>
              <ImageUploader
                label="Item Image"
                imageType="MENU_ITEM"
                value={imageUrl}
                onChange={setImageUrl}
              />
            </CardContent>
          </Card>

          <div className="flex items-center justify-end gap-2">
            <Button variant="outline" asChild>
              <Link to="/restaurant/menu">Cancel</Link>
            </Button>
            <Button type="submit" disabled={isSaving}>
              {isSaving ? (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              ) : (
                <Save className="h-4 w-4" aria-hidden="true" />
              )}
              {isEdit ? 'Save changes' : 'Create item'}
            </Button>
          </div>
        </div>
      </form>
    </div>
  );
}
