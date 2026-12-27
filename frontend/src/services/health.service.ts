import { apiClient } from '@/lib/api-client';
import type { ApiResponse, DependenciesHealthResponse, HealthResponse } from '@/types/api';

export async function fetchHealth(): Promise<HealthResponse> {
  const { data } = await apiClient.get<HealthResponse>('/api/health');
  return data;
}

export async function fetchDependenciesHealth(): Promise<DependenciesHealthResponse> {
  const { data } = await apiClient.get<ApiResponse<DependenciesHealthResponse>>(
    '/api/health/dependencies',
  );
  return data.data;
}
