package com.tomato.tracking.service;

import com.tomato.customer.domain.CustomerAddress;
import com.tomato.dispatch.service.GeoDistance;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.rider.domain.Rider;
import com.tomato.tracking.config.TrackingProperties;
import com.tomato.tracking.dto.TrackingDtos.EtaResponse;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Distance-based delivery ETA estimator using configurable urban travel speed and road factor.
 * Clearly documents that estimates are approximations (no external paid routing API assumed).
 */
@Service
public class DeliveryEtaService {

    private static final String DISCLAIMER =
            "Distance-based estimate using average urban speed; actual arrival may vary with traffic.";

    private final TrackingProperties props;

    public DeliveryEtaService(TrackingProperties props) {
        this.props = props;
    }

    public EtaResponse calculateEta(
            Order order,
            Restaurant restaurant,
            CustomerAddress deliveryAddress,
            Rider assignedRider,
            Instant now
    ) {
        OrderStatus status = order.getStatus();

        if (status == OrderStatus.DELIVERED || status == OrderStatus.CANCELLED || status == OrderStatus.REJECTED) {
            return new EtaResponse(
                    order.getId(), false, "TERMINAL", null, null, null,
                    "HAVERSINE_ROAD_APPROX", props.averageSpeedKmh(), now,
                    "Order is already " + status + ".", DISCLAIMER
            );
        }

        boolean hasRestCoords = restaurant != null
                && restaurant.getLatitude() != null
                && restaurant.getLongitude() != null;
        boolean hasDestCoords = deliveryAddress != null
                && deliveryAddress.getLatitude() != null
                && deliveryAddress.getLongitude() != null;
        boolean hasFreshRider = assignedRider != null
                && assignedRider.hasFreshLocation(now, props.locationFreshnessSeconds())
                && assignedRider.getCurrentLatitude() != null
                && assignedRider.getCurrentLongitude() != null;

        double metersPerMinute = (props.averageSpeedKmh() * 1000.0) / 60.0;

        // Post-pickup: rely on rider -> customer coordinates
        if (status == OrderStatus.PICKED_UP || status == OrderStatus.OUT_FOR_DELIVERY) {
            if (!hasFreshRider || !hasDestCoords) {
                return unavailable(order, now,
                        !hasFreshRider
                                ? "Assigned rider GPS location is temporarily unavailable or stale."
                                : "Customer delivery coordinates are missing.");
            }
            double approxRoadMeters = GeoDistance.haversineMeters(
                    assignedRider.getCurrentLatitude(), assignedRider.getCurrentLongitude(),
                    deliveryAddress.getLatitude(), deliveryAddress.getLongitude()
            ) * props.roadFactor();
            int minutes = Math.max(2, (int) Math.ceil(approxRoadMeters / metersPerMinute));
            return available(order, now, "EN_ROUTE", minutes, approxRoadMeters);
        }

        // Pre-pickup with assigned rider & fresh GPS: rider -> restaurant + restaurant -> customer
        if (hasFreshRider && hasRestCoords && hasDestCoords) {
            double riderToRest = GeoDistance.haversineMeters(
                    assignedRider.getCurrentLatitude(), assignedRider.getCurrentLongitude(),
                    restaurant.getLatitude(), restaurant.getLongitude()
            ) * props.roadFactor();
            double restToDest = GeoDistance.haversineMeters(
                    restaurant.getLatitude(), restaurant.getLongitude(),
                    deliveryAddress.getLatitude(), deliveryAddress.getLongitude()
            ) * props.roadFactor();
            double totalApproxMeters = riderToRest + restToDest;
            int prepMinutes = status == OrderStatus.READY
                    ? 2
                    : (restaurant.getAveragePreparationMinutes() > 0
                            ? Math.min(restaurant.getAveragePreparationMinutes(), 20)
                            : props.defaultPrepBufferMinutes());
            int travelMinutes = Math.max(3, (int) Math.ceil(totalApproxMeters / metersPerMinute));
            return available(order, now, "ASSIGNED_APPROACHING", travelMinutes + prepMinutes, totalApproxMeters);
        }

        // Unassigned or missing rider GPS: fallback to restaurant -> customer + prep time
        if (hasRestCoords && hasDestCoords) {
            double approxRoadMeters = GeoDistance.haversineMeters(
                    restaurant.getLatitude(), restaurant.getLongitude(),
                    deliveryAddress.getLatitude(), deliveryAddress.getLongitude()
            ) * props.roadFactor();
            int prepMinutes = switch (status) {
                case READY -> 5; // waiting for rider assignment
                case PREPARING -> Math.max(5, restaurant.getAveragePreparationMinutes() / 2);
                default -> restaurant.getAveragePreparationMinutes() > 0
                        ? restaurant.getAveragePreparationMinutes()
                        : props.defaultPrepBufferMinutes();
            };
            int travelMinutes = Math.max(3, (int) Math.ceil(approxRoadMeters / metersPerMinute));
            return available(order, now, "ESTIMATED_WITH_PREP", travelMinutes + prepMinutes, approxRoadMeters);
        }

        return unavailable(order, now, "Restaurant or customer coordinates are unavailable for ETA calculation.");
    }

    private EtaResponse available(Order order, Instant now, String statusLabel, int minutes, double distanceMeters) {
        return new EtaResponse(
                order.getId(),
                true,
                statusLabel,
                minutes,
                now.plusSeconds(minutes * 60L),
                Math.round(distanceMeters * 10.0) / 10.0,
                "HAVERSINE_ROAD_APPROX",
                props.averageSpeedKmh(),
                now,
                null,
                DISCLAIMER
        );
    }

    private EtaResponse unavailable(Order order, Instant now, String reason) {
        return new EtaResponse(
                order.getId(),
                false,
                "ETA_UNAVAILABLE",
                null,
                null,
                null,
                "HAVERSINE_ROAD_APPROX",
                props.averageSpeedKmh(),
                now,
                reason,
                DISCLAIMER
        );
    }
}
