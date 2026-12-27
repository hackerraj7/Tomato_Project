export type DispatchJobStatus =
  | 'PENDING'
  | 'SEARCHING'
  | 'OFFERED'
  | 'ASSIGNED'
  | 'EXHAUSTED'
  | 'CANCELLED';

export type OfferStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED' | 'CANCELLED';

export interface RiderOfferDto {
  offer_id: string;
  order_id: string;
  order_number: string;
  restaurant_name: string;
  distance_meters: number;
  status: OfferStatus;
  created_at: string;
  expires_at: string;
  remaining_seconds: number;
}

export interface RiderOffersResponse {
  offers: RiderOfferDto[];
}

export interface AcceptOfferResult {
  assignment_id: string;
  offer_id: string;
  order_id: string;
  rider_id: string;
  order_status: string;
  assignment_status: string;
  rider_active_orders: number;
  rider_max_capacity: number;
  rider_availability: string;
  assigned_at: string;
}

export interface RestaurantDispatchStatusDto {
  orderId: string;
  dispatchJobId: string | null;
  status: DispatchJobStatus;
  attemptCount: number;
  searchRadiusMeters: number;
  assignedRiderId: string | null;
  assignedRiderName: string | null;
  assignedRiderVehicle: string | null;
  updatedAt: string;
  lastError: string | null;
}
