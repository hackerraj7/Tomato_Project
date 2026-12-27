package com.tomato.support.service;

import com.tomato.order.domain.OrderStatus;
import com.tomato.support.config.SupportProperties;
import com.tomato.support.domain.DelayCategory;
import com.tomato.support.service.SupportOrderTools.DispatchFact;
import com.tomato.support.service.SupportOrderTools.OrderStatusFact;
import com.tomato.support.service.SupportOrderTools.RestaurantFact;
import com.tomato.support.service.SupportOrderTools.TrackingFact;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Classifies order delays strictly from retrieved database facts.
 * Never invents restaurant or rider explanations when data is unavailable.
 */
@Service
public class OrderDelayClassifier {

    public record DelayAnalysis(DelayCategory category, String evidenceSummary) {
    }

    private final SupportProperties props;

    public OrderDelayClassifier(SupportProperties props) {
        this.props = props;
    }

    public DelayAnalysis classify(
            OrderStatusFact order,
            RestaurantFact restaurant,
            DispatchFact dispatch,
            TrackingFact tracking,
            Instant now
    ) {
        if (order == null) {
            return new DelayAnalysis(DelayCategory.UNKNOWN, "Order details were not available.");
        }

        OrderStatus status = order.status();

        if (status == OrderStatus.PLACED) {
            long waitedMin = order.createdAt() != null
                    ? Duration.between(order.createdAt(), now).toMinutes()
                    : 0;
            if (waitedMin >= props.delayThresholdMinutes()) {
                return new DelayAnalysis(
                        DelayCategory.RESTAURANT_NOT_ACCEPTED,
                        "The order has been waiting for restaurant acceptance for " + waitedMin + " minutes."
                );
            }
            return new DelayAnalysis(
                    DelayCategory.RESTAURANT_NOT_ACCEPTED,
                    "The restaurant has not yet accepted the order."
            );
        }

        if (status == OrderStatus.ACCEPTED || status == OrderStatus.PREPARING) {
            Instant start = order.acceptedAt() != null ? order.acceptedAt() : order.createdAt();
            int expectedPrep = restaurant != null && restaurant.averagePreparationMinutes() > 0
                    ? restaurant.averagePreparationMinutes()
                    : props.delayThresholdMinutes();
            long elapsedMin = start != null ? Duration.between(start, now).toMinutes() : 0;
            if (elapsedMin > expectedPrep) {
                return new DelayAnalysis(
                        DelayCategory.RESTAURANT_PREPARATION_DELAY,
                        "Preparation has taken " + elapsedMin + " minutes (typical estimate: " + expectedPrep + " minutes)."
                );
            }
            return new DelayAnalysis(
                    DelayCategory.UNKNOWN,
                    "The order is currently being prepared within the usual window; no specific delay cause is recorded."
            );
        }

        if (status == OrderStatus.READY && !order.riderAssigned()) {
            if (dispatch != null && ("EXHAUSTED".equals(dispatch.jobStatus()) || dispatch.attemptCount() >= 2)) {
                return new DelayAnalysis(
                        DelayCategory.RIDER_ASSIGNMENT_DELAY,
                        "The order is ready, and dispatch has made " + dispatch.attemptCount()
                                + " attempt(s) with current status " + dispatch.jobStatus() + "."
                );
            }
            return new DelayAnalysis(
                    DelayCategory.WAITING_FOR_RIDER,
                    "Your order is ready at the restaurant and waiting for a nearby delivery partner to accept."
            );
        }

        if (status == OrderStatus.PICKED_UP || status == OrderStatus.OUT_FOR_DELIVERY) {
            if (tracking != null && !tracking.riderLocationFresh()) {
                return new DelayAnalysis(
                        DelayCategory.RIDER_LOCATION_UNAVAILABLE,
                        "The order has been picked up, but the rider's latest GPS location is temporarily unavailable or stale."
                );
            }
            return new DelayAnalysis(
                    DelayCategory.DELIVERY_IN_PROGRESS,
                    "The rider has picked up the order and delivery is currently in progress."
            );
        }

        return new DelayAnalysis(
                DelayCategory.UNKNOWN,
                "The system cannot currently identify a specific delay cause for status " + status + "."
        );
    }
}
