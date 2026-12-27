import type { OrderStatus, PaymentStatus } from '@/types/customer';
import type { RiderVehicleType } from '@/types/rider';

export interface LocationPointDto {
  latitude: number | null;
  longitude: number | null;
  accuracyMeters: number | null;
  recordedAt: string | null;
  fresh: boolean;
}

export interface RestaurantLocationDto {
  id: string;
  name: string;
  addressLine: string;
  latitude: number | null;
  longitude: number | null;
}

export interface DeliveryDestinationDto {
  addressLine: string;
  latitude: number | null;
  longitude: number | null;
}

export interface AssignedRiderTrackingDto {
  riderId: string;
  name: string;
  vehicleType: RiderVehicleType;
  vehicleRegistrationNumber: string;
  location: LocationPointDto | null;
}

export interface EtaResponse {
  orderId: string;
  available: boolean;
  status: string;
  estimatedDurationMinutes: number | null;
  estimatedArrivalAt: string | null;
  distanceMeters: number | null;
  distanceBasis: string;
  speedAssumptionKmh: number;
  calculatedAt: string;
  reason: string | null;
  disclaimer: string;
}

export interface TrackingSnapshotDto {
  orderId: string;
  orderNumber: string;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  trackingActive: boolean;
  latestSequence: number;
  timestamp: string;
  restaurant: RestaurantLocationDto | null;
  delivery: DeliveryDestinationDto;
  assignedRider: AssignedRiderTrackingDto | null;
  eta: EtaResponse;
}

export interface TrackingEventEnvelope<T = unknown> {
  event: string;
  sequence: number;
  orderId: string;
  timestamp: string;
  data: T;
}
