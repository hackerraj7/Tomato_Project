import { useState } from 'react';
import { Link, NavLink, Outlet } from 'react-router-dom';
import * as Dialog from '@radix-ui/react-dialog';
import * as DropdownMenu from '@radix-ui/react-dropdown-menu';
import {
  Activity,
  Bike,
  ChevronDown,
  ClipboardList,
  ExternalLink,
  LogOut,
  Menu,
  MessageSquare,
  ShieldCheck,
  Store,
  User,
  Users,
  Wallet,
  X,
} from 'lucide-react';
import { BrandLogo } from '@/components/common/BrandLogo';
import { SystemStatusBadge } from '@/components/common/SystemStatusBadge';
import { ThemeToggle } from '@/components/common/ThemeToggle';
import { PortalSwitcher } from '@/components/layout/PortalSwitcher';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { useAuthStore } from '@/stores/auth.store';
import { useLogout } from '@/hooks/useAuthActions';
import { ROLE_LABELS } from '@/types/auth';
import { env } from '@/config/env';
import { cn } from '@/lib/utils';

const ADMIN_NAV = [
  { label: 'Overview', to: '/admin', icon: Activity, end: true },
  { label: 'Orders', to: '/admin/orders', icon: ClipboardList },
  { label: 'Payments', to: '/admin/payments', icon: Wallet },
  { label: 'Restaurants', to: '/admin/restaurants', icon: Store },
  { label: 'Riders', to: '/admin/riders', icon: Bike },
  { label: 'Customers', to: '/admin/customers', icon: Users },
  { label: 'Support', to: '/admin/support', icon: MessageSquare },
  { label: 'Audit Logs', to: '/admin/audit-logs', icon: ShieldCheck },
];

function AdminSidebarContent({ onNavigate }: { onNavigate?: () => void }) {
  return (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center border-b border-border px-5">
        <Link to="/admin" onClick={onNavigate} aria-label="Tomato Live admin overview">
          <BrandLogo subtitle="Operations" />
        </Link>
      </div>

      <nav aria-label="Admin navigation" className="mt-4 flex-1 space-y-1 px-3">
        {ADMIN_NAV.map(({ label, to, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={onNavigate}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-2.5 rounded-xl px-3 py-2 text-sm font-medium transition-colors',
                isActive
                  ? 'border border-[#ff6b35]/40 bg-[#ff6b35]/15 text-[#ff8559]'
                  : 'border border-transparent text-muted-foreground hover:bg-muted/80 hover:text-charcoal',
              )
            }
          >
            <Icon className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>{label}</span>
          </NavLink>
        ))}

        <div className="pt-4">
          <p className="px-3 pb-1.5 text-[11px] font-semibold uppercase tracking-wider text-muted-foreground">
            Developer
          </p>
          <a
            href={`${env.apiBaseUrl}/docs`}
            target="_blank"
            rel="noreferrer"
            className="flex items-center justify-between rounded-lg px-3 py-2 text-sm font-medium text-muted-foreground hover:bg-muted/80 hover:text-charcoal"
          >
            <span>OpenAPI Docs</span>
            <ExternalLink className="h-3.5 w-3.5" aria-hidden="true" />
          </a>
        </div>
      </nav>

      <div className="border-t border-border p-4">
        <div className="flex items-center gap-2 text-xs text-muted-foreground">
          <ShieldCheck className="h-4 w-4 text-brand-text" aria-hidden="true" />
          <span>Role-based access enabled</span>
        </div>
      </div>
    </div>
  );
}

export function AdminLayout() {
  const [mobileNavOpen, setMobileNavOpen] = useState(false);
  const user = useAuthStore((s) => s.user);
  const logout = useLogout();

  return (
    <div className="relative flex min-h-[100dvh] bg-ops">
      <div className="bazaar-mesh" aria-hidden="true" />
      <a href="#main-content" className="skip-link visually-hidden">
        Skip to main content
      </a>

      <aside className="glass-header relative z-10 hidden w-60 shrink-0 border-r border-[var(--border-glass)] lg:block">
        <div className="sticky top-0 h-[100dvh]">
          <AdminSidebarContent />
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
              aria-label="Open admin sidebar"
            >
              <Menu className="h-5 w-5" aria-hidden="true" />
            </Button>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-charcoal">Admin Operations</p>
              <p className="hidden truncate text-xs text-muted-foreground sm:block">
                City dispatch health, infrastructure, and platform controls
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <PortalSwitcher activeRole="admin" className="hidden xl:inline-flex" />
            <SystemStatusBadge className="hidden sm:inline-flex" />
            <ThemeToggle className="h-9 w-9" />

            <DropdownMenu.Root>
              <DropdownMenu.Trigger asChild>
                <Button variant="outline" size="sm" className="h-9 gap-1.5 px-2.5">
                  <User className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
                  <span className="hidden md:inline">Ops Account</span>
                  <ChevronDown className="h-3.5 w-3.5 text-muted-foreground" aria-hidden="true" />
                </Button>
              </DropdownMenu.Trigger>
              <DropdownMenu.Portal>
                <DropdownMenu.Content
                  align="end"
                  sideOffset={6}
                  className="z-50 w-56 rounded-xl border border-border bg-white p-1.5 shadow-card"
                >
                  <div className="px-2.5 py-2">
                    <p className="truncate text-xs font-semibold text-charcoal">
                      {user?.fullName || 'Ops Account'}
                    </p>
                    <p className="mt-0.5 truncate text-[11px] text-muted-foreground">
                      {user ? `${ROLE_LABELS[user.role]} · ${user.email}` : 'Not signed in'}
                    </p>
                  </div>
                  <DropdownMenu.Separator className="my-1 h-px bg-border" />
                  <DropdownMenu.Item asChild>
                    <Link
                      to="/"
                      className="flex cursor-pointer items-center justify-between rounded-md px-2.5 py-1.5 text-xs font-medium text-charcoal outline-none hover:bg-muted"
                    >
                      <span>Customer Storefront</span>
                      <Badge variant="neutral">View</Badge>
                    </Link>
                  </DropdownMenu.Item>
                  <DropdownMenu.Item asChild>
                    <a
                      href={`${env.apiBaseUrl}/docs`}
                      target="_blank"
                      rel="noreferrer"
                      className="flex cursor-pointer items-center justify-between rounded-md px-2.5 py-1.5 text-xs font-medium text-charcoal outline-none hover:bg-muted"
                    >
                      <span>Swagger UI (/docs)</span>
                      <ExternalLink className="h-3 w-3 text-muted-foreground" aria-hidden="true" />
                    </a>
                  </DropdownMenu.Item>
                  {user && (
                    <>
                      <DropdownMenu.Separator className="my-1 h-px bg-border" />
                      <DropdownMenu.Item
                        onSelect={() => void logout()}
                        className="flex cursor-pointer items-center gap-2 rounded-md px-2.5 py-1.5 text-xs font-medium text-destructive outline-none hover:bg-red-50"
                      >
                        <LogOut className="h-3.5 w-3.5" aria-hidden="true" />
                        <span>Sign out</span>
                      </DropdownMenu.Item>
                    </>
                  )}
                </DropdownMenu.Content>
              </DropdownMenu.Portal>
            </DropdownMenu.Root>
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
            <Dialog.Title className="sr-only">Admin navigation</Dialog.Title>
            <Dialog.Description className="sr-only">
              Navigate between admin overview, orders, riders, and restaurants pages.
            </Dialog.Description>
            <Dialog.Close asChild>
              <Button
                variant="ghost"
                size="icon"
                aria-label="Close admin sidebar"
                className="absolute right-2 top-3 z-10"
              >
                <X className="h-4 w-4" aria-hidden="true" />
              </Button>
            </Dialog.Close>
            <AdminSidebarContent onNavigate={() => setMobileNavOpen(false)} />
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>
    </div>
  );
}
