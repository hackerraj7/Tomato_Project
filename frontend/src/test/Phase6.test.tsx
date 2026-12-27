import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RestaurantOrdersPage } from '@/pages/restaurant/RestaurantOrdersPage';
import { CustomerOrderDetailPage } from '@/pages/customer/CustomerOrderDetailPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as restOrderService from '@/services/restaurant-orders.service';
import * as customerService from '@/services/customer.service';
import type { OrderDto, OrderStatusHistoryDto } from '@/types/customer';

vi.mock('@/services/payment.service', () => ({
  fetchOrderPayments: vi.fn().mockResolvedValue({
    orderId: 'ord-1',
    orderNumber: 'TL-9001',
    orderPaymentStatus: 'SUCCEEDED',
    orderTotal: 320,
    currency: 'INR',
    eligibleForRestaurantAcceptance: true,
    latestPayment: null,
    transactions: [],
  }),
  createPaymentIntent: vi.fn(),
  simulateMockPaymentOutcome: vi.fn(),
}));

vi.mock('@/services/restaurant-orders.service', () => ({
  fetchRestaurantOrders: vi.fn(),
  fetchRestaurantOrderDetail: vi.fn(),
  fetchRestaurantOrderHistory: vi.fn(),
  acceptRestaurantOrder: vi.fn(),
  rejectRestaurantOrder: vi.fn(),
  updateRestaurantOrderStatus: vi.fn(),
}));

vi.mock('@/services/customer.service', () => ({
  fetchMyOrderDetail: vi.fn(),
  fetchMyOrderHistory: vi.fn(),
  cancelMyOrder: vi.fn(),
}));

const paidPlacedOrder: OrderDto = {
  id: 'ord-1',
  orderNumber: 'TL-9001',
  restaurantId: 'rest-1',
  restaurantName: 'Tandoor Express',
  deliveryAddressId: 'addr-1',
  deliveryRecipientName: 'Aarav Rao',
  deliveryPhone: '+919876543210',
  deliveryAddressLine: '10 MG Road, Hyderabad',
  deliveryInstructions: null,
  status: 'PLACED',
  paymentStatus: 'SUCCEEDED',
  subtotal: 280,
  deliveryFee: 26,
  taxAmount: 14,
  discountAmount: 0,
  total: 320,
  specialInstructions: 'Extra chutney',
  items: [
    {
      id: 'oi-1',
      menuItemId: 'mi-1',
      itemName: 'Paneer Tikka',
      itemImageUrl: null,
      unitPrice: 280,
      quantity: 1,
      subtotal: 280,
    },
  ],
  eligibleForAcceptance: true,
  canCancel: true,
  refundRequired: false,
  createdAt: '2026-12-24T12:00:00Z',
  updatedAt: '2026-12-24T12:00:00Z',
};

const placedHistory: OrderStatusHistoryDto[] = [
  {
    id: 'h-1',
    orderId: 'ord-1',
    previousStatus: null,
    newStatus: 'PLACED',
    changedByUserId: 'cust-1',
    actorRole: 'CUSTOMER',
    reason: 'Order placed',
    createdAt: '2026-12-24T12:00:00Z',
  },
];

function renderWithRouter(ui: React.ReactElement, initialPath: string, routePath: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path={routePath} element={ui} />
        </Routes>
        <ToastContainer />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Phase 6 Order Lifecycle UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('disables Accept for unpaid orders and allows accepting paid orders', async () => {
    const unpaid = { ...paidPlacedOrder, paymentStatus: 'PENDING' as const, eligibleForAcceptance: false };
    vi.mocked(restOrderService.fetchRestaurantOrders).mockResolvedValue({
      content: [
        {
          id: 'ord-1',
          orderNumber: 'TL-9001',
          restaurantId: 'rest-1',
          restaurantName: 'Tandoor Express',
          status: 'PLACED',
          paymentStatus: 'PENDING',
          total: 320,
          itemCount: 1,
          eligibleForAcceptance: false,
          createdAt: '2026-12-24T12:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(restOrderService.fetchRestaurantOrderDetail).mockResolvedValue(unpaid);
    vi.mocked(restOrderService.fetchRestaurantOrderHistory).mockResolvedValue(placedHistory);

    const { unmount } = renderWithRouter(<RestaurantOrdersPage />, '/restaurant/orders', '/restaurant/orders');
    expect(await screen.findByText(/Awaiting payment confirmation/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Accept order' })).toBeDisabled();
    unmount();

    // Paid order can be accepted
    vi.mocked(restOrderService.fetchRestaurantOrders).mockResolvedValue({
      content: [
        {
          id: 'ord-1',
          orderNumber: 'TL-9001',
          restaurantId: 'rest-1',
          restaurantName: 'Tandoor Express',
          status: 'PLACED',
          paymentStatus: 'SUCCEEDED',
          total: 320,
          itemCount: 1,
          eligibleForAcceptance: true,
          createdAt: '2026-12-24T12:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(restOrderService.fetchRestaurantOrderDetail).mockResolvedValue(paidPlacedOrder);
    vi.mocked(restOrderService.acceptRestaurantOrder).mockResolvedValue({
      ...paidPlacedOrder,
      status: 'ACCEPTED',
    });

    const user = userEvent.setup();
    renderWithRouter(<RestaurantOrdersPage />, '/restaurant/orders', '/restaurant/orders');
    const acceptBtn = await screen.findByRole('button', { name: 'Accept order' });
    expect(acceptBtn).not.toBeDisabled();
    await user.click(acceptBtn);
    await waitFor(() => {
      expect(restOrderService.acceptRestaurantOrder).toHaveBeenCalledWith('ord-1');
    });
  });

  it('requires a reason when rejecting an order and submits rejection', async () => {
    vi.mocked(restOrderService.fetchRestaurantOrders).mockResolvedValue({
      content: [
        {
          id: 'ord-1',
          orderNumber: 'TL-9001',
          restaurantId: 'rest-1',
          restaurantName: 'Tandoor Express',
          status: 'PLACED',
          paymentStatus: 'SUCCEEDED',
          total: 320,
          itemCount: 1,
          eligibleForAcceptance: true,
          createdAt: '2026-12-24T12:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(restOrderService.fetchRestaurantOrderDetail).mockResolvedValue(paidPlacedOrder);
    vi.mocked(restOrderService.fetchRestaurantOrderHistory).mockResolvedValue(placedHistory);
    vi.mocked(restOrderService.rejectRestaurantOrder).mockResolvedValue({
      ...paidPlacedOrder,
      status: 'CANCELLED',
      cancelledByRole: 'RESTAURANT',
      cancellationReason: 'Sold out',
      refundRequired: true,
    });

    const user = userEvent.setup();
    renderWithRouter(<RestaurantOrdersPage />, '/restaurant/orders', '/restaurant/orders');

    await user.click(await screen.findByRole('button', { name: 'Reject order' }));
    await user.click(screen.getByRole('button', { name: 'Confirm rejection' }));
    expect(await screen.findByText(/Please provide a clear reason/i)).toBeInTheDocument();

    await user.type(screen.getByLabelText(/Rejection reason/i), 'Sold out');
    await user.click(screen.getByRole('button', { name: 'Confirm rejection' }));

    await waitFor(() => {
      expect(restOrderService.rejectRestaurantOrder).toHaveBeenCalledWith('ord-1', 'Sold out');
    });
  });

  it('renders customer order timeline, cancels PLACED order, and shows refund-required notice', async () => {
    vi.mocked(customerService.fetchMyOrderDetail).mockResolvedValue(paidPlacedOrder);
    vi.mocked(customerService.fetchMyOrderHistory).mockResolvedValue(placedHistory);
    vi.mocked(customerService.cancelMyOrder).mockResolvedValue({
      ...paidPlacedOrder,
      status: 'CANCELLED',
      cancelledByRole: 'CUSTOMER',
      cancellationReason: 'Ordered wrong dish',
      cancelledAt: '2026-12-24T12:05:00Z',
      refundRequired: true,
    });

    const user = userEvent.setup();
    renderWithRouter(
      <CustomerOrderDetailPage />,
      '/customer/orders/ord-1',
      '/customer/orders/:id',
    );

    expect(await screen.findByText('Order Progress & Timeline')).toBeInTheDocument();
    expect(screen.getByText('Order placed')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Cancel order' }));
    await user.type(screen.getByLabelText(/Reason \(optional\)/i), 'Ordered wrong dish');
    await user.click(screen.getByRole('button', { name: 'Confirm cancellation' }));

    await waitFor(() => {
      expect(customerService.cancelMyOrder).toHaveBeenCalledWith('ord-1', 'Ordered wrong dish');
    });
    expect(await screen.findByText(/Refund required:/i)).toBeInTheDocument();
  });
});
