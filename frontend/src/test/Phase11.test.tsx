import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AdminOverviewPage } from '@/pages/admin/AdminOverviewPage';
import { AdminRidersPage } from '@/pages/admin/AdminRidersPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as adminService from '@/services/admin-analytics.service';

vi.mock('@/hooks/useHealthCheck', () => ({
  useHealthCheck: () => ({
    data: { status: 'UP', service: 'tomato-live-backend' },
    isLoading: false,
    isError: false,
    refetch: vi.fn(),
  }),
  useDependenciesHealth: () => ({
    data: {
      service: 'tomato-live-backend',
      checkedAt: '2026-12-24T12:00:00Z',
      postgresql: { status: 'UP', postgis: 'AVAILABLE' },
      redis: { status: 'UP' },
    },
    isLoading: false,
    isError: false,
    refetch: vi.fn(),
  }),
}));

vi.mock('@/services/admin-analytics.service', () => ({
  fetchDashboardSummary: vi.fn(),
  fetchOrderAnalytics: vi.fn(),
  fetchRevenueAnalytics: vi.fn(),
  fetchAdminRiders: vi.fn(),
  updateAdminRiderVerification: vi.fn(),
  updateAdminRiderSuspension: vi.fn(),
}));

function renderAdmin(ui: React.ReactElement) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      {ui}
      <ToastContainer />
    </QueryClientProvider>,
  );
}

describe('Phase 11 Admin Dashboard & Operations UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(adminService.fetchDashboardSummary).mockResolvedValue({
      totalOrders: 12,
      ordersToday: 4,
      ordersByStatus: { DELIVERED: 8, PLACED: 4 },
      completedOrders: 8,
      cancelledOrders: 0,
      totalCustomers: 6,
      activeRestaurants: 3,
      pendingRestaurantApprovals: 1,
      totalRiders: 5,
      onlineAvailableRiders: 3,
      activeDeliveries: 2,
      dispatchAssigned: 10,
      dispatchExhausted: 0,
      paymentTotalsByStatus: { SUCCEEDED: 3200, PENDING: 400 },
      grossSuccessfulPaymentVolume: 3200,
      refundedPaymentTotal: 0,
      netRevenueAfterRefunds: 3200,
      generatedAt: '2026-12-24T12:00:00Z',
      timezone: 'UTC',
    });
    vi.mocked(adminService.fetchOrderAnalytics).mockResolvedValue({
      startDate: '2026-12-11',
      endDate: '2026-12-24',
      totalOrders: 12,
      completedOrders: 8,
      cancelledOrders: 0,
      averageOrderValue: 400,
      averageProcessingMinutes: 28.5,
      ordersByStatus: { DELIVERED: 8 },
      ordersOverTime: [{ date: '2026-12-24', count: 4 }],
      volumeByRestaurant: [],
    });
    vi.mocked(adminService.fetchRevenueAnalytics).mockResolvedValue({
      startDate: '2026-12-11',
      endDate: '2026-12-24',
      successfulTotal: 3200,
      failedTotal: 0,
      pendingTotal: 400,
      refundedTotal: 0,
      netRevenueAfterRefunds: 3200,
      averageSuccessfulOrderValue: 400,
      successRatePercent: 88.9,
      failureRatePercent: 0,
      revenueOverTime: [{ date: '2026-12-24', amount: 1200 }],
      note: 'Only SUCCEEDED payments counted.',
    });
  });

  it('renders live KPI metrics, AOV, and data-driven charts on AdminOverviewPage', async () => {
    renderAdmin(<AdminOverviewPage />);

    expect(await screen.findByText('12')).toBeInTheDocument();
    expect(screen.getAllByText('₹3200.00').length).toBeGreaterThanOrEqual(1);
    expect(screen.getByText('28.5 min')).toBeInTheDocument();
    expect(screen.getByRole('figure', { name: 'Orders over time' })).toBeInTheDocument();
    expect(screen.getByRole('figure', { name: 'Revenue over time' })).toBeInTheDocument();
  });

  it('verifies a pending rider on AdminRidersPage', async () => {
    vi.mocked(adminService.fetchAdminRiders).mockResolvedValue({
      content: [
        {
          id: 'r-1',
          userId: 'u-1',
          fullName: 'Kiran Rao',
          email: 'kiran@t.com',
          phoneNumber: '+919100000010',
          vehicleType: 'SCOOTER',
          vehicleRegistrationNumber: 'TS09AA1111',
          verificationStatus: 'PENDING',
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
        },
      ],
      page: 0,
      size: 50,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(adminService.updateAdminRiderVerification).mockResolvedValue({
      id: 'r-1',
      verificationStatus: 'VERIFIED',
    } as never);

    const user = userEvent.setup();
    renderAdmin(<AdminRidersPage />);

    await user.click(await screen.findByRole('button', { name: 'Verify' }));
    await waitFor(() => {
      expect(adminService.updateAdminRiderVerification).toHaveBeenCalledWith('r-1', 'VERIFIED');
    });
  });
});
