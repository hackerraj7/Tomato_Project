import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { LoginPage } from '@/pages/auth/LoginPage';
import { RegisterCustomerPage } from '@/pages/auth/RegisterCustomerPage';
import { ProtectedRoute } from '@/components/auth/ProtectedRoute';
import { CustomerDashboardPage } from '@/pages/customer/CustomerDashboardPage';
import { useAuthStore } from '@/stores/auth.store';
import * as authService from '@/services/auth.service';
import type { UserProfile } from '@/types/auth';

vi.mock('@/services/auth.service', () => ({
  loginApi: vi.fn(),
  registerCustomerApi: vi.fn(),
  registerRestaurantApi: vi.fn(),
  registerRiderApi: vi.fn(),
  logoutApi: vi.fn().mockResolvedValue(undefined),
  refreshSessionApi: vi.fn().mockResolvedValue(null),
  fetchCurrentUserApi: vi.fn(),
  forgotPasswordApi: vi.fn(),
  resetPasswordApi: vi.fn(),
}));

const sampleCustomer: UserProfile = {
  id: '11111111-1111-1111-1111-111111111111',
  fullName: 'Priya Sharma',
  email: 'priya@example.com',
  phoneNumber: '+919876543210',
  role: 'CUSTOMER',
  accountStatus: 'ACTIVE',
  emailVerified: false,
};

const sampleAdmin: UserProfile = {
  ...sampleCustomer,
  id: '22222222-2222-2222-2222-222222222222',
  fullName: 'Ops Admin',
  email: 'admin@tomatolive.test',
  role: 'ADMIN',
};

function renderAuthRoutes(initialEntry: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });

  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register/customer" element={<RegisterCustomerPage />} />
          <Route
            path="/customer"
            element={
              <ProtectedRoute allowedRoles={['CUSTOMER']}>
                <CustomerDashboardPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/admin"
            element={
              <ProtectedRoute allowedRoles={['ADMIN']}>
                <h1>Admin Dashboard Stub</h1>
              </ProtectedRoute>
            }
          />
          <Route
            path="/restaurant"
            element={
              <ProtectedRoute allowedRoles={['RESTAURANT']}>
                <h1>Restaurant Dashboard Stub</h1>
              </ProtectedRoute>
            }
          />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Phase 2 Frontend Authentication & RBAC', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.setState({ accessToken: null, user: null, isInitialized: true });
  });

  it('validates required login fields and invalid email', async () => {
    const user = userEvent.setup();
    renderAuthRoutes('/login');

    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Email is required.')).toBeInTheDocument();
    expect(await screen.findByText('Password is required.')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Email address/i), 'invalid-email');
    expect(await screen.findByText('Enter a valid email address.')).toBeInTheDocument();
  });

  it('shows API error alert on invalid login credentials', async () => {
    vi.mocked(authService.loginApi).mockRejectedValueOnce({
      status: 401,
      code: 'INVALID_CREDENTIALS',
      message: 'Invalid email or password.',
    });

    const user = userEvent.setup();
    renderAuthRoutes('/login');

    await user.type(screen.getByLabelText(/Email address/i), 'wrong@example.com');
    await user.type(screen.getByLabelText(/^Password/i), 'WrongPass!1');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByText('Invalid email or password.')).toBeInTheDocument();
  });

  it('logs in and redirects ADMIN to /admin dashboard', async () => {
    vi.mocked(authService.loginApi).mockResolvedValueOnce({
      success: true,
      message: 'Login successful',
      timestamp: '2026-12-24T14:00:00Z',
      data: {
        accessToken: 'jwt-admin-token',
        tokenType: 'Bearer',
        expiresIn: 900,
        user: sampleAdmin,
      },
    });

    const user = userEvent.setup();
    renderAuthRoutes('/login');

    await user.type(screen.getByLabelText(/Email address/i), 'admin@tomatolive.test');
    await user.type(screen.getByLabelText(/^Password/i), 'AdminStrong!Password1');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));

    expect(await screen.findByRole('heading', { name: 'Admin Dashboard Stub' })).toBeInTheDocument();
    expect(useAuthStore.getState().accessToken).toBe('jwt-admin-token');
  });

  it('validates registration password strength and confirmation match', async () => {
    const user = userEvent.setup();
    renderAuthRoutes('/register/customer');

    await user.type(screen.getByLabelText(/Full name/i), 'Priya Sharma');
    await user.type(screen.getByLabelText(/Email address/i), 'priya@example.com');
    await user.type(screen.getByLabelText(/Phone number/i), '+919876543210');
    await user.type(screen.getByLabelText(/^Password/i), 'weak');
    await user.type(screen.getByLabelText(/Confirm password/i), 'different');
    await user.click(screen.getByRole('button', { name: 'Create account' }));

    expect(await screen.findByText('Password must be at least 8 characters.')).toBeInTheDocument();
    expect(await screen.findByText('Passwords do not match.')).toBeInTheDocument();
  });

  it('redirects unauthenticated users from protected route to /login', async () => {
    renderAuthRoutes('/customer');
    expect(
      await screen.findByRole('heading', { name: 'Sign in to Tomato Live' }),
    ).toBeInTheDocument();
  });

  it('blocks unauthorized role with 403 Forbidden page', async () => {
    useAuthStore.setState({
      accessToken: 'jwt-customer-token',
      user: sampleCustomer,
      isInitialized: true,
    });

    renderAuthRoutes('/admin');
    expect(await screen.findByRole('heading', { name: 'Access denied' })).toBeInTheDocument();
    expect(screen.getByText('403 Forbidden')).toBeInTheDocument();
  });

  it('logs out, clears in-memory session, and redirects to /login', async () => {
    useAuthStore.setState({
      accessToken: 'jwt-customer-token',
      user: sampleCustomer,
      isInitialized: true,
    });

    const user = userEvent.setup();
    renderAuthRoutes('/customer');

    await user.click(await screen.findByRole('button', { name: /Sign out/i }));

    await waitFor(() => {
      expect(authService.logoutApi).toHaveBeenCalledTimes(1);
      expect(useAuthStore.getState().accessToken).toBeNull();
      expect(useAuthStore.getState().user).toBeNull();
    });
    expect(
      await screen.findByRole('heading', { name: 'Sign in to Tomato Live' }),
    ).toBeInTheDocument();
  });
});
