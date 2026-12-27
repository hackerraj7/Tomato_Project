import { createBrowserRouter } from 'react-router-dom';
import { ProtectedRoute } from '@/components/auth/ProtectedRoute';
import { PublicOnlyRoute } from '@/components/auth/PublicOnlyRoute';
import { CustomerLayout } from '@/layouts/customer/CustomerLayout';
import { RestaurantLayout } from '@/layouts/restaurant/RestaurantLayout';
import { RiderLayout } from '@/layouts/rider/RiderLayout';
import { AdminLayout } from '@/layouts/admin/AdminLayout';
import { CustomerHomePage } from '@/pages/customer/CustomerHomePage';
import { CustomerDiscoveryPage } from '@/pages/customer/CustomerDiscoveryPage';
import { RestaurantDetailPage } from '@/pages/customer/RestaurantDetailPage';
import { CustomerCartPage } from '@/pages/customer/CustomerCartPage';
import { CustomerAddressesPage } from '@/pages/customer/CustomerAddressesPage';
import { CustomerCheckoutPage } from '@/pages/customer/CustomerCheckoutPage';
import { CustomerOrdersPage } from '@/pages/customer/CustomerOrdersPage';
import { CustomerOrderDetailPage } from '@/pages/customer/CustomerOrderDetailPage';
import { CustomerOrderTrackingPage } from '@/pages/customer/CustomerOrderTrackingPage';
import { CustomerSupportPage } from '@/pages/customer/CustomerSupportPage';
import { CustomerDashboardPage } from '@/pages/customer/CustomerDashboardPage';
import { RestaurantDashboardPage } from '@/pages/restaurant/RestaurantDashboardPage';
import { RestaurantProfilePage } from '@/pages/restaurant/RestaurantProfilePage';
import { RestaurantOrdersPage } from '@/pages/restaurant/RestaurantOrdersPage';
import { RestaurantMenuPage } from '@/pages/restaurant/RestaurantMenuPage';
import { MenuItemFormPage } from '@/pages/restaurant/MenuItemFormPage';
import { RestaurantCategoriesPage } from '@/pages/restaurant/RestaurantCategoriesPage';
import { RestaurantHoursPage } from '@/pages/restaurant/RestaurantHoursPage';
import { RiderHomePage } from '@/pages/rider/RiderHomePage';
import { RiderOffersPage } from '@/pages/rider/RiderOffersPage';
import { RiderActiveDeliveryPage } from '@/pages/rider/RiderActiveDeliveryPage';
import { RiderProfilePage } from '@/pages/rider/RiderProfilePage';
import { AdminOverviewPage } from '@/pages/admin/AdminOverviewPage';
import { AdminOrdersPage } from '@/pages/admin/AdminOrdersPage';
import { AdminRidersPage } from '@/pages/admin/AdminRidersPage';
import { AdminRestaurantsPage } from '@/pages/admin/AdminRestaurantsPage';
import { AdminRestaurantDetailPage } from '@/pages/admin/AdminRestaurantDetailPage';
import { AdminCustomersPage } from '@/pages/admin/AdminCustomersPage';
import { AdminPaymentsPage } from '@/pages/admin/AdminPaymentsPage';
import { AdminSupportPage } from '@/pages/admin/AdminSupportPage';
import { AdminAuditLogsPage } from '@/pages/admin/AdminAuditLogsPage';
import { LoginPage } from '@/pages/auth/LoginPage';
import { RegisterCustomerPage } from '@/pages/auth/RegisterCustomerPage';
import { RegisterRestaurantPage } from '@/pages/auth/RegisterRestaurantPage';
import { RegisterRiderPage } from '@/pages/auth/RegisterRiderPage';
import { ForgotPasswordPage } from '@/pages/auth/ForgotPasswordPage';
import { ResetPasswordPage } from '@/pages/auth/ResetPasswordPage';
import { ForbiddenPage } from '@/pages/auth/ForbiddenPage';
import { NotFoundPage } from '@/pages/NotFoundPage';

export const router = createBrowserRouter([
  // Public discovery storefront
  {
    path: '/',
    element: <CustomerLayout />,
    children: [{ index: true, element: <CustomerHomePage /> }],
  },

  // Authentication pages (no public admin registration)
  {
    path: '/login',
    element: (
      <PublicOnlyRoute>
        <LoginPage />
      </PublicOnlyRoute>
    ),
  },
  {
    path: '/register/customer',
    element: (
      <PublicOnlyRoute>
        <RegisterCustomerPage />
      </PublicOnlyRoute>
    ),
  },
  {
    path: '/register/restaurant',
    element: (
      <PublicOnlyRoute>
        <RegisterRestaurantPage />
      </PublicOnlyRoute>
    ),
  },
  {
    path: '/register/rider',
    element: (
      <PublicOnlyRoute>
        <RegisterRiderPage />
      </PublicOnlyRoute>
    ),
  },
  {
    path: '/forgot-password',
    element: <ForgotPasswordPage />,
  },
  {
    path: '/reset-password',
    element: <ResetPasswordPage />,
  },
  {
    path: '/403',
    element: <ForbiddenPage />,
  },

  // Protected role-based routes
  {
    path: '/customer',
    element: (
      <ProtectedRoute allowedRoles={['CUSTOMER']}>
        <CustomerLayout />
      </ProtectedRoute>
    ),
    children: [
      { index: true, element: <CustomerDiscoveryPage /> },
      { path: 'restaurants/:restaurantId', element: <RestaurantDetailPage /> },
      { path: 'cart', element: <CustomerCartPage /> },
      { path: 'addresses', element: <CustomerAddressesPage /> },
      { path: 'checkout', element: <CustomerCheckoutPage /> },
      { path: 'orders', element: <CustomerOrdersPage /> },
      { path: 'orders/:id', element: <CustomerOrderDetailPage /> },
      { path: 'orders/:id/track', element: <CustomerOrderTrackingPage /> },
      { path: 'support', element: <CustomerSupportPage /> },
      { path: 'profile', element: <CustomerDashboardPage /> },
    ],
  },
  {
    path: '/restaurant',
    element: (
      <ProtectedRoute allowedRoles={['RESTAURANT']}>
        <RestaurantLayout />
      </ProtectedRoute>
    ),
    children: [
      { index: true, element: <RestaurantDashboardPage /> },
      { path: 'profile', element: <RestaurantProfilePage /> },
      { path: 'orders', element: <RestaurantOrdersPage /> },
      { path: 'menu', element: <RestaurantMenuPage /> },
      { path: 'menu/new', element: <MenuItemFormPage /> },
      { path: 'menu/:id/edit', element: <MenuItemFormPage /> },
      { path: 'categories', element: <RestaurantCategoriesPage /> },
      { path: 'hours', element: <RestaurantHoursPage /> },
    ],
  },
  {
    path: '/rider',
    element: (
      <ProtectedRoute allowedRoles={['RIDER']}>
        <RiderLayout />
      </ProtectedRoute>
    ),
    children: [
      { index: true, element: <RiderHomePage /> },
      { path: 'offers', element: <RiderOffersPage /> },
      { path: 'active', element: <RiderActiveDeliveryPage /> },
      { path: 'profile', element: <RiderProfilePage /> },
    ],
  },
  {
    path: '/admin',
    element: (
      <ProtectedRoute allowedRoles={['ADMIN']}>
        <AdminLayout />
      </ProtectedRoute>
    ),
    children: [
      { index: true, element: <AdminOverviewPage /> },
      { path: 'orders', element: <AdminOrdersPage /> },
      { path: 'payments', element: <AdminPaymentsPage /> },
      { path: 'riders', element: <AdminRidersPage /> },
      { path: 'restaurants', element: <AdminRestaurantsPage /> },
      { path: 'restaurants/:id', element: <AdminRestaurantDetailPage /> },
      { path: 'customers', element: <AdminCustomersPage /> },
      { path: 'support', element: <AdminSupportPage /> },
      { path: 'audit-logs', element: <AdminAuditLogsPage /> },
    ],
  },
  {
    path: '*',
    element: <NotFoundPage />,
  },
]);
