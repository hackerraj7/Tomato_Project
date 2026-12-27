import { useState } from 'react';
import { Link, NavLink, Outlet } from 'react-router-dom';
import * as Dialog from '@radix-ui/react-dialog';
import {
  BookOpen,
  ClipboardList,
  Clock,
  FolderKanban,
  LayoutDashboard,
  Loader2,
  LogOut,
  Menu,
  Power,
  Store,
  UserCog,
  X,
} from 'lucide-react';
import { BrandLogo } from '@/components/common/BrandLogo';
import { SystemStatusBadge } from '@/components/common/SystemStatusBadge';
import { ThemeToggle } from '@/components/common/ThemeToggle';
import { PortalSwitcher } from '@/components/layout/PortalSwitcher';
import { ApprovalStatusBadge } from '@/components/restaurant/ApprovalStatusBadge';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { useAuthStore } from '@/stores/auth.store';
import { useLogout } from '@/hooks/useAuthActions';
import { useMyRestaurant, useToggleRestaurantStatus } from '@/hooks/useRestaurant';
import { useUiStore } from '@/stores/ui.store';
import type { NormalizedApiError } from '@/lib/api-client';
import { cn } from '@/lib/utils';

const RESTAURANT_NAV = [
  { label: 'Dashboard', to: '/restaurant', icon: LayoutDashboard, end: true },
  { label: 'Profile', to: '/restaurant/profile', icon: UserCog },
  { label: 'Menu Items', to: '/restaurant/menu', icon: BookOpen },
  { label: 'Categories', to: '/restaurant/categories', icon: FolderKanban },
  { label: 'Operating Hours', to: '/restaurant/hours', icon: Clock },
  { label: 'Orders', to: '/restaurant/orders', icon: ClipboardList },
];

function SidebarContent({ onNavigate }: { onNavigate?: () => void }) {
  const user = useAuthStore((s) => s.user);
  const logout = useLogout();
  const { data: restaurant } = useMyRestaurant();

  return (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center border-b border-border px-5">
        <Link to="/restaurant" onClick={onNavigate} aria-label="Tomato Live restaurant portal">
          <BrandLogo subtitle="Partner Kitchen" />
        </Link>
      </div>

      <div className="mx-3 mt-4 rounded-lg border border-border bg-warm p-3">
        <div className="flex items-center gap-2">
          <Store className="h-4 w-4 shrink-0 text-brand-text" aria-hidden="true" />
          <span className="truncate text-xs font-semibold text-charcoal">
            {restaurant?.restaurantName || user?.restaurantName || 'Setup Restaurant'}
          </span>
        </div>
        <div className="mt-2">
          <ApprovalStatusBadge status={restaurant?.approvalStatus ?? 'NOT_CREATED'} />
        </div>
      </div>

      <nav aria-label="Restaurant navigation" className="mt-4 flex-1 space-y-1 px-3">
        {RESTAURANT_NAV.map(({ label, to, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={onNavigate}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-2.5 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                isActive
                  ? 'bg-brand-soft text-brand-text'
                  : 'text-muted-foreground hover:bg-muted/70 hover:text-charcoal',
              )
            }
          >
            <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="space-y-3 border-t border-border p-4">
        {user && (
          <Button
            variant="outline"
            size="sm"
            className="w-full justify-start"
            onClick={() => {
              onNavigate?.();
              void logout();
            }}
          >
            <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
            <span>Sign out</span>
          </Button>
        )}
        <div className="flex items-center justify-between">
          <span className="text-xs text-muted-foreground">Kitchen console</span>
          <Badge variant="success">Live</Badge>
        </div>
      </div>
    </div>
  );
}

export function RestaurantLayout() {
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const { data: restaurant } = useMyRestaurant();
  const toggleStatus = useToggleRestaurantStatus();
  const addToast = useUiStore((s) => s.addToast);

  const handleToggleOpen = async () => {
    if (!restaurant) return;
    const nextOpen = !restaurant.isOpen;
    try {
      await toggleStatus.mutateAsync(nextOpen);
      addToast({
        variant: 'success',
        title: nextOpen ? 'Restaurant opened' : 'Restaurant closed',
        description: nextOpen
          ? 'Manual override is ON. Note: scheduled hours are configured separately.'
          : 'Manual override is OFF. Your storefront is marked closed until reopened.',
      });
    } catch (err) {
      const apiErr = err as NormalizedApiError;
      addToast({
        variant: 'error',
        title: 'Unable to update status',
        description: apiErr.message || 'Please try again.',
      });
    }
  };

  return (
    <div className="relative flex min-h-[100dvh] bg-ops">
      <div className="bazaar-mesh" aria-hidden="true" />
      <a href="#main-content" className="skip-link visually-hidden">
        Skip to main content
      </a>

      <aside className="glass-header relative z-10 hidden w-60 shrink-0 border-r border-[var(--border-glass)] lg:block">
        <div className="sticky top-0 h-[100dvh]">
          <SidebarContent />
        </div>
      </aside>

      <div className="relative z-10 flex min-w-0 flex-1 flex-col">
        <header className="glass-header sticky top-0 z-20 flex h-16 items-center justify-between gap-3 border-b border-[var(--border-glass)] px-4 sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <Button
              variant="ghost"
              size="icon"
              className="lg:hidden"
              onClick={() => setMobileNavOpen(true)}
              aria-label="Open restaurant sidebar"
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
            </Button>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-charcoal">
                {restaurant?.restaurantName || 'Restaurant Console'}
              </p>
              <p className="hidden truncate text-xs text-muted-foreground sm:block">
                Manual open/closed switch is separate from weekly scheduled hours
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            {restaurant && (
              <button
                type="button"
                role="switch"
                aria-checked={restaurant.isOpen}
                disabled={toggleStatus.isPending}
                onClick={() => void handleToggleOpen()}
                title="Toggle manual open/closed override"
                className={cn(
                  'inline-flex h-9 items-center gap-1.5 rounded-full border px-3 text-xs font-semibold transition-colors disabled:opacity-60',
                  restaurant.isOpen
                    ? 'border-success/30 bg-success-soft text-success'
                    : 'border-border bg-muted text-muted-foreground',
                )}
              >
                {toggleStatus.isPending ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                ) : (
                  <Power className="h-3.5 w-3.5" aria-hidden="true" />
                )}
                <span>{restaurant.isOpen ? 'Open' : 'Closed'}</span>
              </button>
            )}
            <PortalSwitcher activeRole="restaurant" className="hidden xl:inline-flex" />
            <SystemStatusBadge className="hidden sm:inline-flex" />
            <ThemeToggle className="h-9 w-9" />
          </div>
        </header>

        <main id="main-content" className="mx-auto w-full max-w-6xl flex-1 p-4 sm:p-6">
          <Outlet />
        </main>
      </div>

      <Dialog.Root open={mobileNavOpen} onOpenChange={setMobileNavOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40 lg:hidden" />
          <Dialog.Content className="fixed inset-y-0 left-0 z-50 w-64 border-r border-border bg-white shadow-card lg:hidden">
            <Dialog.Title className="sr-only">Restaurant navigation</Dialog.Title>
            <Dialog.Description className="sr-only">
              Navigate between restaurant management pages.
            </Dialog.Description>
            <Dialog.Close asChild>
              <Button
                variant="ghost"
                size="icon"
                aria-label="Close restaurant sidebar"
                className="absolute right-2 top-3 z-10"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </Button>
            </Dialog.Close>
            <SidebarContent onNavigate={() => setMobileNavOpen(false)} />
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}
