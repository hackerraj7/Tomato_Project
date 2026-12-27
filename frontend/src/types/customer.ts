import type { FoodType } from '@/types/restaurant';

export type AddressLabel = 'HOME' | 'WORK' | 'OTHER';
export type OrderStatus =
  | 'PLACED'
  | 'ACCEPTED'
  | 'REJECTED'
  | 'PREPARING'
  | 'READY'
  | 'PICKED_UP'
  | 'OUT_FOR_DELIVERY'
  | 'DELIVERED'
  | 'CANCELLED';
export type PaymentStatus = 'PENDING' | 'SUCCEEDED' | 'AUTHORIZED' | 'PAID' | 'FAILED' | 'REFUNDED';

export interface CustomerAddressDto {
  id: string;
  addressLabel: AddressLabel;
  recipientName: string;
  phoneNumber: string;
  addressLine: string;
  landmark: string | null;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  latitude: number | null;
  longitude: number | null;
  deliveryInstructions: string | null;
  isDefault: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface AddressUpsertPayload {
  addressLabel: AddressLabel;
  recipientName: string;
  phoneNumber: string;
  addressLine: string;
  landmark?: string;
  city: string;
  state: string;
  postalCode: string;
  country: string;
  latitude?: number | null;
  longitude?: number | null;
  deliveryInstructions?: string;
  isDefault?: boolean;
}

export interface CartItemDto {
  id: string;
  menuItemId: string;
  itemName: string;
  imageUrl: string | null;
  foodType: FoodType;
  originalPrice: number;
  unitPrice: number;
  quantity: number;
  subtotal: number;
  isAvailable: boolean;
  isActive: boolean;
}

export interface CartDto {
  cartId: string | null;
  restaurantId: string | null;
  restaurantName: string | null;
  restaurantOpen: boolean;
  restaurantOrderable: boolean;
  minimumOrderAmount: number;
  totalItems: number;
  subtotal: number;
  deliveryFee: number;
  taxAmount: number;
  discountAmount: number;
  estimatedTotal: number;
  hasUnavailableItems: boolean;
  items: CartItemDto[];
}

export interface OrderItemSnapshotDto {
  id: string;
  menuItemId: string;
  itemName: string;
  itemImageUrl: string | null;
  unitPrice: number;
  quantity: number;
  subtotal: number;
}

export interface OrderStatusHistoryDto {
  id: string;
  orderId: string;
  previousStatus: OrderStatus | null;
  newStatus: OrderStatus;
  changedByUserId: string | null;
  actorRole: string;
  reason: string | null;
  createdAt: string;
}

export interface OrderDto {
  id: string;
  orderNumber: string;
  restaurantId: string;
  restaurantName: string;
  deliveryAddressId: string;
  deliveryRecipientName: string;
  deliveryPhone: string;
  deliveryAddressLine: string;
  deliveryInstructions: string | null;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  subtotal: number;
  deliveryFee: number;
  taxAmount: number;
  discountAmount: number;
  total: number;
  specialInstructions: string | null;
  items: OrderItemSnapshotDto[];
  acceptedAt?: string | null;
  preparingStartedAt?: string | null;
  readyAt?: string | null;
  pickedUpAt?: string | null;
  deliveredAt?: string | null;
  cancelledAt?: string | null;
  cancellationReason?: string | null;
  cancelledByRole?: string | null;
  refundRequired?: boolean;
  canCancel?: boolean;
  eligibleForAcceptance?: boolean;
  lastStatusUpdatedAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface OrderSummaryDto {
  id: string;
  orderNumber: string;
  restaurantId: string;
  restaurantName: string;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  total: number;
  itemCount: number;
  refundRequired?: boolean;
  eligibleForAcceptance?: boolean;
  lastStatusUpdatedAt?: string | null;
  createdAt: string;
}
