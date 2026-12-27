import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { CheckCircle2, ShieldCheck, Store, Truck } from 'lucide-react';
import { BrandLogo } from '@/components/common/BrandLogo';
import { ThemeToggle } from '@/components/common/ThemeToggle';

interface AuthLayoutProps {
  title: string;
  subtitle: string;
  tone?: 'friendly' | 'business';
  children: ReactNode;
  footer?: ReactNode;
}

export function AuthLayout({
  title,
  subtitle,
  tone = 'friendly',
  children,
  footer,
}: AuthLayoutProps) {
  return (
    <div className="relative grid min-h-[100dvh] bg-ops lg:grid-cols-[0.95fr_1.05fr]">
      <div className="bazaar-mesh" aria-hidden="true" />
      <a href="#main-content" className="skip-link visually-hidden">
        Skip to main content
      </a>

      {/* Left Brand Panel (Desktop) */}
      <aside className="glass-header relative z-10 hidden flex-col justify-between border-r border-[var(--border-glass)] p-10 lg:flex">
        <div className="flex items-center justify-between">
          <Link to="/" aria-label="Return to Tomato Live home">
            <BrandLogo subtitle={tone === 'business' ? 'Partner & Ops Access' : 'Delivery Platform'} />
          </Link>
          <ThemeToggle className="h-9 w-9" />
        </div>

        <div className="max-w-md space-y-6">
          <div className="space-y-2.5">
            <p className="text-xs font-semibold uppercase tracking-wider text-brand-text">
              {tone === 'business' ? 'Tomato Live Operations' : 'Fresh. Fast. Tracked.'}
            </p>
            <h2 className="text-2xl font-bold tracking-tight text-charcoal">
              {tone === 'business'
                ? 'Secure access for kitchens, fleet teams, and platform operations.'
                : 'Order from local favorites and follow every delivery live.'}
            </h2>
            <p className="text-sm leading-relaxed text-muted-foreground">
              Role-isolated authentication with short-lived JWT tokens, rotating HttpOnly refresh
              cookies, and server-verified permissions.
            </p>
          </div>

          <ul className="space-y-3 text-sm text-charcoal">
            <li className="flex items-start gap-2.5">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-success" aria-hidden="true" />
              <span>Short-lived access tokens held in memory, never localStorage.</span>
            </li>
            <li className="flex items-start gap-2.5">
              <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-brand-text" aria-hidden="true" />
              <span>Dedicated dashboards for Customers, Restaurants, Riders, and Admins.</span>
            </li>
            <li className="flex items-start gap-2.5">
              {tone === 'business' ? (
                <Store className="mt-0.5 h-4 w-4 shrink-0 text-brand-text" aria-hidden="true" />
              ) : (
                <Truck className="mt-0.5 h-4 w-4 shrink-0 text-brand-text" aria-hidden="true" />
              )}
              <span>Built for ~50,000 daily city orders with PostGIS and Redis Streams.</span>
            </li>
          </ul>
        </div>

        <p className="text-xs text-muted-foreground">
          Tomato Live · Live Food Delivery &amp; Real-Time Dispatch
        </p>
      </aside>

      {/* Right Form Area */}
      <main
        id="main-content"
        className="relative z-10 flex flex-col items-center justify-center px-4 py-8 sm:px-6 lg:px-10"
      >
        <div className="mb-6 flex w-full max-w-md items-center justify-between lg:hidden">
          <Link to="/" aria-label="Return to Tomato Live home">
            <BrandLogo subtitle={tone === 'business' ? 'Partner & Ops Access' : 'Delivery Platform'} />
          </Link>
          <ThemeToggle className="h-9 w-9" />
        </div>

        <div className="glass-card w-full max-w-md rounded-[24px] p-6 sm:p-8">
          <header className="mb-6 space-y-1">
            <h1 className="text-xl font-bold tracking-tight text-charcoal sm:text-2xl">{title}</h1>
            <p className="text-sm text-muted-foreground">{subtitle}</p>
          </header>

          {children}

          {footer && <div className="mt-6 border-t border-border pt-5">{footer}</div>}
        </div>
      </main>
    </div>
  );
}
