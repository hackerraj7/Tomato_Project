package com.tomato.tracking.dto;

import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.PaymentStatus;
import com.tomato.rider.domain.RiderVehicleType;

import java.time.Instant;
import java.util.UUID;

public final class TrackingDtos {

    private TrackingDtos() {
    }

    public record LocationPointDto(
            Double latitude,
            Double longitude,
            Double accuracyMeters,
            Instant recordedAt,
            boolean fresh
    ) {
    }

    public record RestaurantLocationDto(
            UUID id,
            String name,
            String addressLine,
            Double latitude,
            Double longitude
    ) {
    }

    public record DeliveryDestinationDto(
            String addressLine,
            Double latitude,
            Double longitude
    ) {
    }

    public record AssignedRiderTrackingDto(
            UUID riderId,
            String name,
            RiderVehicleType vehicleType,
            String vehicleRegistrationNumber,
            LocationPointDto location
    ) {
    }

    public record EtaResponse(
            UUID orderId,
            boolean available,
            String status,
            Integer estimatedDurationMinutes,
            Instant estimatedArrivalAt,
            Double distanceMeters,
            String distanceBasis,
            double speedAssumptionKmh,
            Instant calculatedAt,
            String reason,
            String disclaimer
    ) {
    }

    public record TrackingSnapshotDto(
            UUID orderId,
            String orderNumber,
            OrderStatus status,
            PaymentStatus paymentStatus,
            boolean trackingActive,
            long latestSequence,
            Instant timestamp,
            RestaurantLocationDto restaurant,
            DeliveryDestinationDto delivery,
            AssignedRiderTrackingDto assignedRider,
            EtaResponse eta
    ) {
    }

    public record TrackingEventEnvelope<T>(
            String event,
            long sequence,
            UUID orderId,
            Instant timestamp,
            T data
    ) {
    }

    public record OrderStatusEventPayload(
            OrderStatus status,
            OrderStatus previousStatus,
            String reason
    ) {
    }

    public record RiderAssignedEventPayload(
            UUID riderId,
            String name,
            RiderVehicleType vehicleType,
            String vehicleRegistrationNumber
    ) {
    }

    public record RiderLocationEventPayload(
            UUID riderId,
            double latitude,
            double longitude,
            Double accuracyMeters,
            Double speedMps,
            Double headingDeg,
            Instant recordedAt
    ) {
    }

    public record TrackingEndedEventPayload(
            OrderStatus finalStatus,
            String reason
    ) {
    }
}
