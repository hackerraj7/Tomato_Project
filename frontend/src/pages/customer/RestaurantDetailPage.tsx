import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import * as Dialog from '@radix-ui/react-dialog';
import {
  ArrowLeft,
  Clock,
  Loader2,
  MapPin,
  Minus,
  Plus,
  ShoppingBag,
  Star,
  Store,
  UtensilsCrossed,
  X,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import { ErrorState } from '@/components/common/ErrorState';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { FoodTypeBadge } from '@/components/restaurant/FoodTypeBadge';
import {
  useAddCartItem,
  usePublicMenu,
  usePublicRestaurantDetail,
  usePublicRestaurantHours,
} from '@/hooks/useCustomer';
import { useUiStore } from '@/stores/ui.store';
import { env } from '@/config/env';
import type { MenuItemDto } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';

function resolveImage(url: string | null): string | null {
  if (!url) return null;
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  return `${env.apiBaseUrl}${url}`;
}

export function RestaurantDetailPage() {
  const { restaurantId } = useParams<{ restaurantId: string }>();
  const { data: restaurant, isLoading: restLoading, isError: restError } =
    usePublicRestaurantDetail(restaurantId);
  const { data: menu, isLoading: menuLoading } = usePublicMenu(restaurantId);
  const { data: hours } = usePublicRestaurantHours(restaurantId);
  const addMutation = useAddCartItem();
  const addToast = useUiStore((s) => s.addToast);

  const [selectedItem, setSelectedItem] = useState<MenuItemDto | null>(null);
  const [modalQty, setModalQty] = useState(1);
  const [conflictItem, setConflictItem] = useState<{ item: MenuItemDto; qty: number } | null>(null);
  const [showHours, setShowHours] = useState(false);

  const handleAddToCart = async (item: MenuItemDto, qty: number, replaceCart = false) => {
    try {
      await addMutation.mutateAsync({ menuItemId: item.id, quantity: qty, replaceCart });
      addToast({
        variant: 'success',
        title: 'Added to cart',
        description: `${qty} × ${item.itemName}`,
      });
      setSelectedItem(null);
      setConflictItem(null);
      setModalQty(1);
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      if (apiErr.code === 'CART_RESTAURANT_CONFLICT') {
        setConflictItem({ item, qty });
        return;
      }
      addToast({
        variant: 'error',
        title: 'Unable to add item',
        description: apiErr.message || 'Please try again.',
      });
    }
  };

  if (restLoading || menuLoading) {
    return (
      <div className="space-y-6">
        <Skeleton className="h-52 w-full rounded-2xl" />
        <Skeleton className="h-80 w-full rounded-2xl" />
      </div>
    );
  }

  if (restError || !restaurant) {
    return (
      <ErrorState
        title="Restaurant unavailable"
        message="This restaurant may be pending approval, suspended, or does not exist."
      />
    );
  }

  const banner = resolveImage(restaurant.bannerImageUrl);
  const logo = resolveImage(restaurant.restaurantImageUrl);

  return (
    <div className="space-y-6">
      <Button variant="ghost" size="sm" asChild>
        <Link to="/customer">
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to restaurants
        </Link>
      </Button>

      {/* Store Header Card */}
      <section className="overflow-hidden rounded-2xl border border-border bg-white shadow-subtle">
        <div className="relative h-44 bg-warm sm:h-56">
          {banner ? (
            <img src={banner} alt={restaurant.restaurantName} className="h-full w-full object-cover" />
          ) : (
            <div className="flex h-full items-center justify-center text-muted-foreground/40">
              <Store className="h-12 w-12" aria-hidden="true" />
            </div>
          )}
          <div className="absolute right-4 top-4">
            <Badge variant={restaurant.isOpen ? 'success' : 'neutral'}>
              {restaurant.isOpen ? 'Open for ordering' : 'Currently closed'}
            </Badge>
          </div>
        </div>

        <div className="flex flex-col gap-4 p-5 sm:flex-row sm:items-start sm:justify-between sm:p-6">
          <div className="flex items-start gap-4">
            {logo && (
              <img
                src={logo}
                alt={`${restaurant.restaurantName} logo`}
                className="h-16 w-16 shrink-0 rounded-xl border border-border object-cover"
              />
            )}
            <div className="space-y-1">
              <h1 className="text-2xl font-bold tracking-tight text-charcoal">
                {restaurant.restaurantName}
              </h1>
              <p className="text-sm text-muted-foreground">
                {restaurant.cuisineTypes.join(' · ')}
              </p>
              {restaurant.description && (
                <p className="max-w-2xl text-xs leading-relaxed text-muted-foreground">
                  {restaurant.description}
                </p>
              )}
              <div className="flex flex-wrap items-center gap-4 pt-2 text-xs text-muted-foreground">
                <span className="inline-flex items-center gap-1">
                  <MapPin className="h-3.5 w-3.5" aria-hidden="true" />
                  {restaurant.addressLine}, {restaurant.city}
                </span>
                <span className="inline-flex items-center gap-1">
                  <Clock className="h-3.5 w-3.5" aria-hidden="true" />
                  {restaurant.averagePreparationMinutes} min prep
                </span>
                <span className="font-semibold text-charcoal">
                  Min order ₹{Number(restaurant.minimumOrderAmount).toFixed(2)}
                </span>
              </div>
            </div>
          </div>

          {hours && hours.length > 0 && (
            <Button variant="outline" size="sm" onClick={() => setShowHours((v) => !v)}>
              <Clock className="h-3.5 w-3.5" aria-hidden="true" />
              {showHours ? 'Hide hours' : 'View hours'}
            </Button>
          )}
        </div>

        {showHours && hours && (
          <div className="border-t border-border bg-warm/60 px-6 py-4">
            <h2 className="mb-2 text-xs font-semibold uppercase tracking-wider text-muted-foreground">
              Operating Hours
            </h2>
            <div className="grid gap-1.5 text-xs sm:grid-cols-2 lg:grid-cols-4">
              {hours.map((h) => (
                <div key={h.dayOfWeek} className="flex items-center justify-between rounded-md bg-white px-3 py-1.5 border border-border">
                  <span className="font-medium text-charcoal">
                    {h.dayOfWeek.slice(0, 3)}
                  </span>
                  <span className="text-muted-foreground">
                    {h.isClosed
                      ? 'Closed'
                      : `${h.openingTime?.slice(0, 5)} – ${h.closingTime?.slice(0, 5)}${h.isOvernight ? ' (+1)' : ''}`}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}
      </section>

      {!restaurant.isOpen && (
        <div
          role="status"
          className="rounded-xl border border-warning/30 bg-warning-soft px-4 py-3 text-xs font-medium text-warning"
        >
          This restaurant is currently closed. You can browse its menu, but adding items to cart is
          paused until it reopens.
        </div>
      )}

      {/* Category Jump Bar */}
      {menu && menu.categories.length > 0 && (
        <nav aria-label="Menu categories" className="flex flex-wrap gap-2">
          {menu.categories.map((section) => (
            <a
              key={section.categoryId}
              href={`#cat-${section.categoryId}`}
              className="rounded-full border border-border bg-white px-3.5 py-1.5 text-xs font-semibold text-charcoal hover:border-brand-muted hover:text-brand-text"
            >
              {section.categoryName} ({section.items.length})
            </a>
          ))}
        </nav>
      )}

      {/* Menu Sections */}
      {!menu || menu.categories.length === 0 ? (
        <p className="rounded-xl border border-dashed border-border bg-white p-8 text-center text-sm text-muted-foreground">
          No menu items published yet.
        </p>
      ) : (
        <div className="space-y-8">
          {menu.categories.map((section) => (
            <section
              key={section.categoryId}
              id={`cat-${section.categoryId}`}
              className="scroll-mt-24 space-y-3"
            >
              <div>
                <h2 className="text-lg font-bold text-charcoal">{section.categoryName}</h2>
                {section.description && (
                  <p className="text-xs text-muted-foreground">{section.description}</p>
                )}
              </div>

              {section.items.length === 0 ? (
                <p className="text-xs text-muted-foreground">No items in this category yet.</p>
              ) : (
                <div className="grid gap-4 md:grid-cols-2">
                  {section.items.map((item) => {
                    const img = resolveImage(item.imageUrl);
                    const hasDiscount =
                      item.discountedPrice != null && item.discountedPrice < item.price;
                    const canAdd = restaurant.isOpen && item.isAvailable;

                    return (
                      <Card key={item.id} className="overflow-hidden">
                        <CardContent className="flex gap-4 p-4">
                          <div className="min-w-0 flex-1 space-y-1.5">
                            <div className="flex flex-wrap items-center gap-1.5">
                              <FoodTypeBadge foodType={item.foodType} />
                              {item.isFeatured && (
                                <Badge variant="default" className="text-[10px]">
                                  <Star className="h-2.5 w-2.5 fill-brand-text" aria-hidden="true" />
                                  Featured
                                </Badge>
                              )}
                              {!item.isAvailable && (
                                <Badge variant="neutral" className="text-[10px]">
                                  Unavailable
                                </Badge>
                              )}
                            </div>

                            <button
                              type="button"
                              onClick={() => {
                                setSelectedItem(item);
                                setModalQty(1);
                              }}
                              className="block text-left text-sm font-bold text-charcoal hover:text-brand-text"
                            >
                              {item.itemName}
                            </button>

                            {item.description && (
                              <p className="line-clamp-2 text-xs text-muted-foreground">
                                {item.description}
                              </p>
                            )}

                            <div className="flex items-center gap-2 pt-1 tabular-nums">
                              <span className="text-sm font-bold text-charcoal">
                                ₹{Number(hasDiscount ? item.discountedPrice : item.price).toFixed(2)}
                              </span>
                              {hasDiscount && (
                                <span className="text-xs text-muted-foreground line-through">
                                  ₹{Number(item.price).toFixed(2)}
                                </span>
                              )}
                            </div>
                          </div>

                          <div className="flex w-28 shrink-0 flex-col items-center justify-between gap-2">
                            <button
                              type="button"
                              onClick={() => {
                                setSelectedItem(item);
                                setModalQty(1);
                              }}
                              aria-label={`View details for ${item.itemName}`}
                              className="h-24 w-28 overflow-hidden rounded-xl border border-border bg-warm"
                            >
                              {img ? (
                                <img
                                  src={img}
                                  alt={item.itemName}
                                  className="h-full w-full object-cover"
                                />
                              ) : (
                                <div className="flex h-full items-center justify-center text-muted-foreground/40">
                                  <UtensilsCrossed className="h-6 w-6" aria-hidden="true" />
                                </div>
                              )}
                            </button>

                            <Button
                              size="sm"
                              variant={canAdd ? 'default' : 'outline'}
                              disabled={!canAdd || addMutation.isPending}
                              onClick={() => void handleAddToCart(item, 1)}
                              className="h-8 w-full text-xs"
                            >
                              {canAdd ? 'Add' : 'Unavailable'}
                            </Button>
                          </div>
                        </CardContent>
                      </Card>
                    );
                  })}
                </div>
              )}
            </section>
          ))}
        </div>
      )}

      {/* Food Detail Modal */}
      <Dialog.Root
        open={Boolean(selectedItem)}
        onOpenChange={(open) => {
          if (!open) setSelectedItem(null);
        }}
      >
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40" />
          <Dialog.Content className="fixed left-1/2 top-1/2 z-50 w-[calc(100%-2rem)] max-w-md -translate-x-1/2 -translate-y-1/2 overflow-hidden rounded-2xl border border-border bg-white shadow-card">
            {selectedItem && (
              <>
                <div className="relative h-48 bg-warm">
                  {resolveImage(selectedItem.imageUrl) ? (
                    <img
                      src={resolveImage(selectedItem.imageUrl)!}
                      alt={selectedItem.itemName}
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full items-center justify-center text-muted-foreground/40">
                      <UtensilsCrossed className="h-10 w-10" aria-hidden="true" />
                    </div>
                  )}
                  <Dialog.Close asChild>
                    <Button
                      variant="secondary"
                      size="icon"
                      aria-label="Close food details"
                      className="absolute right-3 top-3 h-8 w-8 rounded-full bg-white/95"
                    >
                      <X className="h-4 w-4" aria-hidden="true" />
                    </Button>
                  </Dialog.Close>
                </div>

                <div className="space-y-4 p-5">
                  <div className="space-y-1">
                    <div className="flex items-center gap-2">
                      <FoodTypeBadge foodType={selectedItem.foodType} />
                      <span className="text-xs text-muted-foreground">
                        {selectedItem.preparationTimeMinutes} min prep
                      </span>
                    </div>
                    <Dialog.Title className="text-lg font-bold text-charcoal">
                      {selectedItem.itemName}
                    </Dialog.Title>
                    <Dialog.Description className="text-xs text-muted-foreground">
                      From {restaurant.restaurantName}
                    </Dialog.Description>
                    {selectedItem.description && (
                      <p className="pt-1 text-sm text-charcoal/90">{selectedItem.description}</p>
                    )}
                  </div>

                  <div className="flex items-center justify-between border-t border-border pt-4">
                    <div className="flex items-center gap-2 rounded-lg border border-border bg-warm p-1">
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-7 w-7"
                        aria-label="Decrease quantity"
                        disabled={modalQty <= 1}
                        onClick={() => setModalQty((q) => Math.max(1, q - 1))}
                      >
                        <Minus className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                      <span className="w-6 text-center text-sm font-semibold tabular-nums">
                        {modalQty}
                      </span>
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-7 w-7"
                        aria-label="Increase quantity"
                        onClick={() => setModalQty((q) => Math.min(99, q + 1))}
                      >
                        <Plus className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                    </div>

                    <Button
                      disabled={!restaurant.isOpen || !selectedItem.isAvailable || addMutation.isPending}
                      onClick={() => void handleAddToCart(selectedItem, modalQty)}
                    >
                      {addMutation.isPending ? (
                        <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                      ) : (
                        <ShoppingBag className="h-4 w-4" aria-hidden="true" />
                      )}
                      Add · ₹
                      {(
                        Number(
                          selectedItem.discountedPrice != null &&
                            selectedItem.discountedPrice < selectedItem.price
                            ? selectedItem.discountedPrice
                            : selectedItem.price,
                        ) * modalQty
                      ).toFixed(2)}
                    </Button>
                  </div>
                </div>
              </>
            )}
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>

      {/* Replace Cart Confirmation */}
      <ConfirmDialog
        open={Boolean(conflictItem)}
        onOpenChange={(open) => {
          if (!open) setConflictItem(null);
        }}
        title="Replace items in cart?"
        description="Your cart already contains items from another restaurant. Replacing it will remove existing items so you can order from this kitchen."
        confirmLabel="Replace cart"
        destructive={false}
        isLoading={addMutation.isPending}
        onConfirm={() => {
          if (conflictItem) {
            void handleAddToCart(conflictItem.item, conflictItem.qty, true);
          }
        }}
      />
    </div>
  );
}
