import { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import * as Dialog from '@radix-ui/react-dialog';
import {
  ArrowRight,
  ClipboardList,
  LogOut,
  MapPin,
  Menu,
  Search,
  ShoppingBag,
  Sparkles,
  Store,
  User,
  X,
} from 'lucide-react';
import { BrandLogo } from '@/components/common/BrandLogo';
import { SystemStatusBadge } from '@/components/common/SystemStatusBadge';
import { ThemeToggle } from '@/components/common/ThemeToggle';
import { Button } from '@/components/ui/button';
import { EmptyState } from '@/components/common/EmptyState';
import { useAuthStore } from '@/stores/auth.store';
import { useLogout } from '@/hooks/useAuthActions';
import { useMyCart } from '@/hooks/useCustomer';
import { ROLE_PORTALS } from '@/types/roles';
import { ROLE_DASHBOARD_PATH } from '@/types/auth';
import { env } from '@/config/env';
import { cn } from '@/lib/utils';

const CUSTOMER_NAV = [
  { label: 'AI Support', to: '/customer/support', icon: Sparkles },
  { label: 'Restaurants', to: '/customer', icon: Store, end: true },
  { label: 'Orders', to: '/customer/orders', icon: ClipboardList },
  { label: 'Addresses', to: '/customer/addresses', icon: MapPin },
  { label: 'Profile', to: '/customer/profile', icon: User },
];

const GUEST_NAV = [
  { label: 'AI Support', to: '/login', icon: Sparkles },
  { label: 'Restaurants', to: '/#nearby-heading', icon: Store },
  { label: 'Cuisines', to: '/#categories-heading', icon: ClipboardList },
];

export function CustomerLayout() {
  const [cartOpen, setCartOpen] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const [searchValue, setSearchValue] = useState('');
  const user = useAuthStore((s) => s.user);
  const logout = useLogout();
  const navigate = useNavigate();
  const { data: cart } = useMyCart();

  const itemCount = user?.role === 'CUSTOMER' ? (cart?.totalItems ?? 0) : 0;

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = searchValue.trim();
    const query = trimmed ? `?search=${encodeURIComponent(trimmed)}` : '';
    navigate(user?.role === 'CUSTOMER' ? `/customer${query}` : `/${query}`);
  };

  return (
    <div className="relative flex min-h-[100dvh] flex-col">
      <div className="bazaar-mesh" aria-hidden="true" />

      <a href="#main-content" className="skip-link visually-hidden">
        Skip to main content
      </a>

      <header className="glass-header sticky top-0 z-30 border-b border-[var(--border-glass)]">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-3 px-4 sm:px-6 lg:px-8">
          <div className="flex min-w-0 items-center gap-4">
            <Link
              to={user?.role === 'CUSTOMER' ? '/customer' : '/'}
              className="shrink-0"
              aria-label="Tomato Live customer home"
            >
              <BrandLogo subtitle="Live Food Delivery" />
            </Link>
          </div>

          {user?.role === 'CUSTOMER' ? (
            <nav
              aria-label="Customer navigation"
              className="hidden items-center gap-1 rounded-full border border-[var(--border-glass)] bg-[var(--surface-muted)]/60 p-1 lg:flex"
            >
              {CUSTOMER_NAV.map(({ label, to, icon: Icon, end }) => (
                <NavLink
                  key={to}
                  to={to}
                  end={end}
                  className={({ isActive }) =>
                    cn(
                      'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all',
                      isActive
                        ? 'border border-[#ff6b35]/45 bg-[#ff6b35]/15 text-[#ff8559]'
                        : 'border border-transparent text-muted-foreground hover:text-charcoal',
                    )
                  }
                >
                  <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                  <span>{label}</span>
                </NavLink>
              ))}
            </nav>
          ) : (
            <nav
              aria-label="Quick navigation"
              className="hidden items-center gap-1 rounded-full border border-[var(--border-glass)] bg-[var(--surface-muted)]/60 p-1 lg:flex"
            >
              {GUEST_NAV.map(({ label, to, icon: Icon }) =>
                to.startsWith('/#') ? (
                  <a
                    key={label}
                    href={to.slice(1)}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border border-transparent px-3.5 py-1.5 text-xs font-semibold text-muted-foreground transition-colors hover:text-charcoal"
                  >
                    <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>{label}</span>
                  </a>
                ) : (
                  <Link
                    key={label}
                    to={to}
                    className="inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border border-[#ff6b35]/35 bg-[#ff6b35]/12 px-3.5 py-1.5 text-xs font-semibold text-[#ff8559] transition-colors hover:bg-[#ff6b35]/20"
                  >
                    <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                    <span>{label}</span>
                  </Link>
                ),
              )}
            </nav>
          )}

          <div className="flex shrink-0 items-center gap-2">
            <form
              onSubmit={handleSearchSubmit}
              className="hidden w-48 2xl:block"
              role="search"
              aria-label="Search restaurants"
            >
              <label htmlFor="customer-search-desktop" className="visually-hidden">
                Search restaurants or cuisines
              </label>
              <div className="relative w-full">
                <Search
                  className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <input
                  id="customer-search-desktop"
                  type="search"
                  value={searchValue}
                  onChange={(e) => setSearchValue(e.target.value)}
                  placeholder="Search kitchens..."
                  className="h-9 w-full rounded-xl border border-[var(--border-glass)] bg-[var(--surface-muted)]/70 pl-8 pr-3 text-xs text-charcoal placeholder:text-muted-foreground"
                />
              </div>
            </form>

            <ThemeToggle className="h-9 w-9" />

            {user ? (
              <>
                <Button variant="outline" size="sm" asChild className="hidden h-9 md:inline-flex">
                  <Link to={ROLE_DASHBOARD_PATH[user.role]}>
                    <User className="h-3.5 w-3.5 text-brand-text" aria-hidden="true" />
                    <span className="max-w-[100px] truncate">{user.fullName}</span>
                  </Link>
                </Button>
                <Button
                  variant="ghost"
                  size="sm"
                  onClick={() => void logout()}
                  className="hidden h-9 md:inline-flex"
                  aria-label="Sign out"
                >
                  <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
                </Button>
              </>
            ) : (
              <Button variant="default" size="sm" asChild className="hidden h-9 px-4 md:inline-flex">
                <Link to="/login">Sign in</Link>
              </Button>
            )}

            <Button
              variant="outline"
              size="sm"
              onClick={() => setCartOpen(true)}
              aria-label={`Open cart (${itemCount} items)`}
              className="h-9 px-3"
            >
              <ShoppingBag className="h-4 w-4 text-brand-text" aria-hidden="true" />
              <span className="hidden sm:inline">Cart</span>
              <span className="inline-flex h-5 min-w-[20px] items-center justify-center rounded-full bg-brand-soft px-1.5 text-[11px] font-bold text-brand-text">
                {itemCount}
              </span>
            </Button>

            <Button
              variant="ghost"
              size="icon"
              onClick={() => setMenuOpen(true)}
              aria-label="Open navigation menu"
              className="h-9 w-9 lg:hidden"
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
            </Button>
          </div>
        </div>

        {/* Mobile/tablet search bar */}
        <div className="border-t border-[var(--border-subtle)] px-4 py-2 xl:hidden">
          <form onSubmit={handleSearchSubmit} role="search" aria-label="Search restaurants">
            <label htmlFor="customer-search-mobile" className="visually-hidden">
              Search restaurants or cuisines
            </label>
            <div className="relative">
              <Search
                className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
                aria-hidden="true"
              />
              <input
                id="customer-search-mobile"
                type="search"
                value={searchValue}
                onChange={(e) => setSearchValue(e.target.value)}
                placeholder="Search restaurants or cuisines..."
                className="h-9 w-full rounded-xl border border-[var(--border-glass)] bg-[var(--surface-muted)]/70 pl-9 pr-3 text-sm text-charcoal placeholder:text-muted-foreground"
              />
            </div>
          </form>
        </div>
      </header>

      <main
        id="main-content"
        className="relative z-10 mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 lg:px-8 lg:py-8"
      >
        <Outlet />
      </main>

      <footer className="relative z-10 mt-auto border-t border-[var(--border-glass)] bg-[var(--header-bg)] backdrop-blur-md">
        <div className="mx-auto flex max-w-7xl flex-col gap-4 px-4 py-6 sm:flex-row sm:items-center sm:justify-between sm:px-6 lg:px-8">
          <div className="flex flex-col gap-1">
            <BrandLogo subtitle="Live Food Delivery" />
            <p className="text-xs text-muted-foreground">
              Real-time ordering, atomic rider dispatch, and grounded AI support.
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-x-5 gap-y-2 text-xs font-medium text-muted-foreground">
            {ROLE_PORTALS.map((portal) => (
              <Link
                key={portal.id}
                to={portal.path}
                className="transition-colors hover:text-charcoal"
              >
                {portal.label} Portal
              </Link>
            ))}
            <a
              href={`${env.apiBaseUrl}/docs`}
              target="_blank"
              rel="noreferrer"
              className="font-semibold text-brand-text hover:underline"
            >
              API Docs (/docs)
            </a>
          </div>
        </div>
      </footer>

      {/* Cart Drawer */}
      <Dialog.Root open={cartOpen} onOpenChange={setCartOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40" />
          <Dialog.Content className="fixed inset-y-0 right-0 z-50 flex w-full max-w-sm flex-col border-l border-border bg-white shadow-card">
            <div className="flex items-center justify-between border-b border-border px-5 py-4">
              <div>
                <Dialog.Title className="text-base font-semibold text-charcoal">Your cart</Dialog.Title>
                <Dialog.Description className="text-xs text-muted-foreground">
                  {cart?.restaurantName ?? 'Items from one restaurant at a time'}
                </Dialog.Description>
              </div>
              <Dialog.Close asChild>
                <Button variant="ghost" size="icon" aria-label="Close cart drawer">
                  <X className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Dialog.Close>
            </div>

            <div className="flex-1 overflow-y-auto p-5">
              {!user ? (
                <EmptyState
                  icon={ShoppingBag}
                  title="Sign in to view your cart"
                  description="Sign in with a customer account to save items and place orders."
                  action={
                    <Button asChild onClick={() => setCartOpen(false)}>
                      <Link to="/login">Sign in</Link>
                    </Button>
                  }
                />
              ) : !cart || cart.items.length === 0 ? (
                <EmptyState
                  icon={ShoppingBag}
                  title="Your cart is empty"
                  description="Browse approved restaurants and add dishes to begin an order."
                  action={
                    <Button asChild onClick={() => setCartOpen(false)}>
                      <Link to="/customer">Browse restaurants</Link>
                    </Button>
                  }
                />
              ) : (
                <ul className="divide-y divide-border">
                  {cart.items.map((item) => (
                    <li key={item.id} className="flex items-center justify-between gap-3 py-3 text-sm">
                      <div className="min-w-0">
                        <p className="truncate font-medium text-charcoal">{item.itemName}</p>
                        <p className="text-xs text-muted-foreground">
                          Qty {item.quantity} × ₹{Number(item.unitPrice).toFixed(2)}
                        </p>
                      </div>
                      <span className="font-semibold tabular-nums text-charcoal">
                        ₹{Number(item.subtotal).toFixed(2)}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div className="space-y-2 border-t border-border p-4">
              {cart && cart.items.length > 0 && (
                <>
                  <div className="flex items-center justify-between text-sm font-semibold text-charcoal">
                    <span>Subtotal</span>
                    <span className="tabular-nums">₹{Number(cart.subtotal).toFixed(2)}</span>
                  </div>
                  <Button className="w-full" asChild onClick={() => setCartOpen(false)}>
                    <Link to="/customer/cart">
                      View full cart
                      <ArrowRight className="h-4 w-4" aria-hidden="true" />
                    </Link>
                  </Button>
                </>
              )}
              <Button variant="outline" className="w-full" onClick={() => setCartOpen(false)}>
                Continue browsing
              </Button>
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>

      {/* Mobile Drawer */}
      <Dialog.Root open={menuOpen} onOpenChange={setMenuOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-charcoal/40" />
          <Dialog.Content className="fixed inset-y-0 left-0 z-50 flex w-full max-w-xs flex-col border-r border-border bg-white shadow-card">
            <div className="flex items-center justify-between border-b border-border px-4 py-4">
              <Dialog.Title className="sr-only">Navigation menu</Dialog.Title>
              <Dialog.Description className="sr-only">
                Navigate Tomato Live customer pages or switch role portals.
              </Dialog.Description>
              <BrandLogo subtitle="Menu" />
              <Dialog.Close asChild>
                <Button variant="ghost" size="icon" aria-label="Close navigation menu">
                  <X className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Dialog.Close>
            </div>

            <nav aria-label="Mobile navigation" className="flex-1 space-y-1 p-3">
              {user?.role === 'CUSTOMER' && (
                <div className="mb-3 space-y-1 border-b border-border pb-3">
                  {CUSTOMER_NAV.map((item) => (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.end}
                      onClick={() => setMenuOpen(false)}
                      className={({ isActive }) =>
                        cn(
                          'flex items-center justify-between rounded-lg px-3 py-2 text-sm font-semibold',
                          isActive ? 'bg-brand-soft text-brand-text' : 'text-charcoal hover:bg-warm',
                        )
                      }
                    >
                      <span>{item.label}</span>
                    </NavLink>
                  ))}
                  <Link
                    to="/customer/cart"
                    onClick={() => setMenuOpen(false)}
                    className="flex items-center justify-between rounded-lg px-3 py-2 text-sm font-semibold text-charcoal hover:bg-warm"
                  >
                    <span>Cart</span>
                    <span className="text-xs text-brand-text">{itemCount}</span>
                  </Link>
                </div>
              )}

              {ROLE_PORTALS.map((portal) => (
                <Link
                  key={portal.id}
                  to={portal.path}
                  onClick={() => setMenuOpen(false)}
                  className="flex items-center justify-between rounded-lg px-3 py-2 text-sm font-medium text-muted-foreground hover:bg-warm hover:text-charcoal"
                >
                  <span>{portal.label} Portal</span>
                  <MapPin className="h-3.5 w-3.5 opacity-0" aria-hidden="true" />
                </Link>
              ))}
            </nav>

            <div className="space-y-3 border-t border-border p-4">
              {user ? (
                <Button
                  variant="outline"
                  size="sm"
                  className="w-full"
                  onClick={() => {
                    setMenuOpen(false);
                    void logout();
                  }}
                >
                  <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
                  Sign out
                </Button>
              ) : (
                <div className="grid grid-cols-2 gap-2">
                  <Button size="sm" asChild onClick={() => setMenuOpen(false)}>
                    <Link to="/login">Sign in</Link>
                  </Button>
                  <Button variant="outline" size="sm" asChild onClick={() => setMenuOpen(false)}>
                    <Link to="/register/customer">Register</Link>
                  </Button>
                </div>
              )}
              <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-muted-foreground">Backend</span>
                <SystemStatusBadge />
              </div>
            </div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}
