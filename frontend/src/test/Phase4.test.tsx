import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { CustomerDiscoveryPage } from '@/pages/customer/CustomerDiscoveryPage';
import { RestaurantDetailPage } from '@/pages/customer/RestaurantDetailPage';
import { CustomerCartPage } from '@/pages/customer/CustomerCartPage';
import { CustomerAddressesPage } from '@/pages/customer/CustomerAddressesPage';
import { CustomerCheckoutPage } from '@/pages/customer/CustomerCheckoutPage';
import { CustomerOrdersPage } from '@/pages/customer/CustomerOrdersPage';
import { CustomerOrderDetailPage } from '@/pages/customer/CustomerOrderDetailPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import { useAuthStore } from '@/stores/auth.store';
import * as customerService from '@/services/customer.service';
import type { CartDto, CustomerAddressDto, OrderDto } from '@/types/customer';
import type { PublicMenuResponse, PublicRestaurantDto } from '@/types/restaurant';

vi.mock('@/services/payment.service', () => ({
  fetchOrderPayments: vi.fn().mockResolvedValue({
    orderId: 'ord-1',
    orderNumber: 'TL-ABC12345',
    orderPaymentStatus: 'PENDING',
    orderTotal: 460,
    currency: 'INR',
    eligibleForRestaurantAcceptance: false,
    latestPayment: null,
    transactions: [],
  }),
  createPaymentIntent: vi.fn(),
  simulateMockPaymentOutcome: vi.fn(),
}));

vi.mock('@/services/customer.service', () => ({
  fetchDiscoverRestaurants: vi.fn(),
  fetchPublicRestaurantDetail: vi.fn(),
  fetchPublicRestaurantHours: vi.fn(),
  fetchPublicMenuById: vi.fn(),
  fetchMyCart: vi.fn(),
  addCartItem: vi.fn(),
  updateCartItemQty: vi.fn(),
  removeCartItem: vi.fn(),
  clearMyCart: vi.fn(),
  fetchMyAddresses: vi.fn(),
  createAddress: vi.fn(),
  updateAddress: vi.fn(),
  setDefaultAddress: vi.fn(),
  deleteAddress: vi.fn(),
  createOrder: vi.fn(),
  fetchMyOrders: vi.fn(),
  fetchMyOrderDetail: vi.fn(),
  fetchMyOrderHistory: vi.fn(),
  cancelMyOrder: vi.fn(),
}));

const samplePublicRest: PublicRestaurantDto = {
  id: 'rest-1',
  restaurantName: 'Biryani Palace',
  slug: 'biryani-palace',
  description: 'Clay-pot biryanis',
  addressLine: '10 Jubilee Rd',
  city: 'Hyderabad',
  state: 'Telangana',
  latitude: null,
  longitude: null,
  cuisineTypes: ['Biryani', 'North Indian'],
  averagePreparationMinutes: 25,
  minimumOrderAmount: 100,
  restaurantImageUrl: null,
  bannerImageUrl: null,
  isOpen: true,
};

const sampleMenu: PublicMenuResponse = {
  restaurantId: 'rest-1',
  restaurantName: 'Biryani Palace',
  isOpen: true,
  categories: [
    {
      categoryId: 'cat-1',
      categoryName: 'Biryani',
      description: 'Slow-cooked',
      displayOrder: 0,
      items: [
        {
          id: 'item-1',
          categoryId: 'cat-1',
          categoryName: 'Biryani',
          itemName: 'Paneer Biryani',
          slug: 'paneer-biryani',
          description: 'Aromatic rice with paneer',
          price: 250,
          discountedPrice: 200,
          imageUrl: null,
          foodType: 'VEG',
          preparationTimeMinutes: 20,
          isAvailable: true,
          isFeatured: true,
          isActive: true,
          displayOrder: 0,
          createdAt: '2026-12-24T00:00:00Z',
          updatedAt: '2026-12-24T00:00:00Z',
        },
        {
          id: 'item-2',
          categoryId: 'cat-1',
          categoryName: 'Biryani',
          itemName: 'Sold Out Handi',
          slug: 'sold-out',
          description: 'Out of stock',
          price: 300,
          discountedPrice: null,
          imageUrl: null,
          foodType: 'VEG',
          preparationTimeMinutes: 25,
          isAvailable: false,
          isFeatured: false,
          isActive: true,
          displayOrder: 1,
          createdAt: '2026-12-24T00:00:00Z',
          updatedAt: '2026-12-24T00:00:00Z',
        },
      ],
    },
  ],
};

const sampleCart: CartDto = {
  cartId: 'cart-1',
  restaurantId: 'rest-1',
  restaurantName: 'Biryani Palace',
  restaurantOpen: true,
  restaurantOrderable: true,
  minimumOrderAmount: 100,
  totalItems: 2,
  subtotal: 400,
  deliveryFee: 40,
  taxAmount: 20,
  discountAmount: 0,
  estimatedTotal: 460,
  hasUnavailableItems: false,
  items: [
    {
      id: 'ci-1',
      menuItemId: 'item-1',
      itemName: 'Paneer Biryani',
      imageUrl: null,
      foodType: 'VEG',
      originalPrice: 250,
      unitPrice: 200,
      quantity: 2,
      subtotal: 400,
      isAvailable: true,
      isActive: true,
    },
  ],
};

const sampleAddress: CustomerAddressDto = {
  id: 'addr-1',
  addressLabel: 'HOME',
  recipientName: 'Priya Sharma',
  phoneNumber: '+919876543210',
  addressLine: '12 Jubilee Hills',
  landmark: 'Near Park',
  city: 'Hyderabad',
  state: 'Telangana',
  postalCode: '500033',
  country: 'India',
  latitude: null,
  longitude: null,
  deliveryInstructions: 'Ring bell',
  isDefault: true,
  createdAt: '2026-12-24T00:00:00Z',
  updatedAt: '2026-12-24T00:00:00Z',
};

const sampleOrder: OrderDto = {
  id: 'ord-1',
  orderNumber: 'TL-ABC12345',
  restaurantId: 'rest-1',
  restaurantName: 'Biryani Palace',
  deliveryAddressId: 'addr-1',
  deliveryRecipientName: 'Priya Sharma',
  deliveryPhone: '+919876543210',
  deliveryAddressLine: '12 Jubilee Hills, Near Park, Hyderabad, Telangana 500033, India',
  deliveryInstructions: 'Ring bell',
  status: 'PLACED',
  paymentStatus: 'PENDING',
  subtotal: 400,
  deliveryFee: 40,
  taxAmount: 20,
  discountAmount: 0,
  total: 460,
  specialInstructions: 'Less spicy',
  items: [
    {
      id: 'oi-1',
      menuItemId: 'item-1',
      itemName: 'Paneer Biryani',
      itemImageUrl: null,
      unitPrice: 200,
      quantity: 2,
      subtotal: 400,
    },
  ],
  createdAt: '2026-12-24T12:00:00Z',
  updatedAt: '2026-12-24T12:00:00Z',
};

function renderAt(path: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/customer" element={<CustomerDiscoveryPage />} />
          <Route path="/customer/restaurants/:restaurantId" element={<RestaurantDetailPage />} />
          <Route path="/customer/cart" element={<CustomerCartPage />} />
          <Route path="/customer/addresses" element={<CustomerAddressesPage />} />
          <Route path="/customer/checkout" element={<CustomerCheckoutPage />} />
          <Route path="/customer/orders" element={<CustomerOrdersPage />} />
          <Route path="/customer/orders/:id" element={<CustomerOrderDetailPage />} />
        </Routes>
        <ToastContainer />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Phase 4 Customer Ordering Application', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    useAuthStore.setState({
      accessToken: 'jwt-cust',
      isInitialized: true,
      user: {
        id: 'cust-1',
        fullName: 'Priya Sharma',
        email: 'priya@example.com',
        role: 'CUSTOMER',
        accountStatus: 'ACTIVE',
        emailVerified: false,
      },
    });
    vi.mocked(customerService.fetchDiscoverRestaurants).mockResolvedValue({
      content: [samplePublicRest],
      page: 0,
      size: 12,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(customerService.fetchPublicRestaurantDetail).mockResolvedValue(samplePublicRest);
    vi.mocked(customerService.fetchPublicRestaurantHours).mockResolvedValue([]);
    vi.mocked(customerService.fetchPublicMenuById).mockResolvedValue(sampleMenu);
    vi.mocked(customerService.fetchMyCart).mockResolvedValue(sampleCart);
    vi.mocked(customerService.fetchMyAddresses).mockResolvedValue([sampleAddress]);
    vi.mocked(customerService.fetchMyOrders).mockResolvedValue({
      content: [
        {
          id: 'ord-1',
          orderNumber: 'TL-ABC12345',
          restaurantId: 'rest-1',
          restaurantName: 'Biryani Palace',
          status: 'PLACED',
          paymentStatus: 'PENDING',
          total: 460,
          itemCount: 2,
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
    vi.mocked(customerService.fetchMyOrderDetail).mockResolvedValue(sampleOrder);
    vi.mocked(customerService.fetchMyOrderHistory).mockResolvedValue([
      {
        id: 'hist-1',
        orderId: 'ord-1',
        previousStatus: null,
        newStatus: 'PLACED',
        changedByUserId: 'cust-1',
        actorRole: 'CUSTOMER',
        reason: 'Order placed',
        createdAt: '2026-12-24T12:00:00Z',
      },
    ]);
  });

  it('discovers approved restaurants and searches by query', async () => {
    const user = userEvent.setup();
    renderAt('/customer');
    expect(await screen.findByText('Biryani Palace')).toBeInTheDocument();

    await user.type(screen.getByPlaceholderText(/Search restaurant name/i), 'Biryani');
    await waitFor(() => {
      expect(customerService.fetchDiscoverRestaurants).toHaveBeenCalledWith(
        expect.objectContaining({ search: 'Biryani' }),
      );
    });
  });

  it('renders menu, blocks unavailable items, handles cart conflict replacement', async () => {
    vi.mocked(customerService.addCartItem)
      .mockRejectedValueOnce({
        status: 409,
        code: 'CART_RESTAURANT_CONFLICT',
        message: 'Replace cart?',
      })
      .mockResolvedValueOnce(sampleCart);

    const user = userEvent.setup();
    renderAt('/customer/restaurants/rest-1');

    expect(await screen.findByText('Paneer Biryani')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Unavailable' })).toBeDisabled();

    await user.click(screen.getByRole('button', { name: 'Add' }));
    expect(await screen.findByText('Replace items in cart?')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Replace cart' }));
    await waitFor(() => {
      expect(customerService.addCartItem).toHaveBeenLastCalledWith({
        menuItemId: 'item-1',
        quantity: 1,
        replaceCart: true,
      });
    });
  });

  it('updates cart quantities and opens clear cart confirmation', async () => {
    vi.mocked(customerService.updateCartItemQty).mockResolvedValue({
      ...sampleCart,
      items: [{ ...sampleCart.items[0]!, quantity: 3, subtotal: 600 }],
    });

    const user = userEvent.setup();
    renderAt('/customer/cart');

    expect(await screen.findByText('₹460.00')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Increase quantity for Paneer Biryani' }));
    await waitFor(() => {
      expect(customerService.updateCartItemQty).toHaveBeenCalledWith('ci-1', 3);
    });

    await user.click(screen.getByRole('button', { name: 'Clear cart' }));
    expect(await screen.findByText('Clear your cart?')).toBeInTheDocument();
  });

  it('places an order with an Idempotency-Key and shows PENDING confirmation', async () => {
    vi.mocked(customerService.createOrder).mockResolvedValue(sampleOrder);
    const user = userEvent.setup();
    renderAt('/customer/checkout');

    expect(await screen.findByText(/Payment status: PENDING/i)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Place order' }));

    await waitFor(() => {
      expect(customerService.createOrder).toHaveBeenCalledWith(
        expect.objectContaining({ deliveryAddressId: 'addr-1' }),
        expect.any(String),
      );
    });
    expect(await screen.findByText('Order TL-ABC12345')).toBeInTheDocument();
    expect(screen.getByText(/Payment: PENDING/i)).toBeInTheDocument();
  });

  it('renders paginated order history and saved addresses', async () => {
    const { unmount } = renderAt('/customer/orders');
    expect(await screen.findByText('TL-ABC12345')).toBeInTheDocument();
    unmount();

    renderAt('/customer/addresses');
    expect(await screen.findByText('12 Jubilee Hills', { exact: false })).toBeInTheDocument();
  });
});
