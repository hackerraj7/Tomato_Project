import { create } from 'zustand';
import type { UserProfile } from '@/types/auth';

/**
 * In-memory authentication store.
 * Access tokens are NEVER written to localStorage or sessionStorage.
 * Refresh tokens are stored exclusively in HttpOnly, SameSite cookies managed by the backend.
 */
interface AuthState {
  accessToken: string | null;
  user: UserProfile | null;
  isInitialized: boolean;
  setSession: (accessToken: string, user: UserProfile) => void;
  setUser: (user: UserProfile) => void;
  clearSession: () => void;
  setInitialized: (initialized: boolean) => void;
}

export const useAuthStore = create<AuthState>((set) => ({
  accessToken: null,
  user: null,
  isInitialized: false,

  setSession: (accessToken, user) =>
    set({
      accessToken,
      user,
      isInitialized: true,
    }),

  setUser: (user) => set({ user }),

  clearSession: () =>
    set({
      accessToken: null,
      user: null,
      isInitialized: true,
    }),

  setInitialized: (initialized) => set({ isInitialized: initialized }),
}));
