package com.tomato.rider.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rider_location_history")
public class RiderLocationHistory {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "rider_id", nullable = false, updatable = false)
    private UUID riderId;

    @Column(name = "latitude", nullable = false, updatable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false, updatable = false)
    private double longitude;

    @Column(name = "accuracy_meters")
    private Double accuracyMeters;

    @Column(name = "speed_mps")
    private Double speedMps;

    @Column(name = "heading_deg")
    private Double headingDeg;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    protected RiderLocationHistory() {
    }

    public RiderLocationHistory(
            UUID riderId,
            double latitude,
            double longitude,
            Double accuracyMeters,
            Double speedMps,
            Double headingDeg,
            Instant recordedAt,
            Instant receivedAt
    ) {
        this.id = UUID.randomUUID();
        this.riderId = riderId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.accuracyMeters = accuracyMeters;
        this.speedMps = speedMps;
        this.headingDeg = headingDeg;
        this.recordedAt = recordedAt;
        this.receivedAt = receivedAt;
    }

    @PrePersist
    void onCreate() {
        if (this.id == null) this.id = UUID.randomUUID();
        if (this.receivedAt == null) this.receivedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getRiderId() { return riderId; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public Double getAccuracyMeters() { return accuracyMeters; }
    public Double getSpeedMps() { return speedMps; }
    public Double getHeadingDeg() { return headingDeg; }
    public Instant getRecordedAt() { return recordedAt; }
    public Instant getReceivedAt() { return receivedAt; }
}
