import { apiClient } from '@/lib/api-client';
import type { ApiResponse } from '@/types/api';
import type { PageResponse } from '@/types/restaurant';
import type { RiderDto, RiderVerificationStatus } from '@/types/rider';
import type {
  AdminCustomerSummaryDto,
  AdminOrderMonitorDto,
  AdminSupportSummaryDto,
  AuditLogDto,
  DashboardSummaryDto,
  DispatchAnalyticsDto,
  OrderAnalyticsDto,
  PaymentStatusSummaryDto,
  RevenueAnalyticsDto,
  RiderPerformanceDto,
} from '@/types/admin';

export async function fetchDashboardSummary(): Promise<DashboardSummaryDto> {
  const { data } = await apiClient.get<ApiResponse<DashboardSummaryDto>>(
    '/api/admin/dashboard/summary',
  );
  return data.data;
}

export async function fetchOrderAnalytics(params?: {
  startDate?: string;
  endDate?: string;
}): Promise<OrderAnalyticsDto> {
  const { data } = await apiClient.get<ApiResponse<OrderAnalyticsDto>>(
    '/api/admin/analytics/orders',
    { params },
  );
  return data.data;
}

export async function fetchRevenueAnalytics(params?: {
  startDate?: string;
  endDate?: string;
}): Promise<RevenueAnalyticsDto> {
  const { data } = await apiClient.get<ApiResponse<RevenueAnalyticsDto>>(
    '/api/admin/analytics/revenue',
    { params },
  );
  return data.data;
}

export async function fetchRiderAnalytics(): Promise<RiderPerformanceDto[]> {
  const { data } = await apiClient.get<ApiResponse<RiderPerformanceDto[]>>(
    '/api/admin/analytics/riders',
  );
  return data.data;
}

export async function fetchDispatchAnalytics(): Promise<DispatchAnalyticsDto> {
  const { data } = await apiClient.get<ApiResponse<DispatchAnalyticsDto>>(
    '/api/admin/analytics/dispatch',
  );
  return data.data;
}

export async function fetchPaymentAnalytics(params?: {
  startDate?: string;
  endDate?: string;
}): Promise<PaymentStatusSummaryDto[]> {
  const { data } = await apiClient.get<ApiResponse<PaymentStatusSummaryDto[]>>(
    '/api/admin/analytics/payments',
    { params },
  );
  return data.data;
}

export async function fetchAdminOrders(params: {
  status?: string;
  search?: string;
  page?: number;
  size?: number;
}): Promise<PageResponse<AdminOrderMonitorDto>> {
  const clean: Record<string, string | number> = {
    page: params.page ?? 0,
    size: params.size ?? 20,
  };
  if (params.status) clean.status = params.status;
  if (params.search?.trim()) clean.search = params.search.trim();
  const { data } = await apiClient.get<ApiResponse<PageResponse<AdminOrderMonitorDto>>>(
    '/api/admin/orders',
    { params: clean },
  );
  return data.data;
}

export async function fetchAdminRiders(params?: {
  page?: number;
  size?: number;
}): Promise<PageResponse<RiderDto>> {
  const { data } = await apiClient.get<ApiResponse<PageResponse<RiderDto>>>('/api/admin/riders', {
    params: { page: params?.page ?? 0, size: params?.size ?? 20 },
  });
  return data.data;
}

export async function updateAdminRiderVerification(
  riderId: string,
  verificationStatus: RiderVerificationStatus,
): Promise<RiderDto> {
  const { data } = await apiClient.patch<ApiResponse<RiderDto>>(
    `/api/admin/riders/${riderId}/verification`,
    { verificationStatus },
  );
  return data.data;
}

export async function updateAdminRiderSuspension(
  riderId: string,
  suspended: boolean,
): Promise<RiderDto> {
  const { data } = await apiClient.patch<ApiResponse<RiderDto>>(
    `/api/admin/riders/${riderId}/suspension`,
    { suspended },
  );
  return data.data;
}

export async function fetchAdminCustomers(params?: {
  search?: string;
  page?: number;
  size?: number;
}): Promise<PageResponse<AdminCustomerSummaryDto>> {
  const clean: Record<string, string | number> = {
    page: params?.page ?? 0,
    size: params?.size ?? 20,
  };
  if (params?.search?.trim()) clean.search = params.search.trim();
  const { data } = await apiClient.get<ApiResponse<PageResponse<AdminCustomerSummaryDto>>>(
    '/api/admin/customers',
    { params: clean },
  );
  return data.data;
}

export async function fetchAdminSupportSummaries(
  page = 0,
  size = 20,
): Promise<PageResponse<AdminSupportSummaryDto>> {
  const { data } = await apiClient.get<ApiResponse<PageResponse<AdminSupportSummaryDto>>>(
    '/api/admin/support/conversations',
    { params: { page, size } },
  );
  return data.data;
}

export async function fetchAdminAuditLogs(
  page = 0,
  size = 20,
): Promise<PageResponse<AuditLogDto>> {
  const { data } = await apiClient.get<ApiResponse<PageResponse<AuditLogDto>>>(
    '/api/admin/audit-logs',
    { params: { page, size } },
  );
  return data.data;
}

export async function retryOrderDispatch(orderId: string): Promise<{ status: string }> {
  const { data } = await apiClient.post<ApiResponse<{ status: string }>>(
    `/api/admin/dispatch/orders/${orderId}/retry`,
  );
  return data.data;
}

export async function manualAssignRiderToOrder(
  orderId: string,
  riderId: string,
  reason?: string,
): Promise<unknown> {
  const { data } = await apiClient.post<ApiResponse<unknown>>(
    `/api/admin/dispatch/orders/${orderId}/assign`,
    { riderId, reason: reason || 'Manual admin dispatch assignment' },
  );
  return data.data;
}

export async function issueAdminOrderRefund(
  orderId: string,
  reason?: string,
): Promise<{
  orderId: string;
  orderNumber: string;
  refundedAmount: number;
  paymentStatus: string;
  refundStatus: string;
  processedAt: string;
}> {
  const { data } = await apiClient.post<
    ApiResponse<{
      orderId: string;
      orderNumber: string;
      refundedAmount: number;
      paymentStatus: string;
      refundStatus: string;
      processedAt: string;
    }>
  >(`/api/admin/orders/${orderId}/refund`, { reason });
  return data.data;
}
