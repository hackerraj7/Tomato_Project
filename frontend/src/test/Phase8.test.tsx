import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RiderOffersPage } from '@/pages/rider/RiderOffersPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as riderService from '@/services/rider.service';
import * as dispatchService from '@/services/dispatch.service';
import type { RiderDto } from '@/types/rider';

vi.mock('@/services/rider.service', () => ({
  fetchMyRiderProfile: vi.fn(),
}));

vi.mock('@/services/dispatch.service', () => ({
  fetchRiderOffers: vi.fn(),
  acceptRiderOffer: vi.fn(),
  declineRiderOffer: vi.fn(),
}));

const onlineRider: RiderDto = {
  id: 'rider-1',
  userId: 'user-r1',
  fullName: 'Arjun',
  email: 'arjun@t.com',
  phoneNumber: '+919700000001',
  vehicleType: 'MOTORCYCLE',
  vehicleRegistrationNumber: 'TS09AB1234',
  verificationStatus: 'VERIFIED',
  availabilityStatus: 'AVAILABLE',
  effectiveAvailabilityStatus: 'AVAILABLE',
  dispatchEligible: true,
  locationFresh: true,
  currentLatitude: 17.385,
  currentLongitude: 78.4867,
  currentAccuracyMeters: 10,
  currentSpeedMps: 0,
  currentHeadingDeg: 0,
  currentLocationAt: new Date().toISOString(),
  lastSeenAt: new Date().toISOString(),
  maxOrderCapacity: 2,
  activeOrderCount: 0,
  createdAt: '2026-12-24T12:00:00Z',
  updatedAt: '2026-12-24T12:00:00Z',
};

function renderOffers() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <RiderOffersPage />
        <ToastContainer />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Phase 8 Dispatch Offers UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(riderService.fetchMyRiderProfile).mockResolvedValue(onlineRider);
  });

  it('displays active offer with countdown and accepts atomically', async () => {
    vi.mocked(dispatchService.fetchRiderOffers).mockResolvedValue({
      offers: [
        {
          offer_id: 'off-1',
          order_id: 'ord-1',
          order_number: 'TL-8001',
          restaurant_name: 'Dispatch Kitchen',
          distance_meters: 850,
          status: 'PENDING',
          created_at: new Date().toISOString(),
          expires_at: new Date(Date.now() + 25_000).toISOString(),
          remaining_seconds: 25,
        },
      ],
    });
    vi.mocked(dispatchService.acceptRiderOffer).mockResolvedValue({
      assignment_id: 'asgn-1',
      offer_id: 'off-1',
      order_id: 'ord-1',
      rider_id: 'rider-1',
      order_status: 'READY',
      assignment_status: 'ACTIVE',
      rider_active_orders: 1,
      rider_max_capacity: 2,
      rider_availability: 'AVAILABLE',
      assigned_at: new Date().toISOString(),
    });

    const user = userEvent.setup();
    renderOffers();

    expect(await screen.findByText('Dispatch Kitchen')).toBeInTheDocument();
    expect(screen.getByText(/850 m from your position/i)).toBeInTheDocument();
    expect(screen.getByText(/s left/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Accept' }));
    await waitFor(() => {
      expect(dispatchService.acceptRiderOffer).toHaveBeenCalledWith('rider-1', 'off-1');
    });
  });

  it('declines an offer and shows feedback', async () => {
    vi.mocked(dispatchService.fetchRiderOffers).mockResolvedValue({
      offers: [
        {
          offer_id: 'off-2',
          order_id: 'ord-2',
          order_number: 'TL-8002',
          restaurant_name: 'Curry Hub',
          distance_meters: 1500,
          status: 'PENDING',
          created_at: new Date().toISOString(),
          expires_at: new Date(Date.now() + 20_000).toISOString(),
          remaining_seconds: 20,
        },
      ],
    });
    vi.mocked(dispatchService.declineRiderOffer).mockResolvedValue({
      offer_id: 'off-2',
      order_id: 'ord-2',
      order_number: 'TL-8002',
      restaurant_name: 'Curry Hub',
      distance_meters: 1500,
      status: 'DECLINED',
      created_at: new Date().toISOString(),
      expires_at: new Date(Date.now() + 20_000).toISOString(),
      remaining_seconds: 0,
    });

    const user = userEvent.setup();
    renderOffers();
    await user.click(await screen.findByRole('button', { name: 'Decline' }));
    await waitFor(() => {
      expect(dispatchService.declineRiderOffer).toHaveBeenCalledWith('rider-1', 'off-2');
    });
  });

  it('disables Accept and Decline when offer countdown has expired', async () => {
    vi.mocked(dispatchService.fetchRiderOffers).mockResolvedValue({
      offers: [
        {
          offer_id: 'off-exp',
          order_id: 'ord-exp',
          order_number: 'TL-8003',
          restaurant_name: 'Late Grill',
          distance_meters: 2200,
          status: 'PENDING',
          created_at: new Date(Date.now() - 40_000).toISOString(),
          expires_at: new Date(Date.now() - 2_000).toISOString(),
          remaining_seconds: 0,
        },
      ],
    });

    renderOffers();
    expect(await screen.findByText('Expired')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Accept' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Decline' })).toBeDisabled();
  });
});
