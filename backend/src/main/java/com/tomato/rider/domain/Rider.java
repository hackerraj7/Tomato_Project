package com.tomato.rider.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "riders")
public class Rider {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "user_id", nullable = false, unique = true, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_type", nullable = false, length = 30)
    private RiderVehicleType vehicleType;

    @Column(name = "vehicle_registration_number", nullable = false, length = 40)
    private String vehicleRegistrationNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 30)
    private RiderVerificationStatus verificationStatus = RiderVerificationStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "availability_status", nullable = false, length = 20)
    private RiderAvailabilityStatus availabilityStatus = RiderAvailabilityStatus.OFFLINE;

    @Column(name = "current_latitude")
    private Double currentLatitude;

    @Column(name = "current_longitude")
    private Double currentLongitude;

    @Column(name = "current_accuracy_meters")
    private Double currentAccuracyMeters;

    @Column(name = "current_speed_mps")
    private Double currentSpeedMps;

    @Column(name = "current_heading_deg")
    private Double currentHeadingDeg;

    @Column(name = "current_location_at")
    private Instant currentLocationAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "max_order_capacity", nullable = false)
    private int maxOrderCapacity = 2;

    @Column(name = "active_order_count", nullable = false)
    private int activeOrderCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Rider() {
    }

    public Rider(UUID userId, RiderVehicleType vehicleType, String vehicleRegistrationNumber, int maxOrderCapacity) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.vehicleType = vehicleType;
        this.vehicleRegistrationNumber = vehicleRegistrationNumber;
        this.verificationStatus = RiderVerificationStatus.PENDING;
        this.availabilityStatus = RiderAvailabilityStatus.OFFLINE;
        this.maxOrderCapacity = maxOrderCapacity;
        this.activeOrderCount = 0;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.id == null) this.id = UUID.randomUUID();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateProfile(RiderVehicleType vehicleType, String registrationNumber, int maxOrderCapacity) {
        this.vehicleType = vehicleType;
        this.vehicleRegistrationNumber = registrationNumber;
        this.maxOrderCapacity = maxOrderCapacity;
    }

    public void setAvailabilityStatus(RiderAvailabilityStatus availabilityStatus) {
        this.availabilityStatus = availabilityStatus;
    }

    public void setVerificationStatus(RiderVerificationStatus verificationStatus) {
        this.verificationStatus = verificationStatus;
    }

    public void updateLocation(
            double latitude,
            double longitude,
            Double accuracyMeters,
            Double speedMps,
            Double headingDeg,
            Instant recordedAt,
            Instant receivedAt
    ) {
        this.currentLatitude = latitude;
        this.currentLongitude = longitude;
        this.currentAccuracyMeters = accuracyMeters;
        this.currentSpeedMps = speedMps;
        this.currentHeadingDeg = headingDeg;
        this.currentLocationAt = recordedAt;
        this.lastSeenAt = receivedAt;
    }

    public boolean hasFreshLocation(Instant now, long maxAgeSeconds) {
        if (currentLatitude == null || currentLongitude == null || lastSeenAt == null) {
            return false;
        }
        return !lastSeenAt.isBefore(now.minusSeconds(maxAgeSeconds));
    }

    public RiderAvailabilityStatus effectiveAvailability(Instant now, long offlineAfterSeconds) {
        if (availabilityStatus == RiderAvailabilityStatus.SUSPENDED) {
            return RiderAvailabilityStatus.SUSPENDED;
        }
        if (availabilityStatus == RiderAvailabilityStatus.AVAILABLE && !hasFreshLocation(now, offlineAfterSeconds)) {
            return RiderAvailabilityStatus.OFFLINE;
        }
        return availabilityStatus;
    }

    public boolean isDispatchEligible(Instant now, long offlineAfterSeconds) {
        return availabilityStatus == RiderAvailabilityStatus.AVAILABLE
                && activeOrderCount < maxOrderCapacity
                && hasFreshLocation(now, offlineAfterSeconds);
    }

    public boolean hasRemainingCapacity() {
        return activeOrderCount < maxOrderCapacity;
    }

    public void incrementActiveOrders() {
        if (this.activeOrderCount >= this.maxOrderCapacity) {
            throw new IllegalStateException("Rider is already at maximum active order capacity.");
        }
        this.activeOrderCount += 1;
        if (this.activeOrderCount >= this.maxOrderCapacity
                && this.availabilityStatus == RiderAvailabilityStatus.AVAILABLE) {
            this.availabilityStatus = RiderAvailabilityStatus.BUSY;
        }
    }

    public void decrementActiveOrders(Instant now, long offlineAfterSeconds) {
        if (this.activeOrderCount > 0) {
            this.activeOrderCount -= 1;
        }
        if (this.activeOrderCount < this.maxOrderCapacity
                && this.availabilityStatus == RiderAvailabilityStatus.BUSY
                && hasFreshLocation(now, offlineAfterSeconds)) {
            this.availabilityStatus = RiderAvailabilityStatus.AVAILABLE;
        }
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public RiderVehicleType getVehicleType() { return vehicleType; }
    public String getVehicleRegistrationNumber() { return vehicleRegistrationNumber; }
    public RiderVerificationStatus getVerificationStatus() { return verificationStatus; }
    public RiderAvailabilityStatus getAvailabilityStatus() { return availabilityStatus; }
    public Double getCurrentLatitude() { return currentLatitude; }
    public Double getCurrentLongitude() { return currentLongitude; }
    public Double getCurrentAccuracyMeters() { return currentAccuracyMeters; }
    public Double getCurrentSpeedMps() { return currentSpeedMps; }
    public Double getCurrentHeadingDeg() { return currentHeadingDeg; }
    public Instant getCurrentLocationAt() { return currentLocationAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public int getMaxOrderCapacity() { return maxOrderCapacity; }
    public int getActiveOrderCount() { return activeOrderCount; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
