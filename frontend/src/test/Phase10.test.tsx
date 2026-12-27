import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { CustomerSupportPage } from '@/pages/customer/CustomerSupportPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as supportService from '@/services/support.service';
import * as customerService from '@/services/customer.service';

vi.mock('@/services/support.service', () => ({
  sendSupportChat: vi.fn(),
  fetchSupportConversations: vi.fn(),
  fetchSupportConversation: vi.fn(),
  postSupportFollowUp: vi.fn(),
}));

vi.mock('@/services/customer.service', () => ({
  fetchMyOrders: vi.fn(),
}));

function renderSupport() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <CustomerSupportPage />
      <ToastContainer />
    </QueryClientProvider>,
  );
}

describe('Phase 10 AI Customer Support UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(customerService.fetchMyOrders).mockResolvedValue({
      content: [
        {
          id: 'ord-1',
          orderNumber: 'TL-1001',
          restaurantId: 'rest-1',
          restaurantName: 'Support Kitchen',
          status: 'PLACED',
          paymentStatus: 'SUCCEEDED',
          total: 250,
          itemCount: 1,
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
    vi.mocked(supportService.fetchSupportConversations).mockResolvedValue([]);
  });

  it('submits suggested question with selected order context and displays grounded reply', async () => {
    vi.mocked(supportService.sendSupportChat).mockResolvedValue({
      conversationId: 'conv-1',
      messageId: 'msg-2',
      message: 'Order TL-1001 (Support Kitchen) is currently PLACED.',
      intent: 'ORDER_LOCATION',
      orderId: 'ord-1',
      orderNumber: 'TL-1001',
      requiresHumanSupport: false,
      usedFallback: false,
      provider: 'MOCK',
      timestamp: '2026-12-24T12:01:00Z',
    });
    vi.mocked(supportService.fetchSupportConversation).mockResolvedValue({
      id: 'conv-1',
      orderId: 'ord-1',
      title: 'Where is my order?',
      lastIntent: 'ORDER_LOCATION',
      requiresHumanSupport: false,
      createdAt: '2026-12-24T12:01:00Z',
      updatedAt: '2026-12-24T12:01:00Z',
      messages: [
        {
          id: 'msg-1',
          role: 'CUSTOMER',
          content: 'Where is my order?',
          intent: 'ORDER_LOCATION',
          orderId: 'ord-1',
          requiresHumanSupport: false,
          createdAt: '2026-12-24T12:01:00Z',
        },
        {
          id: 'msg-2',
          role: 'ASSISTANT',
          content: 'Order TL-1001 (Support Kitchen) is currently PLACED.',
          intent: 'ORDER_LOCATION',
          orderId: 'ord-1',
          requiresHumanSupport: false,
          createdAt: '2026-12-24T12:01:00Z',
        },
      ],
    });

    const user = userEvent.setup();
    renderSupport();

    await screen.findByRole('option', { name: /TL-1001/i });
    await user.selectOptions(screen.getByLabelText(/Select order context/i), 'ord-1');
    await user.click(screen.getByRole('button', { name: 'Where is my order?' }));

    await waitFor(() => {
      expect(supportService.sendSupportChat).toHaveBeenCalledWith({
        message: 'Where is my order?',
        orderId: 'ord-1',
      });
    });
    expect(await screen.findByText(/currently PLACED/i)).toBeInTheDocument();
  });

  it('shows error toast when chat request fails', async () => {
    vi.mocked(supportService.sendSupportChat).mockRejectedValue({
      message: 'Support rate limit exceeded',
    });

    const user = userEvent.setup();
    renderSupport();

    await user.type(await screen.findByPlaceholderText(/Ask about your order/i), 'Hello?');
    await user.click(screen.getByRole('button', { name: 'Send' }));

    expect(await screen.findByText('Support rate limit exceeded')).toBeInTheDocument();
  });
});
