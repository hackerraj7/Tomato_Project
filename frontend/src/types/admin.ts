export interface DashboardSummaryDto {
  totalOrders: number;
  ordersToday: number;
  ordersByStatus: Record<string, number>;
  completedOrders: number;
  cancelledOrders: number;
  totalCustomers: number;
  activeRestaurants: number;
  pendingRestaurantApprovals: number;
  totalRiders: number;
  onlineAvailableRiders: number;
  activeDeliveries: number;
  dispatchAssigned: number;
  dispatchExhausted: number;
  paymentTotalsByStatus: Record<string, number>;
  grossSuccessfulPaymentVolume: number;
  refundedPaymentTotal: number;
  netRevenueAfterRefunds: number;
  generatedAt: string;
  timezone: string;
}

export interface TimeBucketCount {
  date: string;
  count: number;
}

export interface TimeBucketAmount {
  date: string;
  amount: number;
}

export interface RestaurantVolumeDto {
  restaurantId: string;
  restaurantName: string;
  orderCount: number;
  deliveredCount: number;
  cancelledCount: number;
  totalOrderValue: number;
}

export interface OrderAnalyticsDto {
  startDate: string;
  endDate: string;
  totalOrders: number;
  completedOrders: number;
  cancelledOrders: number;
  averageOrderValue: number;
  averageProcessingMinutes: number | null;
  ordersByStatus: Record<string, number>;
  ordersOverTime: TimeBucketCount[];
  volumeByRestaurant: RestaurantVolumeDto[];
}

export interface RevenueAnalyticsDto {
  startDate: string;
  endDate: string;
  successfulTotal: number;
  failedTotal: number;
  pendingTotal: number;
  refundedTotal: number;
  netRevenueAfterRefunds: number;
  averageSuccessfulOrderValue: number;
  successRatePercent: number;
  failureRatePercent: number;
  revenueOverTime: TimeBucketAmount[];
  note: string;
}

export interface RiderPerformanceDto {
  riderId: string;
  name: string;
  verificationStatus: string;
  availabilityStatus: string;
  activeOrderCount: number;
  maxOrderCapacity: number;
  totalAssignedOrders: number;
  completedDeliveries: number;
}

export interface DispatchAnalyticsDto {
  jobsByStatus: Record<string, number>;
  offersByStatus: Record<string, number>;
  exhaustedOrders: number;
  totalAttempts: number;
}

export interface PaymentStatusSummaryDto {
  status: string;
  count: number;
  totalAmount: number;
}

export interface AdminCustomerSummaryDto {
  id: string;
  fullName: string;
  email: string;
  phoneNumber: string | null;
  accountStatus: string;
  orderCount: number;
  createdAt: string;
}

export interface AdminOrderMonitorDto {
  id: string;
  orderNumber: string;
  customerId: string;
  customerName?: string;
  customerEmail?: string;
  restaurantId: string;
  restaurantName: string;
  assignedRiderId: string | null;
  assignedRiderName?: string | null;
  assignedRiderVehicle?: string | null;
  status: string;
  paymentStatus: string;
  refundRequired?: boolean;
  refundStatus?: 'REFUNDED' | 'NOT_PROVIDED' | 'NOT_REQUIRED' | string;
  cancellationReason?: string | null;
  total: number;
  dispatchStatus: string;
  dispatchAttempts: number;
  createdAt: string;
  updatedAt: string;
}

export interface AdminSupportSummaryDto {
  id: string;
  customerId: string;
  orderId: string | null;
  title: string;
  lastIntent: string | null;
  requiresHumanSupport: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface AuditLogDto {
  id: string;
  actorAdminId: string;
  actionType: string;
  targetEntity: string;
  targetId: string | null;
  reason: string | null;
  createdAt: string;
}
