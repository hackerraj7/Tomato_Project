import { CheckCircle2, Loader2, WifiOff } from 'lucide-react';
import { useHealthCheck } from '@/hooks/useHealthCheck';
import { Badge } from '@/components/ui/badge';

interface SystemStatusBadgeProps {
  className?: string;
}

export function SystemStatusBadge({ className }: SystemStatusBadgeProps) {
  const { data, isLoading, isError, refetch, isFetching } = useHealthCheck();

  if (isLoading) {
    return (
      <Badge variant="neutral" className={className}>
        <Loader2 className="h-3 w-3 animate-spin" aria-hidden="true" />
        <span>Checking API</span>
      </Badge>
    );
  }

  if (isError || data?.status !== 'UP') {
    return (
      <button
        type="button"
        onClick={() => void refetch()}
        className="inline-flex items-center rounded-md focus-visible:outline-2"
        title="Backend unreachable — click to retry health check"
      >
        <Badge variant="destructive" className={className}>
          <WifiOff className="h-3 w-3" aria-hidden="true" />
          <span>{isFetching ? 'Retrying...' : 'API Offline'}</span>
        </Badge>
      </button>
    );
  }

  return (
    <Badge variant="success" className={className}>
      <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
      <span>API Healthy</span>
    </Badge>
  );
}
