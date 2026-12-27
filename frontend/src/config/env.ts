export const env = {
  apiBaseUrl: (import.meta.env.VITE_API_BASE_URL as string | undefined) ?? '',
  appName: (import.meta.env.VITE_APP_NAME as string | undefined) ?? 'Tomato Live',
  appEnv: (import.meta.env.VITE_APP_ENV as string | undefined) ?? 'development',
} as const;
