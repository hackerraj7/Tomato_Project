import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PaymentPanel } from '@/components/customer/PaymentPanel';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as paymentService from '@/services/payment.service';
import type { OrderPaymentSummaryDto } from '@/types/payment';

vi.mock('@/services/payment.service', () => ({
  fetchOrderPayments: vi.fn(),
  createPaymentIntent: vi.fn(),
  simulateMockPaymentOutcome: vi.fn(),
}));

const pendingSummary: OrderPaymentSummaryDto = {
  orderId: 'ord-1',
  orderNumber: 'TL-1001',
  orderPaymentStatus: 'PENDING',
  orderTotal: 460,
  currency: 'INR',
  eligibleForRestaurantAcceptance: false,
  latestPayment: null,
  transactions: [],
};

const processingSummary: OrderPaymentSummaryDto = {
  ...pendingSummary,
  latestPayment: {
    id: 'pay-1',
    orderId: 'ord-1',
    provider: 'MOCK',
    providerPaymentId: 'mock_pi_12345',
    paymentMethod: 'UPI',
    amount: 460,
    currency: 'INR',
    status: 'PENDING',
    failureReason: null,
    paidAt: null,
    createdAt: '2026-12-24T12:00:00Z',
    updatedAt: '2026-12-24T12:00:00Z',
  },
  transactions: [
    {
      id: 'pay-1',
      orderId: 'ord-1',
      provider: 'MOCK',
      providerPaymentId: 'mock_pi_12345',
      paymentMethod: 'UPI',
      amount: 460,
      currency: 'INR',
      status: 'PENDING',
      failureReason: null,
      paidAt: null,
      createdAt: '2026-12-24T12:00:00Z',
      updatedAt: '2026-12-24T12:00:00Z',
    },
  ],
};

function renderPanel() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <PaymentPanel orderId="ord-1" />
      <ToastContainer />
    </QueryClientProvider>,
  );
}

describe('Phase 5 Payment Integration UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('selects payment method and initiates payment intent', async () => {
    vi.mocked(paymentService.fetchOrderPayments).mockResolvedValue(pendingSummary);
    vi.mocked(paymentService.createPaymentIntent).mockResolvedValue(processingSummary.latestPayment!);

    const user = userEvent.setup();
    renderPanel();

    expect(await screen.findByText('Select payment method')).toBeInTheDocument();
    await user.click(screen.getByLabelText(/Debit \/ Credit Card/i));
    await user.click(screen.getByRole('button', { name: /Pay ₹460.00/i }));

    await waitFor(() => {
      expect(paymentService.createPaymentIntent).toHaveBeenCalledWith(
        'ord-1',
        'CARD',
        expect.any(String),
      );
    });
  });

  it('shows processing controls and simulates signed webhook success', async () => {
    vi.mocked(paymentService.fetchOrderPayments)
      .mockResolvedValueOnce(processingSummary)
      .mockResolvedValueOnce({
        ...processingSummary,
        orderPaymentStatus: 'SUCCEEDED',
        eligibleForRestaurantAcceptance: true,
        latestPayment: { ...processingSummary.latestPayment!, status: 'SUCCEEDED' },
        transactions: [{ ...processingSummary.transactions[0]!, status: 'SUCCEEDED' }],
      });
    vi.mocked(paymentService.simulateMockPaymentOutcome).mockResolvedValue({
      duplicate: false,
      eventId: 'evt_mock_1',
      eventType: 'payment.succeeded',
      orderId: 'ord-1',
      status: 'SUCCEEDED',
    });

    const user = userEvent.setup();
    renderPanel();

    expect(await screen.findByText(/Payment processing/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Simulate Payment Success' }));

    await waitFor(() => {
      expect(paymentService.simulateMockPaymentOutcome).toHaveBeenCalledWith('ord-1', true);
    });
    expect(await screen.findByText('Payment confirmed')).toBeInTheDocument();
  });

  it('shows failure alert and allows retry payment', async () => {
    vi.mocked(paymentService.fetchOrderPayments).mockResolvedValue({
      ...processingSummary,
      orderPaymentStatus: 'FAILED',
      latestPayment: {
        ...processingSummary.latestPayment!,
        status: 'FAILED',
        failureReason: 'Insufficient balance',
      },
      transactions: [{ ...processingSummary.transactions[0]!, status: 'FAILED' }],
    });
    vi.mocked(paymentService.createPaymentIntent).mockResolvedValue(processingSummary.latestPayment!);

    const user = userEvent.setup();
    renderPanel();

    expect(await screen.findByText('Insufficient balance')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Retry payment' }));

    await waitFor(() => {
      expect(paymentService.createPaymentIntent).toHaveBeenCalledWith(
        'ord-1',
        'UPI',
        expect.any(String),
      );
    });
  });
});
