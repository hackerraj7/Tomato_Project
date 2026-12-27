import { Link, NavLink, Outlet } from 'react-router-dom';
import { ArrowLeft, BellRing, Home, LogOut, Navigation, UserRound } from 'lucide-react';
import { BrandLogo } from '@/components/common/BrandLogo';
import { SystemStatusBadge } from '@/components/common/SystemStatusBadge';
import { ThemeToggle } from '@/components/common/ThemeToggle';
import { PortalSwitcher } from '@/components/layout/PortalSwitcher';
import { Button } from '@/components/ui/button';
import { useAuthStore } from '@/stores/auth.store';
import { useLogout } from '@/hooks/useAuthActions';
import { cn } from '@/lib/utils';

const RIDER_NAV = [
  { label: 'Home', to: '/rider', icon: Home, end: true },
  { label: 'Offers', to: '/rider/offers', icon: BellRing },
  { label: 'Active', to: '/rider/active', icon: Navigation },
  { label: 'Profile', to: '/rider/profile', icon: UserRound },
];

export function RiderLayout() {
  const user = useAuthStore((s) => s.user);
  const logout = useLogout();

  return (
    <div className="relative flex min-h-[100dvh] flex-col bg-ops">
      <div className="bazaar-mesh" aria-hidden="true" />
      <a href="#main-content" className="skip-link visually-hidden">
        Skip to main content
      </a>

      {/* Desktop helper bar for easy portal switching */}
      <div className="glass-header relative z-10 hidden border-b border-[var(--border-glass)] px-6 py-2.5 sm:flex sm:items-center sm:justify-between">
        <Link
          to="/"
          className="inline-flex items-center gap-1.5 text-xs font-medium text-muted-foreground hover:text-charcoal"
        >
          <ArrowLeft className="h-3.5 w-3.5" aria-hidden="true" />
          Back to Customer App
        </Link>
        <PortalSwitcher activeRole="rider" />
        <div className="flex items-center gap-2">
          <SystemStatusBadge />
          <ThemeToggle className="h-8 w-8" />
        </div>
      </div>

      {/* Centered mobile-first rider shell */}
      <div className="glass-card relative z-10 mx-auto flex w-full max-w-md flex-1 flex-col sm:my-6 sm:overflow-hidden sm:rounded-[24px]">
        <header className="glass-header sticky top-0 z-20 flex items-center justify-between gap-2 border-b border-[var(--border-glass)] px-4 py-3.5">
          <Link to="/rider" aria-label="Tomato Live rider app home">
            <BrandLogo subtitle={user?.fullName || 'Rider App'} />
          </Link>

          {user && (
            <Button
              variant="ghost"
              size="icon"
              aria-label="Sign out"
              onClick={() => void logout()}
              className="h-8 w-8"
            >
              <LogOut className="h-4 w-4 text-muted-foreground" aria-hidden="true" />
            </Button>
          )}
        </header>

        <main id="main-content" className="flex-1 p-4 pb-24 sm:pb-6">
          <Outlet />
        </main>

        <nav
          aria-label="Rider navigation"
          className="glass-header fixed inset-x-0 bottom-0 z-20 grid grid-cols-4 border-t border-[var(--border-glass)] sm:sticky"
        >
          {RIDER_NAV.map(({ label, to, icon: Icon, end }) => (
            <NavLink
              key={to}
              to={to}
              end={end}
              className={({ isActive }) =>
                cn(
                  'flex flex-col items-center justify-center gap-1 py-2.5 text-[11px] font-semibold transition-colors',
                  isActive ? 'text-brand-text' : 'text-muted-foreground hover:text-charcoal',
                )
              }
            >
              <Icon className="h-4 w-4" aria-hidden="true" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>
      </div>
    </div>
  );
}
