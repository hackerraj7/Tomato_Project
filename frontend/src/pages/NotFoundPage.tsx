import { Link } from 'react-router-dom';
import { ArrowLeft, Compass } from 'lucide-react';
import { Button } from '@/components/ui/button';

export function NotFoundPage() {
  return (
    <main className="flex min-h-[100dvh] items-center justify-center bg-warm p-6">
      <div className="w-full max-w-md rounded-2xl border border-border bg-white p-8 text-center shadow-subtle">
        <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-xl bg-brand-soft text-brand-text">
          <Compass className="h-6 w-6" aria-hidden="true" />
        </div>
        <p className="text-xs font-semibold uppercase tracking-wider text-brand-text">404</p>
        <h1 className="mt-1 text-xl font-bold text-charcoal">Page not found</h1>
        <p className="mt-2 text-sm text-muted-foreground">
          The page you are looking for does not exist in Tomato Live.
        </p>
        <Button asChild className="mt-6">
          <Link to="/">
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            Return home
          </Link>
        </Button>
      </div>
    </main>
  );
}
