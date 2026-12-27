export type AppRole = 'customer' | 'restaurant' | 'rider' | 'admin';

export interface RolePortal {
  id: AppRole;
  label: string;
  path: string;
  description: string;
  phaseHint: string;
}

export const ROLE_PORTALS: RolePortal[] = [
  {
    id: 'customer',
    label: 'Customer',
    path: '/customer',
    description: 'Discover restaurants, search food, manage cart, and track orders.',
    phaseHint: 'Ordering',
  },
  {
    id: 'restaurant',
    label: 'Restaurant',
    path: '/restaurant',
    description: 'Manage incoming orders, kitchen readiness, and menu catalog.',
    phaseHint: 'Kitchen',
  },
  {
    id: 'rider',
    label: 'Rider',
    path: '/rider',
    description: 'Mobile-first delivery offers, availability toggle, and active drops.',
    phaseHint: 'Dispatch',
  },
  {
    id: 'admin',
    label: 'Admin',
    path: '/admin',
    description: 'City-wide operations, live orders, dispatch monitoring, and fleet health.',
    phaseHint: 'Operations',
  },
];
