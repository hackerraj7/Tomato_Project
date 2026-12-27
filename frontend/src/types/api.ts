export interface ApiResponse<T> {
  success: boolean;
  data: T;
  message?: string;
  timestamp: string;
}

export interface HealthResponse {
  status: 'UP' | 'DOWN' | string;
  service: string;
}

export interface DependencyHealth {
  status: 'UP' | 'DOWN' | 'UNKNOWN' | string;
  postgis?: 'AVAILABLE' | 'NOT_INSTALLED' | string;
  reason?: string;
}

export interface DependenciesHealthResponse {
  service: string;
  checkedAt: string;
  postgresql: DependencyHealth;
  redis: DependencyHealth;
}
