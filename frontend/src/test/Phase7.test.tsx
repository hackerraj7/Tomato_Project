import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RiderHomePage } from '@/pages/rider/RiderHomePage';
import { RiderProfilePage } from '@/pages/rider/RiderProfilePage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as riderService from '@/services/rider.service';
import type { RiderDto } from '@/types/rider';

vi.mock('@/services/rider.service', () => ({
  fetchMyRiderProfile: vi.fn(),
  createMyRiderProfile: vi.fn(),
  updateMyRiderProfile: vi.fn(),
  updateMyRiderAvailability: vi.fn(),
  fetchMyRiderOrders: vi.fn(),
  sendRiderLocation: vi.fn(),
}));

const baseRider: RiderDto = {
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
};

function renderPage(ui: React.ReactElement, path: string, route: string) {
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

describe('Phase 7 Rider Management & GPS UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(riderService.fetchMyRiderOrders).mockResolvedValue({
      content: [],
      page: 0,
      size: 10,
      totalElements: 0,
      totalPages: 0,
      first: true,
      last: true,
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('creates a rider profile from RiderProfilePage', async () => {
    vi.mocked(riderService.fetchMyRiderProfile).mockRejectedValue({
      status: 404,
      message: 'Not found',
    });
    vi.mocked(riderService.createMyRiderProfile).mockResolvedValue(baseRider);

    const user = userEvent.setup();
    renderPage(<RiderProfilePage />, '/rider/profile', '/rider/profile');

    expect(await screen.findByText('Complete Rider Profile')).toBeInTheDocument();
    await user.type(screen.getByLabelText(/Vehicle registration number/i), 'TS09AB1234');
    await user.click(screen.getByRole('button', { name: 'Create rider profile' }));

    await waitFor(() => {
      expect(riderService.createMyRiderProfile).toHaveBeenCalledWith({
        vehicleType: 'MOTORCYCLE',
        vehicleRegistrationNumber: 'TS09AB1234',
        maxOrderCapacity: 2,
      });
    });
  });

  it('blocks going online when location permission is denied', async () => {
    vi.mocked(riderService.fetchMyRiderProfile).mockResolvedValue(baseRider);
    vi.stubGlobal('navigator', {
      geolocation: {
        getCurrentPosition: (_ok: unknown, err: (e: { code: number }) => void) => err({ code: 1 }),
      },
    });

    const user = userEvent.setup();
    renderPage(<RiderHomePage />, '/rider', '/rider');

    await user.click(await screen.findByRole('button', { name: /Go Online/i }));
    expect(await screen.findByText(/Location permission denied/i)).toBeInTheDocument();
    expect(riderService.updateMyRiderAvailability).not.toHaveBeenCalled();
  });

  it('goes online with GPS fix and sends periodic location updates', async () => {
    vi.mocked(riderService.fetchMyRiderProfile).mockResolvedValue({
      ...baseRider,
      availabilityStatus: 'AVAILABLE',
      effectiveAvailabilityStatus: 'AVAILABLE',
      currentLatitude: 17.385,
      currentLongitude: 78.4867,
      locationFresh: true,
      dispatchEligible: true,
      lastSeenAt: new Date().toISOString(),
    });
    vi.mocked(riderService.sendRiderLocation).mockResolvedValue({
      riderId: 'rider-1',
      latitude: 17.386,
      longitude: 78.487,
      accuracyMeters: 10,
      speedMps: 4,
      headingDeg: 90,
      recordedAt: new Date().toISOString(),
      receivedAt: new Date().toISOString(),
      locationFresh: true,
      dispatchEligible: true,
    });
    vi.stubGlobal('navigator', {
      geolocation: {
        getCurrentPosition: (ok: (p: unknown) => void) =>
          ok({
            coords: {
              latitude: 17.386,
              longitude: 78.487,
              accuracy: 10,
              speed: 4,
              heading: 90,
            },
            timestamp: Date.now(),
          }),
      },
    });

    renderPage(<RiderHomePage />, '/rider', '/rider');
    await waitFor(() => {
      expect(riderService.sendRiderLocation).toHaveBeenCalledWith(
        'rider-1',
        expect.objectContaining({ latitude: 17.386, longitude: 78.487 }),
      );
    });
    expect(await screen.findByText('Synced')).toBeInTheDocument();
  });

  it('displays network failure status when GPS upload fails', async () => {
    vi.mocked(riderService.fetchMyRiderProfile).mockResolvedValue({
      ...baseRider,
      availabilityStatus: 'AVAILABLE',
      effectiveAvailabilityStatus: 'AVAILABLE',
    });
    vi.mocked(riderService.sendRiderLocation).mockRejectedValue({
      message: 'Network error uploading GPS',
    });
    vi.stubGlobal('navigator', {
      geolocation: {
        getCurrentPosition: (ok: (p: unknown) => void) =>
          ok({
            coords: { latitude: 17.386, longitude: 78.487, accuracy: 10, speed: 0, heading: 0 },
            timestamp: Date.now(),
          }),
      },
    });

    renderPage(<RiderHomePage />, '/rider', '/rider');
    expect(await screen.findByText('Network error uploading GPS')).toBeInTheDocument();
    expect(screen.getByText('Sync error')).toBeInTheDocument();
  });

  it('disables shift toggle for suspended riders', async () => {
    vi.mocked(riderService.fetchMyRiderProfile).mockResolvedValue({
      ...baseRider,
      availabilityStatus: 'SUSPENDED',
      effectiveAvailabilityStatus: 'SUSPENDED',
    });

    renderPage(<RiderHomePage />, '/rider', '/rider');
    expect(await screen.findByText('Account Suspended')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Go Online/i })).toBeDisabled();
  });
});
