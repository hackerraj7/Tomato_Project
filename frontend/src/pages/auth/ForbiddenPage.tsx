import { Link } from 'react-router-dom';
import { ArrowLeft, ShieldAlert } from 'lucide-react';
import { Button } from '@/components/ui/button';
import { useAuthStore } from '@/stores/auth.store';
import { ROLE_DASHBOARD_PATH, ROLE_LABELS } from '@/types/auth';

export function ForbiddenPage() {
  const user = useAuthStore((s) => s.user);
  const homePath = user ? ROLE_DASHBOARD_PATH[user.role] : '/';

  return (
    <main className="flex min-h-[100dvh] items-center justify-center bg-warm p-6">
      <div className="w-full max-w-md rounded-2xl border border-border bg-white p-8 text-center shadow-subtle">
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-xl bg-red-50 text-destructive">
          <ShieldAlert className="h-6 w-6" aria-hidden="true" />
        </div>
        <p className="text-xs font-semibold uppercase tracking-wider text-destructive">403 Forbidden</p>
        <h1 className="mt-1 text-xl font-bold text-charcoal">Access denied</h1>
        <p className="mt-2 text-sm text-muted-foreground">
          {user
            ? `Your account is signed in as ${ROLE_LABELS[user.role]} and does not have permission to open this area.`
            : 'You do not have permission to access this resource.'}
        </p>
        <Button asChild className="mt-6">
          <Link to={homePath}>
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            Go to your dashboard
          </Link>
        </Button>
      </div>
    </main>
  );
}
