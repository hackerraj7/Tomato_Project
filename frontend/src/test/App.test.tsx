import { describe, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { CustomerLayout } from '@/layouts/customer/CustomerLayout';
import { CustomerHomePage } from '@/pages/customer/CustomerHomePage';
import { RestaurantLayout } from '@/layouts/restaurant/RestaurantLayout';
import { RestaurantDashboardPage } from '@/pages/restaurant/RestaurantDashboardPage';
import { RiderLayout } from '@/layouts/rider/RiderLayout';
import { RiderHomePage } from '@/pages/rider/RiderHomePage';
import { AdminLayout } from '@/layouts/admin/AdminLayout';
import { AdminOverviewPage } from '@/pages/admin/AdminOverviewPage';

vi.mock('@/services/health.service', () => ({
  fetchHealth: vi.fn().mockResolvedValue({ status: 'UP', service: 'tomato-live-backend' }),
  fetchDependenciesHealth: vi.fn().mockResolvedValue({
    service: 'tomato-live-backend',
    checkedAt: '2026-12-24T13:00:00Z',
    postgresql: { status: 'UP', postgis: 'AVAILABLE' },
    redis: { status: 'UP' },
  }),
}));

vi.mock('@/services/restaurant.service', () => ({
  fetchMyRestaurant: vi.fn().mockResolvedValue({
    id: 'rest-1',
    ownerUserId: 'owner-1',
    restaurantName: 'Spice Hub',
    slug: 'spice-hub',
    description: 'Fresh meals',
    email: 'owner@spice.com',
    phoneNumber: '+919876543210',
    addressLine: '42 MG Road',
    city: 'Hyderabad',
    state: 'Telangana',
    postalCode: '500001',
    country: 'India',
    latitude: null,
    longitude: null,
    cuisineTypes: ['Biryani'],
    averagePreparationMinutes: 25,
    minimumOrderAmount: 149,
    restaurantImageUrl: null,
    bannerImageUrl: null,
    isOpen: true,
    isActive: true,
    approvalStatus: 'APPROVED',
    approvalNotes: null,
    approvedAt: null,
    createdAt: '2026-12-24T00:00:00Z',
    updatedAt: '2026-12-24T00:00:00Z',
  }),
  fetchMyRestaurantSummary: vi.fn().mockResolvedValue({
    hasRestaurantProfile: true,
    profileCompletionPercent: 80,
    approvalStatus: 'APPROVED',
    isOpen: true,
    totalCategories: 2,
    totalMenuItems: 5,
    availableMenuItems: 4,
    unavailableMenuItems: 1,
  }),
  fetchPublicRestaurants: vi.fn().mockResolvedValue({
    content: [],
    page: 0,
    size: 12,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  }),
}));

vi.mock('@/services/admin-analytics.service', () => ({
  fetchDashboardSummary: vi.fn().mockResolvedValue({
    totalOrders: 0,
    ordersToday: 0,
    ordersByStatus: {},
    completedOrders: 0,
    cancelledOrders: 0,
    totalCustomers: 0,
    activeRestaurants: 0,
    pendingRestaurantApprovals: 0,
    totalRiders: 0,
    onlineAvailableRiders: 0,
    activeDeliveries: 0,
    dispatchAssigned: 0,
    dispatchExhausted: 0,
    paymentTotalsByStatus: {},
    grossSuccessfulPaymentVolume: 0,
    refundedPaymentTotal: 0,
    netRevenueAfterRefunds: 0,
    generatedAt: '2026-12-24T12:00:00Z',
    timezone: 'UTC',
  }),
  fetchOrderAnalytics: vi.fn().mockResolvedValue({
    startDate: '2026-12-11',
    endDate: '2026-12-24',
    totalOrders: 0,
    completedOrders: 0,
    cancelledOrders: 0,
    averageOrderValue: 0,
    averageProcessingMinutes: null,
    ordersByStatus: {},
    ordersOverTime: [],
    volumeByRestaurant: [],
  }),
  fetchRevenueAnalytics: vi.fn().mockResolvedValue({
    startDate: '2026-12-11',
    endDate: '2026-12-24',
    successfulTotal: 0,
    failedTotal: 0,
    pendingTotal: 0,
    refundedTotal: 0,
    netRevenueAfterRefunds: 0,
    averageSuccessfulOrderValue: 0,
    successRatePercent: 0,
    failureRatePercent: 0,
    revenueOverTime: [],
    note: '',
  }),
}));

vi.mock('@/services/rider.service', () => ({
  fetchMyRiderProfile: vi.fn().mockResolvedValue({
    id: 'rider-1',
    userId: 'user-r1',
    fullName: 'Vikram Singh',
    email: 'vikram@example.com',
    phoneNumber: '+919600000001',
    vehicleType: 'MOTORCYCLE',
    vehicleRegistrationNumber: 'TS09AB1234',
    verificationStatus: 'VERIFIED',
    availabilityStatus: 'OFFLINE',
    effectiveAvailabilityStatus: 'OFFLINE',
    dispatchEligible: false,
    locationFresh: false,
    currentLatitude: null,
    currentLongitude: null,
    currentAccuracyMeters: null,
    currentSpeedMps: null,
    currentHeadingDeg: null,
    currentLocationAt: null,
    lastSeenAt: null,
    maxOrderCapacity: 2,
    activeOrderCount: 0,
    createdAt: '2026-12-24T12:00:00Z',
    updatedAt: '2026-12-24T12:00:00Z',
  }),
  fetchMyRiderOrders: vi.fn().mockResolvedValue({
    content: [],
    page: 0,
    size: 10,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
  }),
  updateMyRiderAvailability: vi.fn(),
  sendRiderLocation: vi.fn(),
}));

function renderWithProviders(initialEntry: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });

  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/" element={<CustomerLayout />}>
            <Route index element={<CustomerHomePage />} />
          </Route>
          <Route path="/restaurant" element={<RestaurantLayout />}>
            <Route index element={<RestaurantDashboardPage />} />
          </Route>
          <Route path="/rider" element={<RiderLayout />}>
            <Route index element={<RiderHomePage />} />
          </Route>
          <Route path="/admin" element={<AdminLayout />}>
            <Route index element={<AdminOverviewPage />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Tomato Live Phase 1 Role Shells', () => {
  it('renders Customer shell with live health probe', async () => {
    renderWithProviders('/');
    expect(
      screen.getByRole('heading', { name: /Fresh Meals, Delivered Live/i }),
    ).toBeInTheDocument();
    expect(await screen.findByText('tomato-live-backend')).toBeInTheDocument();
  });

  it('renders Restaurant console shell', async () => {
    renderWithProviders('/restaurant');
    expect(await screen.findByRole('heading', { name: 'Kitchen Dashboard' })).toBeInTheDocument();
  });

  it('renders Rider mobile-first shell', async () => {
    renderWithProviders('/rider');
    expect(await screen.findByRole('heading', { name: 'Rider Shift' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Go Online/i })).toBeInTheDocument();
  });

  it('renders Admin overview shell with dependency cards', async () => {
    renderWithProviders('/admin');
    expect(screen.getByRole('heading', { name: 'Platform Overview' })).toBeInTheDocument();
    expect(await screen.findByText('AVAILABLE')).toBeInTheDocument();
  });
});
