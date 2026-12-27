import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { CustomerOrderTrackingPage } from '@/pages/customer/CustomerOrderTrackingPage';
import { RiderActiveDeliveryPage } from '@/pages/rider/RiderActiveDeliveryPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as trackingHook from '@/hooks/useOrderTrackingStream';
import * as riderService from '@/services/rider.service';
import * as trackingService from '@/services/tracking.service';
import type { TrackingSnapshotDto } from '@/types/tracking';

vi.mock('@/hooks/useOrderTrackingStream', () => ({
  useOrderTrackingStream: vi.fn(),
}));

vi.mock('@/services/rider.service', () => ({
  fetchMyRiderProfile: vi.fn(),
  fetchMyRiderOrders: vi.fn(),
}));

vi.mock('@/services/tracking.service', () => ({
  fetchTrackingSnapshot: vi.fn(),
  fetchOrderEta: vi.fn(),
  confirmRiderPickup: vi.fn(),
  confirmRiderDelivery: vi.fn(),
}));

const baseSnapshot: TrackingSnapshotDto = {
  orderId: 'ord-1',
  orderNumber: 'TL-9901',
  status: 'READY',
  paymentStatus: 'SUCCEEDED',
  trackingActive: true,
  latestSequence: 2,
  timestamp: '2026-12-24T12:00:00Z',
  restaurant: {
    id: 'rest-1',
    name: 'Live Kitchen',
    addressLine: '1 Main Rd, Hyderabad',
    latitude: 17.385,
    longitude: 78.4867,
  },
  delivery: {
    addressLine: '22 Park St, Hyderabad',
    latitude: 17.405,
    longitude: 78.4967,
  },
  assignedRider: null,
  eta: {
    orderId: 'ord-1',
    available: true,
    status: 'ESTIMATED_WITH_PREP',
    estimatedDurationMinutes: 18,
    estimatedArrivalAt: '2026-12-24T12:18:00Z',
    distanceMeters: 3100,
    distanceBasis: 'HAVERSINE_ROAD_APPROX',
    speedAssumptionKmh: 24,
    calculatedAt: '2026-12-24T12:00:00Z',
    reason: null,
    disclaimer: 'Distance-based estimate using average urban speed.',
  },
};

function renderAt(ui: React.ReactElement, path: string, route: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path={route} element={ui} />
        </Routes>
        <ToastContainer />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Phase 9 Real-Time Order Tracking & ETA UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('hides rider info before assignment and shows ETA estimate', () => {
    vi.mocked(trackingHook.useOrderTrackingStream).mockReturnValue({
      snapshot: baseSnapshot,
      connectionState: 'connected',
      errorMessage: null,
      refreshSnapshot: vi.fn(),
    });

    renderAt(
      <CustomerOrderTrackingPage />,
      '/customer/orders/ord-1/track',
      '/customer/orders/:id/track',
    );

    expect(screen.getByText(/Live Tracking · TL-9901/i)).toBeInTheDocument();
    expect(screen.getByText('~18 min')).toBeInTheDocument();
    expect(screen.getByText(/Rider location will appear here once/i)).toBeInTheDocument();
    expect(screen.getByText('Live')).toBeInTheDocument();
  });

  it('shows assigned rider details and unavailable ETA state cleanly', () => {
    vi.mocked(trackingHook.useOrderTrackingStream).mockReturnValue({
      snapshot: {
        ...baseSnapshot,
        status: 'PICKED_UP',
        assignedRider: {
          riderId: 'rider-1',
          name: 'Vikram Singh',
          vehicleType: 'MOTORCYCLE',
          vehicleRegistrationNumber: 'TS09AB1234',
          location: {
            latitude: 17.392,
            longitude: 78.49,
            accuracyMeters: 10,
            recordedAt: '2026-12-24T12:05:00Z',
            fresh: false,
          },
        },
        eta: {
          ...baseSnapshot.eta,
          available: false,
          status: 'ETA_UNAVAILABLE',
          estimatedDurationMinutes: null,
          reason: 'Assigned rider GPS location is temporarily unavailable or stale.',
        },
      },
      connectionState: 'connected',
      errorMessage: null,
      refreshSnapshot: vi.fn(),
    });

    renderAt(
      <CustomerOrderTrackingPage />,
      '/customer/orders/ord-1/track',
      '/customer/orders/:id/track',
    );

    expect(screen.getByText('Vikram Singh')).toBeInTheDocument();
    expect(screen.getByText('ETA unavailable')).toBeInTheDocument();
    expect(screen.getByText(/Rider location temporarily unavailable/i)).toBeInTheDocument();
  });

  it('allows assigned rider to confirm pickup on RiderActiveDeliveryPage', async () => {
    vi.mocked(riderService.fetchMyRiderProfile).mockResolvedValue({
      id: 'rider-1',
      userId: 'u1',
      fullName: 'Vikram Singh',
      email: 'v@t.com',
      phoneNumber: '+919800000001',
      vehicleType: 'MOTORCYCLE',
      vehicleRegistrationNumber: 'TS09AB1234',
      verificationStatus: 'VERIFIED',
      availabilityStatus: 'AVAILABLE',
      effectiveAvailabilityStatus: 'AVAILABLE',
      dispatchEligible: true,
      locationFresh: true,
      currentLatitude: 17.386,
      currentLongitude: 78.487,
      currentAccuracyMeters: 10,
      currentSpeedMps: 0,
      currentHeadingDeg: 0,
      currentLocationAt: new Date().toISOString(),
      lastSeenAt: new Date().toISOString(),
      maxOrderCapacity: 2,
      activeOrderCount: 1,
      createdAt: '2026-12-24T12:00:00Z',
      updatedAt: '2026-12-24T12:00:00Z',
    });
    vi.mocked(riderService.fetchMyRiderOrders).mockResolvedValue({
      content: [
        {
          id: 'ord-1',
          orderNumber: 'TL-9901',
          restaurantId: 'rest-1',
          restaurantName: 'Live Kitchen',
          status: 'READY',
          paymentStatus: 'SUCCEEDED',
          total: 292,
          itemCount: 1,
          createdAt: '2026-12-24T12:00:00Z',
        },
      ],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(trackingHook.useOrderTrackingStream).mockReturnValue({
      snapshot: baseSnapshot,
      connectionState: 'connected',
      errorMessage: null,
      refreshSnapshot: vi.fn(),
    });
    vi.mocked(trackingService.confirmRiderPickup).mockResolvedValue({} as never);

    const user = userEvent.setup();
    renderAt(<RiderActiveDeliveryPage />, '/rider/active', '/rider/active');

    await user.click(await screen.findByRole('button', { name: /Confirm Pickup/i }));
    await waitFor(() => {
      expect(trackingService.confirmRiderPickup).toHaveBeenCalledWith('ord-1');
    });
  });
});
