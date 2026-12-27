import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  Minus,
  Plus,
  ShoppingBag,
  Trash2,
  UtensilsCrossed,
} from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { FoodTypeBadge } from '@/components/restaurant/FoodTypeBadge';
import {
  useClearCart,
  useMyCart,
  useRemoveCartItem,
  useUpdateCartItem,
} from '@/hooks/useCustomer';
import { useUiStore } from '@/stores/ui.store';
import { env } from '@/config/env';
import type { NormalizedApiError } from '@/lib/api-client';

function resolveImage(url: string | null): string | null {
  if (!url) return null;
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  return `${env.apiBaseUrl}${url}`;
}

export function CustomerCartPage() {
  const { data: cart, isLoading } = useMyCart();
  const updateQty = useUpdateCartItem();
  const removeItem = useRemoveCartItem();
  const clearCart = useClearCart();
  const addToast = useUiStore((s) => s.addToast);
  const [confirmClear, setConfirmClear] = useState(false);

  const handleQty = async (itemId: string, nextQty: number) => {
    try {
      if (nextQty <= 0) {
        await removeItem.mutateAsync(itemId);
      } else {
        await updateQty.mutateAsync({ itemId, quantity: nextQty });
      }
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Cart update failed', description: apiErr.message });
    }
  };

  const handleClear = async () => {
    try {
      await clearCart.mutateAsync();
      setConfirmClear(false);
      addToast({ variant: 'info', title: 'Cart cleared' });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Failed to clear cart', description: apiErr.message });
    }
  };

  if (isLoading) return <Skeleton className="h-80 w-full rounded-2xl" />;

  if (!cart || cart.items.length === 0) {
    return (
      <EmptyState
        icon={ShoppingBag}
        title="Your cart is empty"
        description="Explore restaurants and add dishes to build your order."
        action={
          <Button asChild>
            <Link to="/customer">Browse restaurants</Link>
          </Button>
        }
      />
    );
  }

  const belowMinimum = Number(cart.subtotal) < Number(cart.minimumOrderAmount);
  const canCheckout = cart.restaurantOrderable && !cart.hasUnavailableItems && !belowMinimum;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">Shopping Cart</h1>
          <p className="text-sm text-muted-foreground">
            Ordering from{' '}
            <Link
              to={`/customer/restaurants/${cart.restaurantId}`}
              className="font-semibold text-brand-text hover:underline"
            >
              {cart.restaurantName}
            </Link>
          </p>
        </div>
        <Button variant="ghost" size="sm" onClick={() => setConfirmClear(true)}>
          <Trash2 className="h-3.5 w-3.5 text-destructive" aria-hidden="true" />
          Clear cart
        </Button>
      </div>

      {!cart.restaurantOrderable && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-warning/30 bg-warning-soft p-3.5 text-xs font-medium text-warning"
        >
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>
            {cart.restaurantName} is currently closed or unavailable. Remove items or wait for it to
            reopen before placing an order.
          </span>
        </div>
      )}

      {cart.hasUnavailableItems && (
        <div
          role="alert"
          className="flex items-start gap-2.5 rounded-xl border border-destructive/30 bg-red-50 p-3.5 text-xs font-medium text-destructive"
        >
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>One or more items in your cart are unavailable. Remove them to proceed.</span>
        </div>
      )}

      <div className="grid gap-6 lg:grid-cols-[1.5fr_0.85fr]">
        <Card>
          <CardContent className="divide-y divide-border p-0">
            {cart.items.map((item) => {
              const img = resolveImage(item.imageUrl);
              return (
                <div key={item.id} className="flex items-center gap-4 p-4">
                  <div className="h-16 w-16 shrink-0 overflow-hidden rounded-xl border border-border bg-warm">
                    {img ? (
                      <img src={img} alt={item.itemName} className="h-full w-full object-cover" />
                    ) : (
                      <div className="flex h-full items-center justify-center text-muted-foreground/40">
                        <UtensilsCrossed className="h-5 w-5" aria-hidden="true" />
                      </div>
                    )}
                  </div>

                  <div className="min-w-0 flex-1 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <p className="truncate text-sm font-semibold text-charcoal">{item.itemName}</p>
                      <FoodTypeBadge foodType={item.foodType} />
                    </div>
                    <p className="text-xs text-muted-foreground tabular-nums">
                      ₹{Number(item.unitPrice).toFixed(2)} each
                    </p>
                    {!item.isAvailable && (
                      <p className="text-xs font-medium text-destructive">Currently unavailable</p>
                    )}
                  </div>

                  <div className="flex flex-col items-end gap-2">
                    <span className="text-sm font-bold tabular-nums text-charcoal">
                      ₹{Number(item.subtotal).toFixed(2)}
                    </span>
                    <div className="flex items-center gap-1 rounded-lg border border-border bg-warm p-0.5">
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-7 w-7"
                        aria-label={`Decrease quantity for ${item.itemName}`}
                        onClick={() => void handleQty(item.id, item.quantity - 1)}
                      >
                        <Minus className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                      <span className="w-6 text-center text-xs font-semibold tabular-nums">
                        {item.quantity}
                      </span>
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-7 w-7"
                        aria-label={`Increase quantity for ${item.itemName}`}
                        disabled={!item.isAvailable}
                        onClick={() => void handleQty(item.id, item.quantity + 1)}
                      >
                        <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                    </div>
                  </div>
                </div>
              );
            })}
          </CardContent>
        </Card>

        <Card className="h-fit">
          <CardHeader>
            <CardTitle>Bill Summary</CardTitle>
          </CardHeader>
          <CardContent className="space-y-3 text-sm">
            <div className="flex justify-between">
              <span className="text-muted-foreground">Subtotal</span>
              <span className="tabular-nums font-medium">₹{Number(cart.subtotal).toFixed(2)}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-muted-foreground">Delivery fee</span>
              <span className="tabular-nums font-medium">
                {Number(cart.deliveryFee) === 0 ? 'FREE' : `₹${Number(cart.deliveryFee).toFixed(2)}`}
              </span>
            </div>
            <div className="flex justify-between">
              <span className="text-muted-foreground">Tax (5% GST)</span>
              <span className="tabular-nums font-medium">₹{Number(cart.taxAmount).toFixed(2)}</span>
            </div>
            <div className="flex justify-between border-t border-border pt-3 text-base font-bold text-charcoal">
              <span>Estimated Total</span>
              <span className="tabular-nums">₹{Number(cart.estimatedTotal).toFixed(2)}</span>
            </div>

            {belowMinimum && (
              <p className="text-xs font-medium text-warning">
                Minimum order amount is ₹{Number(cart.minimumOrderAmount).toFixed(2)}.
              </p>
            )}

            <Button className="w-full" disabled={!canCheckout} asChild={canCheckout}>
              {canCheckout ? (
                <Link to="/customer/checkout">
                  Proceed to checkout
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Link>
              ) : (
                <span>Proceed to checkout</span>
              )}
            </Button>

            <Button variant="outline" className="w-full" asChild>
              <Link to={`/customer/restaurants/${cart.restaurantId}`}>Add more items</Link>
            </Button>
          </CardContent>
        </Card>
      </div>

      <ConfirmDialog
        open={confirmClear}
        onOpenChange={setConfirmClear}
        title="Clear your cart?"
        description="All items in your active cart will be removed."
        confirmLabel="Clear cart"
        isLoading={clearCart.isPending}
        onConfirm={() => void handleClear()}
      />
    </div>
  );
}
