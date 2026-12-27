import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { Loader2 } from 'lucide-react';
import { useAuthStore } from '@/stores/auth.store';
import type { UserRole } from '@/types/auth';
import { ForbiddenPage } from '@/pages/auth/ForbiddenPage';

interface ProtectedRouteProps {
  allowedRoles: UserRole[];
  children: ReactNode;
}

export function ProtectedRoute({ allowedRoles, children }: ProtectedRouteProps) {
  const isInitialized = useAuthStore((s) => s.isInitialized);
  const user = useAuthStore((s) => s.user);
  const location = useLocation();

  if (!isInitialized) {
    return (
      <main className="flex min-h-[100dvh] items-center justify-center bg-warm p-6">
        <div className="flex items-center gap-2.5 text-sm font-medium text-muted-foreground">
          <Loader2 className="h-4 w-4 animate-spin text-brand-text" aria-hidden="true" />
          <span>Verifying session...</span>
        </div>
      </main>
    );
  }

  if (!user) {
    const safeDestination = `${location.pathname}${location.search}`;
    return <Navigate to="/login" state={{ from: safeDestination }} replace />;
  }

  if (!allowedRoles.includes(user.role)) {
    return <ForbiddenPage />;
  }

  return <>{children}</>;
}
