import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  BookOpen,
  ChevronLeft,
  ChevronRight,
  Pencil,
  Plus,
  Search,
  Star,
  Trash2,
  UtensilsCrossed,
} from 'lucide-react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import { FoodTypeBadge } from '@/components/restaurant/FoodTypeBadge';
import {
  useDeleteMenuItem,
  useMyCategories,
  useMyMenuItems,
  useToggleMenuItemAvailability,
  useToggleMenuItemFeatured,
} from '@/hooks/useRestaurant';
import { useUiStore } from '@/stores/ui.store';
import { env } from '@/config/env';
import type { FoodType, MenuItemDto } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';

function resolveImage(url: string | null): string | null {
  if (!url) return null;
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  return `${env.apiBaseUrl}${url}`;
}

export function RestaurantMenuPage() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [foodType, setFoodType] = useState<FoodType | ''>('');
  const [availableFilter, setAvailableFilter] = useState<'' | 'true' | 'false'>('');
  const [sort, setSort] = useState('');
  const [deleteTarget, setDeleteTarget] = useState<MenuItemDto | null>(null);

  const { data: categories } = useMyCategories();
  const { data: menuPage, isLoading, isError } = useMyMenuItems({
    page,
    size: 10,
    categoryId: categoryId || undefined,
    foodType,
    available: availableFilter === '' ? '' : availableFilter === 'true',
    search,
    sort,
  });

  const availMutation = useToggleMenuItemAvailability();
  const featuredMutation = useToggleMenuItemFeatured();
  const deleteMutation = useDeleteMenuItem();
  const addToast = useUiStore((s) => s.addToast);

  const handleToggleAvailability = async (item: MenuItemDto) => {
    try {
      await availMutation.mutateAsync({ id: item.id, isAvailable: !item.isAvailable });
      addToast({
        variant: 'success',
        title: item.isAvailable ? 'Marked unavailable' : 'Marked available',
        description: item.itemName,
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Update failed', description: apiErr.message });
    }
  };

  const handleToggleFeatured = async (item: MenuItemDto) => {
    try {
      await featuredMutation.mutateAsync({ id: item.id, isFeatured: !item.isFeatured });
      addToast({
        variant: 'success',
        title: item.isFeatured ? 'Removed from featured' : 'Marked as featured',
        description: item.itemName,
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Update failed', description: apiErr.message });
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    try {
      await deleteMutation.mutateAsync(deleteTarget.id);
      addToast({ variant: 'success', title: 'Menu item deleted' });
      setDeleteTarget(null);
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Delete failed', description: apiErr.message });
      setDeleteTarget(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-xl font-bold tracking-tight text-charcoal">Menu Management</h1>
          <p className="text-sm text-muted-foreground">
            Manage dishes, pricing, food types, featured flags, and stock availability.
          </p>
        </div>
        <Button asChild>
          <Link to="/restaurant/menu/new">
            <Plus className="h-4 w-4" aria-hidden="true" />
            Add menu item
          </Link>
        </Button>
      </div>

      {/* Filters Toolbar */}
      <div className="grid gap-3 rounded-xl border border-border bg-white p-4 sm:grid-cols-2 lg:grid-cols-5">
        <div className="relative lg:col-span-2">
          <label htmlFor="menu-search" className="visually-hidden">
            Search menu items
          </label>
          <Search
            className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            id="menu-search"
            type="search"
            placeholder="Search items..."
            value={search}
            onChange={(e) => {
              setSearch(e.target.value);
              setPage(0);
            }}
            className="pl-9"
          />
        </div>

        <select
          aria-label="Filter by category"
          value={categoryId}
          onChange={(e) => {
            setCategoryId(e.target.value);
            setPage(0);
          }}
          className="h-10 rounded-lg border border-input bg-white px-3 text-sm text-charcoal"
        >
          <option value="">All categories</option>
          {categories?.map((c) => (
            <option key={c.id} value={c.id}>
              {c.categoryName}
            </option>
          ))}
        </select>

        <select
          aria-label="Filter by food type"
          value={foodType}
          onChange={(e) => {
            setFoodType(e.target.value as FoodType | '');
            setPage(0);
          }}
          className="h-10 rounded-lg border border-input bg-white px-3 text-sm text-charcoal"
        >
          <option value="">All food types</option>
          <option value="VEG">Veg</option>
          <option value="NON_VEG">Non-Veg</option>
          <option value="VEGAN">Vegan</option>
          <option value="EGG">Egg</option>
        </select>

        <div className="flex gap-2">
          <select
            aria-label="Filter by availability"
            value={availableFilter}
            onChange={(e) => {
              setAvailableFilter(e.target.value as '' | 'true' | 'false');
              setPage(0);
            }}
            className="h-10 flex-1 rounded-lg border border-input bg-white px-2.5 text-sm text-charcoal"
          >
            <option value="">All stock</option>
            <option value="true">Available</option>
            <option value="false">Unavailable</option>
          </select>

          <select
            aria-label="Sort menu items"
            value={sort}
            onChange={(e) => setSort(e.target.value)}
            className="h-10 flex-1 rounded-lg border border-input bg-white px-2.5 text-sm text-charcoal"
          >
            <option value="">Default</option>
            <option value="price_asc">Price ↑</option>
            <option value="price_desc">Price ↓</option>
            <option value="name_asc">Name A–Z</option>
            <option value="newest">Newest</option>
          </select>
        </div>
      </div>

      {isLoading ? (
        <Skeleton className="h-72 w-full" />
      ) : isError ? (
        <EmptyState
          icon={BookOpen}
          title="Set up your restaurant profile first"
          description="Create your restaurant profile before adding categories and menu items."
          action={
            <Button asChild>
              <Link to="/restaurant/profile">Go to Profile</Link>
            </Button>
          }
        />
      ) : !menuPage || menuPage.content.length === 0 ? (
        <EmptyState
          icon={UtensilsCrossed}
          title="No menu items found"
          description="Add your first dish or clear active search filters."
          action={
            <Button asChild>
              <Link to="/restaurant/menu/new">
                <Plus className="h-4 w-4" aria-hidden="true" />
                Add menu item
              </Link>
            </Button>
          }
        />
      ) : (
        <div className="space-y-4">
          <div className="overflow-x-auto rounded-xl border border-border bg-white">
            <table className="w-full min-w-[760px] text-left text-sm">
              <thead>
                <tr className="border-b border-border bg-muted/40 text-xs font-semibold text-muted-foreground">
                  <th scope="col" className="px-4 py-3">Item</th>
                  <th scope="col" className="px-4 py-3">Category</th>
                  <th scope="col" className="px-4 py-3">Type</th>
                  <th scope="col" className="px-4 py-3">Price</th>
                  <th scope="col" className="px-4 py-3">Stock</th>
                  <th scope="col" className="px-4 py-3">Featured</th>
                  <th scope="col" className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {menuPage.content.map((item) => {
                  const thumb = resolveImage(item.imageUrl);
                  return (
                    <tr key={item.id} className="hover:bg-warm/40">
                      <td className="px-4 py-3">
                        <div className="flex items-center gap-3">
                          {thumb ? (
                            <img
                              src={thumb}
                              alt={item.itemName}
                              className="h-11 w-11 shrink-0 rounded-lg border border-border object-cover"
                            />
                          ) : (
                            <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-lg bg-warm text-muted-foreground">
                              <UtensilsCrossed className="h-4 w-4" aria-hidden="true" />
                            </div>
                          )}
                          <div className="min-w-0">
                            <p className="truncate font-semibold text-charcoal">{item.itemName}</p>
                            <p className="text-xs text-muted-foreground">
                              {item.preparationTimeMinutes} min prep
                            </p>
                          </div>
                        </div>
                      </td>
                      <td className="px-4 py-3 text-xs font-medium text-charcoal">
                        {item.categoryName}
                      </td>
                      <td className="px-4 py-3">
                        <FoodTypeBadge foodType={item.foodType} />
                      </td>
                      <td className="px-4 py-3 tabular-nums">
                        {item.discountedPrice != null && item.discountedPrice < item.price ? (
                          <div className="flex flex-col">
                            <span className="font-semibold text-charcoal">
                              ₹{Number(item.discountedPrice).toFixed(2)}
                            </span>
                            <span className="text-xs text-muted-foreground line-through">
                              ₹{Number(item.price).toFixed(2)}
                            </span>
                          </div>
                        ) : (
                          <span className="font-semibold text-charcoal">
                            ₹{Number(item.price).toFixed(2)}
                          </span>
                        )}
                      </td>
                      <td className="px-4 py-3">
                        <button
                          type="button"
                          onClick={() => void handleToggleAvailability(item)}
                          disabled={availMutation.isPending}
                          aria-label={`Toggle availability for ${item.itemName}`}
                        >
                          <Badge variant={item.isAvailable ? 'success' : 'neutral'}>
                            {item.isAvailable ? 'Available' : 'Out of stock'}
                          </Badge>
                        </button>
                      </td>
                      <td className="px-4 py-3">
                        <Button
                          variant="ghost"
                          size="icon"
                          className="h-8 w-8"
                          aria-label={
                            item.isFeatured
                              ? `Remove ${item.itemName} from featured`
                              : `Feature ${item.itemName}`
                          }
                          aria-pressed={item.isFeatured}
                          onClick={() => void handleToggleFeatured(item)}
                        >
                          <Star
                            className={`h-4 w-4 ${
                              item.isFeatured
                                ? 'fill-brand text-brand'
                                : 'text-muted-foreground'
                            }`}
                            aria-hidden="true"
                          />
                        </Button>
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1">
                          <Button
                            variant="ghost"
                            size="icon"
                            className="h-8 w-8"
                            asChild
                            aria-label={`Edit ${item.itemName}`}
                          >
                            <Link to={`/restaurant/menu/${item.id}/edit`}>
                              <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                            </Link>
                          </Button>
                          <Button
                            variant="ghost"
                            size="icon"
                            className="h-8 w-8 text-destructive hover:bg-red-50 hover:text-destructive"
                            aria-label={`Delete ${item.itemName}`}
                            onClick={() => setDeleteTarget(item)}
                          >
                            <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                          </Button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          {menuPage.totalPages > 1 && (
            <div className="flex items-center justify-between text-xs text-muted-foreground">
              <span>
                Page {menuPage.page + 1} of {menuPage.totalPages} ({menuPage.totalElements} items)
              </span>
              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  disabled={menuPage.first}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="h-3.5 w-3.5" aria-hidden="true" />
                  Previous
                </Button>
                <Button
                  variant="outline"
                  size="sm"
                  disabled={menuPage.last}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </div>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onOpenChange={(open) => {
          if (!open) setDeleteTarget(null);
        }}
        title="Delete menu item?"
        description={`Are you sure you want to permanently delete "${deleteTarget?.itemName ?? ''}"?`}
        confirmLabel="Delete item"
        isLoading={deleteMutation.isPending}
        onConfirm={() => void handleConfirmDelete()}
      />
    </div>
  );
}
