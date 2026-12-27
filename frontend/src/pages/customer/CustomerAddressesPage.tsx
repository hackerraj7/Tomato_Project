import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { CheckCircle2, Home, Loader2, MapPin, Pencil, Plus, Trash2, Briefcase } from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { FieldError } from '@/components/auth/FieldError';
import {
  useCreateAddress,
  useDeleteAddress,
  useMyAddresses,
  useSetDefaultAddress,
  useUpdateAddress,
} from '@/hooks/useCustomer';
import { useUiStore } from '@/stores/ui.store';
import type { AddressLabel, CustomerAddressDto } from '@/types/customer';
import type { NormalizedApiError } from '@/lib/api-client';

const addressSchema = z.object({
  addressLabel: z.enum(['HOME', 'WORK', 'OTHER']),
  recipientName: z.string().trim().min(2, 'Recipient name is required.').max(120),
  phoneNumber: z
    .string()
    .trim()
    .regex(/^\+?[0-9]{10,15}$/, 'Enter a valid phone number (10–15 digits).'),
  addressLine: z.string().trim().min(3, 'Street address is required.').max(255),
  landmark: z.string().trim().max(150).optional(),
  city: z.string().trim().min(2, 'City is required.').max(100),
  state: z.string().trim().min(2, 'State is required.').max(100),
  postalCode: z.string().trim().min(3, 'Postal code is required.').max(20),
  country: z.string().trim().min(2).max(80),
  deliveryInstructions: z.string().trim().max(400).optional(),
  isDefault: z.boolean(),
});

type FormValues = z.infer<typeof addressSchema>;

const EMPTY_DEFAULTS: FormValues = {
  addressLabel: 'HOME',
  recipientName: '',
  phoneNumber: '',
  addressLine: '',
  landmark: '',
  city: '',
  state: '',
  postalCode: '',
  country: 'India',
  deliveryInstructions: '',
  isDefault: false,
};

function labelIcon(label: AddressLabel) {
  if (label === 'HOME') return Home;
  if (label === 'WORK') return Briefcase;
  return MapPin;
}

export function CustomerAddressesPage() {
  const { data: addresses, isLoading } = useMyAddresses();
  const createMutation = useCreateAddress();
  const updateMutation = useUpdateAddress();
  const defaultMutation = useSetDefaultAddress();
  const deleteMutation = useDeleteAddress();
  const addToast = useUiStore((s) => s.addToast);

  const [editing, setEditing] = useState<CustomerAddressDto | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<CustomerAddressDto | null>(null);

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(addressSchema),
    defaultValues: EMPTY_DEFAULTS,
  });

  const onSubmit = async (values: FormValues) => {
    const payload = {
      ...values,
      landmark: values.landmark || undefined,
      deliveryInstructions: values.deliveryInstructions || undefined,
    };

    try {
      if (editing) {
        await updateMutation.mutateAsync({ id: editing.id, payload });
        addToast({ variant: 'success', title: 'Address updated' });
      } else {
        await createMutation.mutateAsync(payload);
        addToast({ variant: 'success', title: 'Address saved' });
      }
      setEditing(null);
      reset(EMPTY_DEFAULTS);
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Unable to save address', description: apiErr.message });
    }
  };

  const handleEdit = (addr: CustomerAddressDto) => {
    setEditing(addr);
    reset({
      addressLabel: addr.addressLabel,
      recipientName: addr.recipientName,
      phoneNumber: addr.phoneNumber,
      addressLine: addr.addressLine,
      landmark: addr.landmark ?? '',
      city: addr.city,
      state: addr.state,
      postalCode: addr.postalCode,
      country: addr.country,
      deliveryInstructions: addr.deliveryInstructions ?? '',
      isDefault: addr.isDefault,
    });
  };

  const handleSetDefault = async (id: string) => {
    try {
      await defaultMutation.mutateAsync(id);
      addToast({ variant: 'success', title: 'Default delivery address updated' });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Update failed', description: apiErr.message });
    }
  };

  const handleDelete = async () => {
    if (!deleteTarget) return;
    try {
      await deleteMutation.mutateAsync(deleteTarget.id);
      addToast({ variant: 'success', title: 'Address deleted' });
      setDeleteTarget(null);
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Delete failed', description: apiErr.message });
      setDeleteTarget(null);
    }
  };

  const busy = createMutation.isPending || updateMutation.isPending;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Delivery Addresses</h1>
        <p className="text-sm text-muted-foreground">
          Save multiple delivery locations and choose your default address for checkout.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-[1.1fr_1fr]">
        {/* Address Form */}
        <Card className="h-fit">
          <CardHeader>
            <CardTitle>{editing ? 'Edit address' : 'Add new address'}</CardTitle>
          </CardHeader>
          <CardContent>
            <form onSubmit={handleSubmit(onSubmit)} noValidate className="space-y-4">
              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="addr-label" className="mb-1.5 block text-xs font-medium text-charcoal">
                    Label *
                  </label>
                  <select
                    id="addr-label"
                    {...register('addressLabel')}
                    className="flex h-10 w-full rounded-lg border border-input bg-white px-3 text-sm text-charcoal"
                  >
                    <option value="HOME">Home</option>
                    <option value="WORK">Work</option>
                    <option value="OTHER">Other</option>
                  </select>
                </div>

                <div>
                  <label htmlFor="addr-recipient" className="mb-1.5 block text-xs font-medium text-charcoal">
                    Recipient name *
                  </label>
                  <Input id="addr-recipient" {...register('recipientName')} />
                  <FieldError id="addr-recipient-err" message={errors.recipientName?.message} />
                </div>

                <div>
                  <label htmlFor="addr-phone" className="mb-1.5 block text-xs font-medium text-charcoal">
                    Phone number *
                  </label>
                  <Input id="addr-phone" type="tel" {...register('phoneNumber')} />
                  <FieldError id="addr-phone-err" message={errors.phoneNumber?.message} />
                </div>

                <div>
                  <label htmlFor="addr-landmark" className="mb-1.5 block text-xs font-medium text-charcoal">
                    Landmark
                  </label>
                  <Input id="addr-landmark" placeholder="Optional" {...register('landmark')} />
                </div>
              </div>

              <div>
                <label htmlFor="addr-line" className="mb-1.5 block text-xs font-medium text-charcoal">
                  Street address *
                </label>
                <Input id="addr-line" {...register('addressLine')} />
                <FieldError id="addr-line-err" message={errors.addressLine?.message} />
              </div>

              <div className="grid gap-4 sm:grid-cols-2">
                <div>
                  <label htmlFor="addr-city" className="mb-1.5 block text-xs font-medium text-charcoal">
                    City *
                  </label>
                  <Input id="addr-city" {...register('city')} />
                  <FieldError id="addr-city-err" message={errors.city?.message} />
                </div>

                <div>
                  <label htmlFor="addr-state" className="mb-1.5 block text-xs font-medium text-charcoal">
                    State *
                  </label>
                  <Input id="addr-state" {...register('state')} />
                  <FieldError id="addr-state-err" message={errors.state?.message} />
                </div>

                <div>
                  <label htmlFor="addr-zip" className="mb-1.5 block text-xs font-medium text-charcoal">
                    Postal code *
                  </label>
                  <Input id="addr-zip" {...register('postalCode')} />
                  <FieldError id="addr-zip-err" message={errors.postalCode?.message} />
                </div>

                <div>
                  <label htmlFor="addr-country" className="mb-1.5 block text-xs font-medium text-charcoal">
                    Country *
                  </label>
                  <Input id="addr-country" {...register('country')} />
                </div>
              </div>

              <div>
                <label htmlFor="addr-instr" className="mb-1.5 block text-xs font-medium text-charcoal">
                  Delivery instructions
                </label>
                <Input
                  id="addr-instr"
                  placeholder="Ring bell, leave at gate..."
                  {...register('deliveryInstructions')}
                />
              </div>

              <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-medium text-charcoal">
                <input
                  type="checkbox"
                  {...register('isDefault')}
                  className="h-4 w-4 rounded border-input accent-brand"
                />
                Set as default delivery address
              </label>

              <div className="flex items-center justify-end gap-2 pt-2">
                {editing && (
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => {
                      setEditing(null);
                      reset(EMPTY_DEFAULTS);
                    }}
                  >
                    Cancel
                  </Button>
                )}
                <Button type="submit" disabled={busy}>
                  {busy ? (
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  ) : (
                    <Plus className="h-4 w-4" aria-hidden="true" />
                  )}
                  {editing ? 'Update address' : 'Save address'}
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>

        {/* Saved Addresses */}
        <div className="space-y-3">
          {isLoading ? (
            <Skeleton className="h-48 w-full" />
          ) : !addresses || addresses.length === 0 ? (
            <EmptyState
              icon={MapPin}
              title="No saved addresses"
              description="Add a delivery address so you can complete checkout."
            />
          ) : (
            addresses.map((addr) => {
              const Icon = labelIcon(addr.addressLabel);
              return (
                <Card key={addr.id} className={addr.isDefault ? 'border-brand-muted' : ''}>
                  <CardContent className="space-y-2 p-4">
                    <div className="flex items-start justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <Icon className="h-4 w-4 text-brand-text" aria-hidden="true" />
                        <span className="text-sm font-bold text-charcoal">{addr.addressLabel}</span>
                        {addr.isDefault && (
                          <Badge variant="success">
                            <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
                            Default
                          </Badge>
                        )}
                      </div>
                      <div className="flex items-center gap-1">
                        <Button
                          variant="ghost"
                          size="icon"
                          className="h-8 w-8"
                          aria-label={`Edit ${addr.addressLabel} address`}
                          onClick={() => handleEdit(addr)}
                        >
                          <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                        </Button>
                        <Button
                          variant="ghost"
                          size="icon"
                          className="h-8 w-8 text-destructive hover:bg-red-50"
                          aria-label={`Delete ${addr.addressLabel} address`}
                          onClick={() => setDeleteTarget(addr)}
                        >
                          <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                        </Button>
                      </div>
                    </div>

                    <p className="text-xs font-semibold text-charcoal">
                      {addr.recipientName} · {addr.phoneNumber}
                    </p>
                    <p className="text-xs text-muted-foreground">
                      {addr.addressLine}
                      {addr.landmark ? `, Near ${addr.landmark}` : ''}, {addr.city}, {addr.state}{' '}
                      {addr.postalCode}
                    </p>
                    {addr.deliveryInstructions && (
                      <p className="text-[11px] italic text-muted-foreground">
                        “{addr.deliveryInstructions}”
                      </p>
                    )}

                    {!addr.isDefault && (
                      <Button
                        variant="outline"
                        size="sm"
                        className="mt-1 h-8 text-xs"
                        disabled={defaultMutation.isPending}
                        onClick={() => void handleSetDefault(addr.id)}
                      >
                        Set as default
                      </Button>
                    )}
                  </CardContent>
                </Card>
              );
            })
          )}
        </div>
      </div>

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onOpenChange={(open) => {
          if (!open) setDeleteTarget(null);
        }}
        title="Delete address?"
        description={`Remove "${deleteTarget?.addressLine ?? ''}" from your saved addresses?`}
        confirmLabel="Delete address"
        isLoading={deleteMutation.isPending}
        onConfirm={() => void handleDelete()}
      />
    </div>
  );
}
