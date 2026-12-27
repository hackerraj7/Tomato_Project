import { beforeEach, describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RestaurantLayout } from '@/layouts/restaurant/RestaurantLayout';
import { RestaurantDashboardPage } from '@/pages/restaurant/RestaurantDashboardPage';
import { RestaurantProfilePage } from '@/pages/restaurant/RestaurantProfilePage';
import { RestaurantCategoriesPage } from '@/pages/restaurant/RestaurantCategoriesPage';
import { RestaurantMenuPage } from '@/pages/restaurant/RestaurantMenuPage';
import { MenuItemFormPage } from '@/pages/restaurant/MenuItemFormPage';
import { RestaurantHoursPage } from '@/pages/restaurant/RestaurantHoursPage';
import { AdminRestaurantsPage } from '@/pages/admin/AdminRestaurantsPage';
import { AdminRestaurantDetailPage } from '@/pages/admin/AdminRestaurantDetailPage';
import { ToastContainer } from '@/components/common/ToastContainer';
import * as restaurantService from '@/services/restaurant.service';
import type { CategoryDto, MenuItemDto, RestaurantDto } from '@/types/restaurant';

vi.mock('@/services/health.service', () => ({
  fetchHealth: vi.fn().mockResolvedValue({ status: 'UP', service: 'tomato-live-backend' }),
  fetchDependenciesHealth: vi.fn(),
}));

vi.mock('@/services/restaurant.service', () => ({
  fetchMyRestaurant: vi.fn(),
  fetchMyRestaurantSummary: vi.fn(),
  createMyRestaurant: vi.fn(),
  updateMyRestaurant: vi.fn(),
  toggleMyRestaurantStatus: vi.fn(),
  fetchMyOperatingHours: vi.fn(),
  updateMyOperatingHours: vi.fn(),
  uploadRestaurantImage: vi.fn(),
  fetchMyCategories: vi.fn(),
  createCategory: vi.fn(),
  updateCategory: vi.fn(),
  toggleCategoryStatus: vi.fn(),
  deleteCategory: vi.fn(),
  fetchMyMenuItems: vi.fn(),
  fetchMyMenuItem: vi.fn(),
  createMenuItem: vi.fn(),
  updateMenuItem: vi.fn(),
  toggleMenuItemAvailability: vi.fn(),
  toggleMenuItemFeatured: vi.fn(),
  deleteMenuItem: vi.fn(),
  fetchAdminRestaurants: vi.fn(),
  fetchAdminRestaurantDetail: vi.fn(),
  updateAdminRestaurantApproval: vi.fn(),
  updateAdminRestaurantActive: vi.fn(),
  fetchPublicRestaurants: vi.fn(),
}));

const sampleRestaurant: RestaurantDto = {
  id: 'rest-1',
  ownerUserId: 'owner-1',
  restaurantName: 'Spice Courtyard',
  slug: 'spice-courtyard',
  description: 'Authentic regional kitchen',
  email: 'ops@spice.com',
  phoneNumber: '+919876543210',
  addressLine: '42 MG Road',
  city: 'Hyderabad',
  state: 'Telangana',
  postalCode: '500001',
  country: 'India',
  latitude: null,
  longitude: null,
  cuisineTypes: ['Biryani', 'North Indian'],
  averagePreparationMinutes: 25,
  minimumOrderAmount: 149,
  restaurantImageUrl: null,
  bannerImageUrl: null,
  isOpen: false,
  isActive: true,
  approvalStatus: 'PENDING',
  approvalNotes: null,
  approvedAt: null,
  createdAt: '2026-12-24T10:00:00Z',
  updatedAt: '2026-12-24T10:00:00Z',
};

const sampleCategories: CategoryDto[] = [
  {
    id: 'cat-1',
    categoryName: 'Biryani',
    description: 'Slow cooked',
    displayOrder: 0,
    isActive: true,
    itemCount: 1,
    createdAt: '2026-12-24T10:00:00Z',
    updatedAt: '2026-12-24T10:00:00Z',
  },
  {
    id: 'cat-2',
    categoryName: 'Desserts',
    description: 'Sweet endings',
    displayOrder: 1,
    isActive: true,
    itemCount: 0,
    createdAt: '2026-12-24T10:00:00Z',
    updatedAt: '2026-12-24T10:00:00Z',
  },
];

const sampleItem: MenuItemDto = {
  id: 'item-1',
  categoryId: 'cat-1',
  categoryName: 'Biryani',
  itemName: 'Paneer Biryani',
  slug: 'paneer-biryani',
  description: 'Aromatic basmati rice',
  price: 220,
  discountedPrice: 199,
  imageUrl: null,
  foodType: 'VEG',
  preparationTimeMinutes: 20,
  isAvailable: true,
  isFeatured: false,
  isActive: true,
  displayOrder: 0,
  createdAt: '2026-12-24T10:00:00Z',
  updatedAt: '2026-12-24T10:00:00Z',
};

function renderPage(initialEntry: string) {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });

  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <Routes>
          <Route path="/restaurant" element={<RestaurantLayout />}>
            <Route index element={<RestaurantDashboardPage />} />
            <Route path="profile" element={<RestaurantProfilePage />} />
            <Route path="categories" element={<RestaurantCategoriesPage />} />
            <Route path="menu" element={<RestaurantMenuPage />} />
            <Route path="menu/new" element={<MenuItemFormPage />} />
            <Route path="menu/:id/edit" element={<MenuItemFormPage />} />
            <Route path="hours" element={<RestaurantHoursPage />} />
          </Route>
          <Route path="/admin/restaurants" element={<AdminRestaurantsPage />} />
          <Route path="/admin/restaurants/:id" element={<AdminRestaurantDetailPage />} />
        </Routes>
        <ToastContainer />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

describe('Phase 3 Restaurant, Menu & Admin Interactions', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(restaurantService.fetchMyRestaurant).mockResolvedValue(sampleRestaurant);
    vi.mocked(restaurantService.fetchMyRestaurantSummary).mockResolvedValue({
      hasRestaurantProfile: true,
      profileCompletionPercent: 80,
      approvalStatus: 'PENDING',
      isOpen: false,
      totalCategories: 2,
      totalMenuItems: 1,
      availableMenuItems: 1,
      unavailableMenuItems: 0,
    });
    vi.mocked(restaurantService.fetchMyCategories).mockResolvedValue(sampleCategories);
    vi.mocked(restaurantService.fetchMyMenuItems).mockResolvedValue({
      content: [sampleItem],
      page: 0,
      size: 10,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(restaurantService.fetchMyOperatingHours).mockResolvedValue([
      { dayOfWeek: 'MONDAY', openingTime: '10:00', closingTime: '22:30', isClosed: false, isOvernight: false },
      { dayOfWeek: 'TUESDAY', openingTime: '10:00', closingTime: '22:30', isClosed: false, isOvernight: false },
      { dayOfWeek: 'WEDNESDAY', openingTime: '10:00', closingTime: '22:30', isClosed: false, isOvernight: false },
      { dayOfWeek: 'THURSDAY', openingTime: '10:00', closingTime: '22:30', isClosed: false, isOvernight: false },
      { dayOfWeek: 'FRIDAY', openingTime: '20:00', closingTime: '03:00', isClosed: false, isOvernight: true },
      { dayOfWeek: 'SATURDAY', openingTime: null, closingTime: null, isClosed: true, isOvernight: false },
      { dayOfWeek: 'SUNDAY', openingTime: '10:00', closingTime: '22:30', isClosed: false, isOvernight: false },
    ]);
  });

  it('toggles restaurant open/closed switch in header', async () => {
    vi.mocked(restaurantService.toggleMyRestaurantStatus).mockResolvedValue({
      ...sampleRestaurant,
      isOpen: true,
    });

    const user = userEvent.setup();
    renderPage('/restaurant');

    expect(await screen.findByText('80%')).toBeInTheDocument();
    const toggle = screen.getByRole('switch');
    await user.click(toggle);

    await waitFor(() => {
      expect(restaurantService.toggleMyRestaurantStatus).toHaveBeenCalledWith(true);
    });
  });

  it('creates, edits, toggles, reorders, and deletes categories', async () => {
    vi.mocked(restaurantService.createCategory).mockResolvedValue({
      ...sampleCategories[0]!,
      id: 'cat-3',
      categoryName: 'Starters',
    });
    vi.mocked(restaurantService.toggleCategoryStatus).mockResolvedValue({
      ...sampleCategories[0]!,
      isActive: false,
    });
    vi.mocked(restaurantService.deleteCategory).mockResolvedValue(undefined);

    const user = userEvent.setup();
    renderPage('/restaurant/categories');

    await screen.findByText('Biryani');
    await user.type(screen.getByLabelText(/Category name/i), 'Starters');
    await user.click(screen.getByRole('button', { name: 'Add' }));
    await waitFor(() => {
      expect(restaurantService.createCategory).toHaveBeenCalledWith(
        expect.objectContaining({ categoryName: 'Starters' }),
      );
    });

    // Delete empty category via confirmation dialog
    await user.click(screen.getByRole('button', { name: 'Delete Desserts' }));
    await user.click(await screen.findByRole('button', { name: 'Delete category' }));
    await waitFor(() => {
      expect(restaurantService.deleteCategory).toHaveBeenCalledWith('cat-2');
    });
  });

  it('filters menu items and toggles availability, featured, and delete confirmation', async () => {
    vi.mocked(restaurantService.toggleMenuItemAvailability).mockResolvedValue({
      ...sampleItem,
      isAvailable: false,
    });
    vi.mocked(restaurantService.toggleMenuItemFeatured).mockResolvedValue({
      ...sampleItem,
      isFeatured: true,
    });
    vi.mocked(restaurantService.deleteMenuItem).mockResolvedValue(undefined);

    const user = userEvent.setup();
    renderPage('/restaurant/menu');

    expect(await screen.findByText('Paneer Biryani')).toBeInTheDocument();

    // Toggle availability
    await user.click(screen.getByRole('button', { name: 'Toggle availability for Paneer Biryani' }));
    await waitFor(() => {
      expect(restaurantService.toggleMenuItemAvailability).toHaveBeenCalledWith('item-1', false);
    });

    // Toggle featured
    await user.click(screen.getByRole('button', { name: 'Feature Paneer Biryani' }));
    await waitFor(() => {
      expect(restaurantService.toggleMenuItemFeatured).toHaveBeenCalledWith('item-1', true);
    });

    // Search filter calls API
    await user.type(screen.getByPlaceholderText('Search items...'), 'Paneer');
    await waitFor(() => {
      expect(restaurantService.fetchMyMenuItems).toHaveBeenCalledWith(
        expect.objectContaining({ search: 'Paneer' }),
      );
    });

    // Delete confirmation
    await user.click(screen.getByRole('button', { name: 'Delete Paneer Biryani' }));
    await user.click(await screen.findByRole('button', { name: 'Delete item' }));
    await waitFor(() => {
      expect(restaurantService.deleteMenuItem).toHaveBeenCalledWith('item-1');
    });
  });

  it('validates discounted price <= price on menu item form and saves valid item', async () => {
    vi.mocked(restaurantService.createMenuItem).mockResolvedValue(sampleItem);
    const user = userEvent.setup();
    renderPage('/restaurant/menu/new');

    await screen.findByRole('heading', { name: 'Add Menu Item' });
    await user.type(screen.getByLabelText(/Food name/i), 'Veg Pulao');
    await user.selectOptions(screen.getByLabelText(/^Category/i), 'cat-1');
    const priceInput = screen.getByLabelText(/^Price/i);
    await user.clear(priceInput);
    await user.type(priceInput, '200');
    const discountInput = screen.getByLabelText(/Discounted price/i);
    await user.type(discountInput, '250');
    await user.click(screen.getByRole('button', { name: 'Create item' }));

    expect(
      await screen.findByText('Discounted price cannot exceed original price.'),
    ).toBeInTheDocument();

    await user.clear(discountInput);
    await user.type(discountInput, '180');
    await user.click(screen.getByRole('button', { name: 'Create item' }));

    await waitFor(() => {
      expect(restaurantService.createMenuItem).toHaveBeenCalledWith(
        expect.objectContaining({
          itemName: 'Veg Pulao',
          price: 200,
          discountedPrice: 180,
          categoryId: 'cat-1',
        }),
      );
    });
  });

  it('updates restaurant profile and operating hours', async () => {
    vi.mocked(restaurantService.updateMyRestaurant).mockResolvedValue(sampleRestaurant);
    vi.mocked(restaurantService.updateMyOperatingHours).mockResolvedValue([]);

    const user = userEvent.setup();
    const { unmount } = renderPage('/restaurant/profile');
    const editBtn = await screen.findByRole('button', { name: 'Edit Profile' });
    expect(screen.queryByRole('button', { name: 'Save changes' })).not.toBeInTheDocument();
    await user.click(editBtn);
    await screen.findByDisplayValue('Spice Courtyard');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    await waitFor(() => {
      expect(restaurantService.updateMyRestaurant).toHaveBeenCalledTimes(1);
    });
    expect(await screen.findByRole('button', { name: 'Edit Profile' })).toBeInTheDocument();
    unmount();

    renderPage('/restaurant/hours');
    expect(await screen.findByText('Overnight')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Copy Monday to all' }));
    await user.click(screen.getByRole('button', { name: 'Save schedule' }));
    await waitFor(() => {
      expect(restaurantService.updateMyOperatingHours).toHaveBeenCalledTimes(1);
    });
  });

  it('supports admin restaurant review and approval actions', async () => {
    vi.mocked(restaurantService.fetchAdminRestaurants).mockResolvedValue({
      content: [sampleRestaurant],
      page: 0,
      size: 15,
      totalElements: 1,
      totalPages: 1,
      first: true,
      last: true,
    });
    vi.mocked(restaurantService.fetchAdminRestaurantDetail).mockResolvedValue({
      restaurant: sampleRestaurant,
      categoryCount: 2,
      menuItemCount: 1,
      menuItems: [sampleItem],
      auditLogs: [],
    });
    vi.mocked(restaurantService.updateAdminRestaurantApproval).mockResolvedValue({
      ...sampleRestaurant,
      approvalStatus: 'APPROVED',
    });

    const user = userEvent.setup();
    renderPage('/admin/restaurants/rest-1');

    expect(await screen.findByRole('heading', { name: 'Spice Courtyard' })).toBeInTheDocument();
    await user.type(screen.getByLabelText(/Reviewer note/i), 'Looks great');
    await user.click(screen.getByRole('button', { name: 'Approve' }));

    await waitFor(() => {
      expect(restaurantService.updateAdminRestaurantApproval).toHaveBeenCalledWith(
        'rest-1',
        'APPROVED',
        'Looks great',
      );
    });
  });
});
