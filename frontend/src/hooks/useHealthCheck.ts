import { useQuery } from '@tanstack/react-query';
import { fetchDependenciesHealth, fetchHealth } from '@/services/health.service';

export function useHealthCheck() {
  return useQuery({
    queryKey: ['system', 'health'],
    queryFn: fetchHealth,
    retry: 1,
    staleTime: 15_000,
    refetchInterval: 30_000,
  });
}

export function useDependenciesHealth(enabled = true) {
  return useQuery({
    queryKey: ['system', 'dependencies'],
    queryFn: fetchDependenciesHealth,
    enabled,
    retry: 0,
    staleTime: 15_000,
  });
}
