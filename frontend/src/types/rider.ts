export type RiderVehicleType = 'BICYCLE' | 'SCOOTER' | 'MOTORCYCLE' | 'CAR' | 'EV_BIKE';
export type RiderVerificationStatus = 'PENDING' | 'VERIFIED' | 'REJECTED';
export type RiderAvailabilityStatus = 'OFFLINE' | 'AVAILABLE' | 'BUSY' | 'SUSPENDED';

export interface RiderDto {
  id: string;
  userId: string;
  fullName: string;
  email: string | null;
  phoneNumber: string | null;
  vehicleType: RiderVehicleType;
  vehicleRegistrationNumber: string;
  verificationStatus: RiderVerificationStatus;
  availabilityStatus: RiderAvailabilityStatus;
  effectiveAvailabilityStatus: RiderAvailabilityStatus;
  dispatchEligible: boolean;
  locationFresh: boolean;
  currentLatitude: number | null;
  currentLongitude: number | null;
  currentAccuracyMeters: number | null;
  currentSpeedMps: number | null;
  currentHeadingDeg: number | null;
  currentLocationAt: string | null;
  lastSeenAt: string | null;
  maxOrderCapacity: number;
  activeOrderCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface RiderLocationDto {
  riderId: string;
  latitude: number;
  longitude: number;
  accuracyMeters: number | null;
  speedMps: number | null;
  headingDeg: number | null;
  recordedAt: string;
  receivedAt: string;
  locationFresh: boolean;
  dispatchEligible: boolean;
}

export interface RiderProfilePayload {
  vehicleType: RiderVehicleType;
  vehicleRegistrationNumber: string;
  maxOrderCapacity: number;
}

export interface RiderAvailabilityPayload {
  availabilityStatus: RiderAvailabilityStatus;
  hasLocationPermission?: boolean;
  latitude?: number;
  longitude?: number;
  accuracy?: number;
}

export interface RiderLocationPayload {
  latitude: number;
  longitude: number;
  accuracy?: number;
  speed?: number;
  heading?: number;
  timestamp: string;
}
