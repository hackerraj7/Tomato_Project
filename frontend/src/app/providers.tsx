import { useEffect, useState, type ReactNode } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ErrorBoundary } from '@/components/common/ErrorBoundary';
import { ToastContainer } from '@/components/common/ToastContainer';
import { refreshAccessTokenOnce } from '@/lib/api-client';
import { useAuthStore } from '@/stores/auth.store';

function SessionInitializer({ children }: { children: ReactNode }) {
  const isInitialized = useAuthStore((s) => s.isInitialized);
  const setInitialized = useAuthStore((s) => s.setInitialized);

  useEffect(() => {
    if (isInitialized) return;
    let active = true;
    // Restore session silently from HttpOnly refresh cookie without touching localStorage.
    refreshAccessTokenOnce().finally(() => {
      if (active) setInitialized(true);
    });
    return () => {
      active = false;
    };
  }, [isInitialized, setInitialized]);

  return <>{children}</>;
}

export function AppProviders({ children }: { children: ReactNode }) {
  const [queryClient] = useState(
    () =>
      new QueryClient({
        defaultOptions: {
          queries: {
            refetchOnWindowFocus: false,
            retry: 1,
          },
        },
      }),
  );

  return (
    <ErrorBoundary>
      <QueryClientProvider client={queryClient}>
        <SessionInitializer>{children}</SessionInitializer>
        <ToastContainer />
      </QueryClientProvider>
    </ErrorBoundary>
  );
}
