import { useState } from 'react';
import {
  ArrowDown,
  ArrowUp,
  FolderKanban,
  Loader2,
  Pencil,
  Plus,
  Trash2,
} from 'lucide-react';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Badge } from '@/components/ui/badge';
import { Skeleton } from '@/components/ui/skeleton';
import { EmptyState } from '@/components/common/EmptyState';
import { ConfirmDialog } from '@/components/common/ConfirmDialog';
import {
  useCreateCategory,
  useDeleteCategory,
  useMyCategories,
  useToggleCategoryStatus,
  useUpdateCategory,
} from '@/hooks/useRestaurant';
import { useUiStore } from '@/stores/ui.store';
import type { CategoryDto } from '@/types/restaurant';
import type { NormalizedApiError } from '@/lib/api-client';

export function RestaurantCategoriesPage() {
  const { data: categories, isLoading, isError } = useMyCategories();
  const createMutation = useCreateCategory();
  const updateMutation = useUpdateCategory();
  const statusMutation = useToggleCategoryStatus();
  const deleteMutation = useDeleteCategory();
  const addToast = useUiStore((s) => s.addToast);

  const [categoryName, setCategoryName] = useState('');
  const [description, setDescription] = useState('');
  const [editing, setEditing] = useState<CategoryDto | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<CategoryDto | null>(null);

  const resetForm = () => {
    setCategoryName('');
    setDescription('');
    setEditing(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = categoryName.trim();
    if (trimmed.length < 2) {
      addToast({
        variant: 'error',
        title: 'Invalid category name',
        description: 'Category name must be at least 2 characters.',
      });
      return;
    }

    try {
      if (editing) {
        await updateMutation.mutateAsync({
          id: editing.id,
          payload: {
            categoryName: trimmed,
            description: description.trim() || undefined,
            displayOrder: editing.displayOrder,
            isActive: editing.isActive,
          },
        });
        addToast({ variant: 'success', title: 'Category updated' });
      } else {
        await createMutation.mutateAsync({
          categoryName: trimmed,
          description: description.trim() || undefined,
          displayOrder: categories?.length ?? 0,
          isActive: true,
        });
        addToast({ variant: 'success', title: 'Category created' });
      }
      resetForm();
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to save category',
        description: apiErr.message || 'Please try again.',
      });
    }
  };

  const handleReorder = async (index: number, direction: -1 | 1) => {
    if (!categories) return;
    const swapIndex = index + direction;
    const current = categories[index];
    const neighbor = categories[swapIndex];
    if (!current || !neighbor) return;

    try {
      await Promise.all([
        updateMutation.mutateAsync({
          id: current.id,
          payload: {
            categoryName: current.categoryName,
            description: current.description ?? undefined,
            displayOrder: swapIndex,
            isActive: current.isActive,
          },
        }),
        updateMutation.mutateAsync({
          id: neighbor.id,
          payload: {
            categoryName: neighbor.categoryName,
            description: neighbor.description ?? undefined,
            displayOrder: index,
            isActive: neighbor.isActive,
          },
        }),
      ]);
      addToast({ variant: 'success', title: 'Category order updated' });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Reorder failed', description: apiErr.message });
    }
  };

  const handleToggleActive = async (category: CategoryDto) => {
    try {
      await statusMutation.mutateAsync({ id: category.id, isActive: !category.isActive });
      addToast({
        variant: 'success',
        title: category.isActive ? 'Category hidden' : 'Category enabled',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({ variant: 'error', title: 'Update failed', description: apiErr.message });
    }
  };

  const handleDeleteConfirm = async () => {
    if (!deleteTarget) return;
    try {
      await deleteMutation.mutateAsync(deleteTarget.id);
      addToast({ variant: 'success', title: 'Category deleted' });
      setDeleteTarget(null);
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Cannot delete category',
        description: apiErr.message || 'Move or delete items in this category first.',
      });
      setDeleteTarget(null);
    }
  };

  const isSaving = createMutation.isPending || updateMutation.isPending;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold tracking-tight text-charcoal">Menu Categories</h1>
        <p className="text-sm text-muted-foreground">
          Group dishes cleanly, control storefront display order, and toggle visibility.
        </p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle>{editing ? `Edit "${editing.categoryName}"` : 'Add Category'}</CardTitle>
        </CardHeader>
        <CardContent>
          <form onSubmit={handleSubmit} className="grid gap-3 md:grid-cols-[1fr_1.4fr_auto] md:items-end">
            <div>
              <label htmlFor="cat-name" className="mb-1.5 block text-xs font-medium text-charcoal">
                Category name *
              </label>
              <Input
                id="cat-name"
                value={categoryName}
                onChange={(e) => setCategoryName(e.target.value)}
                placeholder="e.g. Biryani, Starters, Desserts"
                required
              />
            </div>

            <div>
              <label htmlFor="cat-desc" className="mb-1.5 block text-xs font-medium text-charcoal">
                Description (optional)
              </label>
              <Input
                id="cat-desc"
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Short subtitle shown on the menu"
              />
            </div>

            <div className="flex items-center gap-2">
              {editing && (
                <Button type="button" variant="outline" onClick={resetForm}>
                  Cancel
                </Button>
              )}
              <Button type="submit" disabled={isSaving}>
                {isSaving ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Plus className="h-4 w-4" aria-hidden="true" />
                )}
                {editing ? 'Update' : 'Add'}
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>

      {isLoading ? (
        <Skeleton className="h-64 w-full" />
      ) : isError ? (
        <EmptyState
          icon={FolderKanban}
          title="Create your restaurant profile first"
          description="Categories belong to your restaurant profile. Complete onboarding under Profile first."
        />
      ) : !categories || categories.length === 0 ? (
        <EmptyState
          icon={FolderKanban}
          title="No categories yet"
          description="Add your first category above (for example: Starters, Main Course, Beverages) before creating menu items."
        />
      ) : (
        <div className="overflow-x-auto rounded-xl border border-border bg-white">
          <table className="w-full text-left text-sm">
            <thead>
              <tr className="border-b border-border bg-muted/40 text-xs font-semibold text-muted-foreground">
                <th scope="col" className="px-4 py-3">Order</th>
                <th scope="col" className="px-4 py-3">Category</th>
                <th scope="col" className="px-4 py-3">Items</th>
                <th scope="col" className="px-4 py-3">Status</th>
                <th scope="col" className="px-4 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-border">
              {categories.map((cat, idx) => (
                <tr key={cat.id} className="hover:bg-warm/40">
                  <td className="px-4 py-3">
                    <div className="flex items-center gap-1">
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-8 w-8"
                        aria-label={`Move ${cat.categoryName} up`}
                        disabled={idx === 0 || updateMutation.isPending}
                        onClick={() => void handleReorder(idx, -1)}
                      >
                        <ArrowUp className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-8 w-8"
                        aria-label={`Move ${cat.categoryName} down`}
                        disabled={idx === categories.length - 1 || updateMutation.isPending}
                        onClick={() => void handleReorder(idx, 1)}
                      >
                        <ArrowDown className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                    </div>
                  </td>
                  <td className="px-4 py-3">
                    <p className="font-semibold text-charcoal">{cat.categoryName}</p>
                    {cat.description && (
                      <p className="text-xs text-muted-foreground">{cat.description}</p>
                    )}
                  </td>
                  <td className="px-4 py-3 text-xs font-medium text-charcoal">{cat.itemCount}</td>
                  <td className="px-4 py-3">
                    <button
                      type="button"
                      onClick={() => void handleToggleActive(cat)}
                      disabled={statusMutation.isPending}
                      className="rounded-md"
                    >
                      <Badge variant={cat.isActive ? 'success' : 'neutral'}>
                        {cat.isActive ? 'Active' : 'Hidden'}
                      </Badge>
                    </button>
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center justify-end gap-1">
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-8 w-8"
                        aria-label={`Edit ${cat.categoryName}`}
                        onClick={() => {
                          setEditing(cat);
                          setCategoryName(cat.categoryName);
                          setDescription(cat.description ?? '');
                        }}
                      >
                        <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                      <Button
                        variant="ghost"
                        size="icon"
                        className="h-8 w-8 text-destructive hover:bg-red-50 hover:text-destructive"
                        aria-label={`Delete ${cat.categoryName}`}
                        onClick={() => setDeleteTarget(cat)}
                      >
                        <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        onOpenChange={(open) => {
          if (!open) setDeleteTarget(null);
        }}
        title="Delete category?"
        description={`Delete "${deleteTarget?.categoryName ?? ''}"? Categories containing menu items cannot be deleted until those items are moved or removed.`}
        confirmLabel="Delete category"
        isLoading={deleteMutation.isPending}
        onConfirm={() => void handleDeleteConfirm()}
      />
    </div>
  );
}
