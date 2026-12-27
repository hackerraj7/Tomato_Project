import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { env } from '@/config/env';
import { useAuthStore } from '@/stores/auth.store';
import type { ApiResponse } from '@/types/api';
import type { AuthResponseData } from '@/types/auth';

export interface NormalizedApiError {
  status: number;
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

const AUTH_SKIP_REFRESH_PATHS = [
  '/api/auth/login',
  '/api/auth/refresh',
  '/api/auth/logout',
  '/api/auth/register/',
  '/api/auth/forgot-password',
  '/api/auth/reset-password',
];

export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 10000,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

// Single-flight promise ensures concurrent 401 responses trigger only ONE refresh request.
let refreshPromise: Promise<string | null> | null = null;

export async function refreshAccessTokenOnce(): Promise<string | null> {
  if (!refreshPromise) {
    refreshPromise = axios
      .post<ApiResponse<AuthResponseData>>(
        `${env.apiBaseUrl}/api/auth/refresh`,
        {},
        {
          withCredentials: true,
          timeout: 10000,
          headers: { Accept: 'application/json' },
        },
      )
      .then((response) => {
        const data = response.data?.data;
        if (data?.accessToken && data?.user) {
          useAuthStore.getState().setSession(data.accessToken, data.user);
          return data.accessToken;
        }
        useAuthStore.getState().clearSession();
        return null;
      })
      .catch(() => {
        useAuthStore.getState().clearSession();
        return null;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }

  return refreshPromise;
}

apiClient.interceptors.request.use((config) => {
  const token = useAuthStore.getState().accessToken;
  if (token && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

type RetriableConfig = InternalAxiosRequestConfig & { _retry?: boolean };

function shouldSkipRefresh(url: string | undefined): boolean {
  if (!url) return true;
  return AUTH_SKIP_REFRESH_PATHS.some((path) => url.includes(path));
}

apiClient.interceptors.response.use(
  (response) => response,
  async (
    error: AxiosError<{ code?: string; message?: string; fieldErrors?: Record<string, string> }>,
  ) => {
    const originalRequest = error.config as RetriableConfig | undefined;

    if (
      error.response?.status === 401 &&
      originalRequest &&
      !originalRequest._retry &&
      !shouldSkipRefresh(originalRequest.url) &&
      useAuthStore.getState().accessToken !== null
    ) {
      originalRequest._retry = true;
      const newToken = await refreshAccessTokenOnce();
      if (newToken) {
        originalRequest.headers.Authorization = `Bearer ${newToken}`;
        return apiClient(originalRequest);
      }
    }

    const normalized: NormalizedApiError = {
      status: error.response?.status ?? 0,
      code:
        error.response?.data?.code ??
        (error.code === 'ECONNABORTED' ? 'TIMEOUT' : 'NETWORK_ERROR'),
      message:
        error.response?.data?.message ??
        (error.response
          ? `Request failed with status ${error.response.status}`
          : 'Unable to reach the Tomato Live API server.'),
      fieldErrors: error.response?.data?.fieldErrors,
    };

    return Promise.reject(normalized);
  },
);
