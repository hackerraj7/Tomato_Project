import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Clock, Loader2, MapPin, ShieldCheck, ShoppingBag } from 'lucide-react';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { useCreateOrder, useMyAddresses, useMyCart } from '@/hooks/useCustomer';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';

function generateIdempotencyKey(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `order-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

export function CustomerCheckoutPage() {
  const { data: cart, isLoading: cartLoading } = useMyCart();
  const { data: addresses, isLoading: addrLoading } = useMyAddresses();
  const createOrderMutation = useCreateOrder();
  const addToast = useUiStore((s) => s.addToast);
  const navigate = useNavigate();

  const [selectedAddressId, setSelectedAddressId] = useState<string>('');
  const [specialInstructions, setSpecialInstructions] = useState('');
  // Stable key per checkout attempt prevents duplicate orders on retries or double-clicks.
  const idempotencyKeyRef = useRef<string>(generateIdempotencyKey());

  useEffect(() => {
    if (!selectedAddressId && addresses && addresses.length > 0) {
      const def = addresses.find((a) => a.isDefault) ?? addresses[0];
      if (def) setSelectedAddressId(def.id);
    }
  }, [addresses, selectedAddressId]);

  const handlePlaceOrder = async () => {
    if (!selectedAddressId) {
      addToast({
        variant: 'error',
        title: 'Select a delivery address',
        description: 'Please pick or add a delivery address before placing your order.',
      });
      return;
    }

    try {
      const order = await createOrderMutation.mutateAsync({
        payload: {
          deliveryAddressId: selectedAddressId,
          specialInstructions: specialInstructions.trim() || undefined,
        },
        idempotencyKey: idempotencyKeyRef.current,
      });
      addToast({
        variant: 'success',
        title: 'Order placed',
        description: `Order ${order.orderNumber} created with payment status PENDING.`,
      });
      navigate(`/customer/orders/${order.id}`, { replace: true });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Could not place order',
        description: apiErr.message || 'Please review your cart and delivery address.',
      });
    }
  };

  if (cartLoading || addrLoading) {
    return <Skeleton className="h-96 w-full rounded-2xl" />;
  }

  if (!cart || cart.items.length === 0) {
    return (
      <EmptyState
        icon={ShoppingBag}
        title="Nothing to check out"
        description="Add items from a restaurant menu before proceeding to checkout."
        action={
          <Button asChild>
            <Link to="/customer">Browse restaurants</Link>
          </Button>
        }
      />
    );
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Checkout</h1>
        <p className="text-sm text-muted-foreground">
          Review your order from <strong className="text-charcoal">{cart.restaurantName}</strong>.
        </p>
      </div>

      <div className="grid gap-6 lg:grid-cols-[1.4fr_0.9fr]">
        <div className="space-y-5">
          {/* Delivery Address Picker */}
          <Card>
            <CardHeader className="flex flex-row items-center justify-between gap-3">
              <div>
                <CardTitle>Delivery Address</CardTitle>
                <CardDescription>Choose where your order should be delivered.</CardDescription>
              </div>
              <Button variant="outline" size="sm" asChild>
                <Link to="/customer/addresses">Manage</Link>
              </Button>
            </CardHeader>
            <CardContent className="space-y-2.5">
              {!addresses || addresses.length === 0 ? (
                <div className="rounded-lg border border-dashed border-border p-4 text-center text-xs text-muted-foreground">
                  No saved addresses found.{' '}
                  <Link to="/customer/addresses" className="font-semibold text-brand-text hover:underline">
                    Add an address
                  </Link>{' '}
                  to continue.
                </div>
              ) : (
                addresses.map((addr) => {
                  const selected = addr.id === selectedAddressId;
                  return (
                    <label
                      key={addr.id}
                      className={`flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition-colors ${
                        selected ? 'border-brand bg-brand-soft/40' : 'border-border bg-white hover:bg-warm/50'
                      }`}
                    >
                      <input
                        type="radio"
                        name="deliveryAddress"
                        value={addr.id}
                        checked={selected}
                        onChange={() => setSelectedAddressId(addr.id)}
                        className="mt-1 accent-brand"
                      />
                      <div className="min-w-0 flex-1 text-xs">
                        <div className="flex items-center gap-2">
                          <MapPin className="h-3.5 w-3.5 text-brand-text" aria-hidden="true" />
                          <span className="font-bold text-charcoal">{addr.addressLabel}</span>
                          {addr.isDefault && <Badge variant="success">Default</Badge>}
                        </div>
                        <p className="mt-1 font-medium text-charcoal">
                          {addr.recipientName} · {addr.phoneNumber}
                        </p>
                        <p className="text-muted-foreground">
                          {addr.addressLine}, {addr.city}, {addr.state} {addr.postalCode}
                        </p>
                      </div>
                    </label>
                  );
                })
              )}
            </CardContent>
          </Card>

          {/* Special Instructions */}
          <Card>
            <CardHeader>
              <CardTitle>Special Instructions</CardTitle>
            </CardHeader>
            <CardContent>
              <label htmlFor="checkout-instr" className="visually-hidden">
                Special instructions for restaurant or delivery
              </label>
              <Input
                id="checkout-instr"
                placeholder="Extra napkins, less spicy, leave with security..."
                value={specialInstructions}
                onChange={(e) => setSpecialInstructions(e.target.value)}
                maxLength={500}
              />
            </CardContent>
          </Card>

          {/* Payment Next Step Notice */}
          <div className="flex items-start gap-2.5 rounded-xl border border-warning/30 bg-warning-soft px-4 py-3 text-xs text-warning">
            <Clock className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <p className="leading-relaxed">
              <strong className="font-semibold">Payment status: PENDING.</strong> Place your order
              to lock item price snapshots, then select your payment method (UPI, Card, Net Banking,
              or Wallet) on the next screen.
            </p>
          </div>
        </div>

        {/* Order Review Summary */}
        <Card className="h-fit">
          <CardHeader>
            <CardTitle>Order Summary</CardTitle>
            <CardDescription>{cart.totalItems} item(s)</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4 text-sm">
            <ul className="divide-y divide-border text-xs">
              {cart.items.map((item) => (
                <li key={item.id} className="flex justify-between gap-2 py-2">
                  <span className="truncate text-charcoal">
                    {item.quantity} × {item.itemName}
                  </span>
                  <span className="shrink-0 font-medium tabular-nums text-charcoal">
                    ₹{Number(item.subtotal).toFixed(2)}
                  </span>
                </li>
              ))}
            </ul>

            <div className="space-y-2 border-t border-border pt-3 text-sm">
              <div className="flex justify-between">
                <span className="text-muted-foreground">Subtotal</span>
                <span className="tabular-nums">₹{Number(cart.subtotal).toFixed(2)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Delivery fee</span>
                <span className="tabular-nums">
                  {Number(cart.deliveryFee) === 0 ? 'FREE' : `₹${Number(cart.deliveryFee).toFixed(2)}`}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Tax (5% GST)</span>
                <span className="tabular-nums">₹{Number(cart.taxAmount).toFixed(2)}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-muted-foreground">Discount</span>
                <span className="tabular-nums">₹{Number(cart.discountAmount).toFixed(2)}</span>
              </div>
              <div className="flex justify-between border-t border-border pt-3 text-base font-bold text-charcoal">
                <span>Total</span>
                <span className="tabular-nums">₹{Number(cart.estimatedTotal).toFixed(2)}</span>
              </div>
            </div>

            <Button
              className="w-full"
              disabled={
                createOrderMutation.isPending ||
                !selectedAddressId ||
                !cart.restaurantOrderable ||
                cart.hasUnavailableItems
              }
              onClick={() => void handlePlaceOrder()}
            >
              {createOrderMutation.isPending && (
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              )}
              {createOrderMutation.isPending ? 'Placing order...' : 'Place order'}
            </Button>

            <p className="flex items-center justify-center gap-1.5 text-[11px] text-muted-foreground">
              <ShieldCheck className="h-3.5 w-3.5 text-success" aria-hidden="true" />
              Totals are recalculated authoritatively on the server.
            </p>
          </CardContent>
        </Card>
      </div>
    </div>
  );
}
