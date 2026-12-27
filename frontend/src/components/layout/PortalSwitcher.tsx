import { NavLink } from 'react-router-dom';
import { Bike, ShieldCheck, Store, UtensilsCrossed } from 'lucide-react';
import { cn } from '@/lib/utils';
import type { AppRole } from '@/types/roles';

const PORTAL_LINKS: { role: AppRole; label: string; to: string; icon: typeof Store; end?: boolean }[] = [
  { role: 'customer', label: 'Customer', to: '/', icon: UtensilsCrossed, end: true },
  { role: 'restaurant', label: 'Restaurant', to: '/restaurant', icon: Store },
  { role: 'rider', label: 'Rider', to: '/rider', icon: Bike },
  { role: 'admin', label: 'Admin', to: '/admin', icon: ShieldCheck },
];

interface PortalSwitcherProps {
  activeRole: AppRole;
  className?: string;
}

export function PortalSwitcher({ activeRole, className }: PortalSwitcherProps) {
  return (
    <nav
      aria-label="Application portals"
      className={cn(
        'inline-flex items-center gap-0.5 rounded-lg border border-border bg-muted/60 p-0.5',
        className,
      )}
    >
      {PORTAL_LINKS.map(({ role, label, to, icon: Icon }) => {
        const isActive = role === activeRole;
        return (
          <NavLink
            key={role}
            to={to}
            aria-current={isActive ? 'page' : undefined}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-md px-2.5 py-1.5 text-xs font-medium whitespace-nowrap transition-colors',
              isActive
                ? 'bg-white text-charcoal shadow-subtle'
                : 'text-muted-foreground hover:text-charcoal',
            )}
          >
            <Icon className={cn('h-3.5 w-3.5', isActive && 'text-brand-text')} aria-hidden="true" />
            <span>{label}</span>
          </NavLink>
        );
      })}
    </nav>
  );
}
