package com.tomato.order.domain;

import com.tomato.common.exception.AppException;
import org.springframework.http.HttpStatus;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Authoritative server-side order lifecycle state machine.
 * Core flow: PLACED -> ACCEPTED -> (PREPARING ->) READY -> PICKED_UP -> DELIVERED
 * Terminal state: CANCELLED (from PLACED, or policy-permitted pre-pickup states).
 */
public final class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(OrderStatus.PLACED, EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.ACCEPTED, EnumSet.of(OrderStatus.PREPARING, OrderStatus.READY, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.PREPARING, EnumSet.of(OrderStatus.READY, OrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(OrderStatus.READY, EnumSet.of(OrderStatus.PICKED_UP));
        ALLOWED_TRANSITIONS.put(OrderStatus.PICKED_UP, EnumSet.of(OrderStatus.DELIVERED));
        ALLOWED_TRANSITIONS.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(OrderStatus.REJECTED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(OrderStatus.OUT_FOR_DELIVERY, EnumSet.of(OrderStatus.DELIVERED));
    }

    private OrderStateMachine() {
    }

    public static boolean isTerminal(OrderStatus status) {
        return status == OrderStatus.DELIVERED
                || status == OrderStatus.CANCELLED
                || status == OrderStatus.REJECTED;
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to) {
        if (from == null || to == null) return false;
        return ALLOWED_TRANSITIONS.getOrDefault(from, EnumSet.noneOf(OrderStatus.class)).contains(to);
    }

    public static void validateTransition(OrderStatus from, OrderStatus to, PaymentStatus paymentStatus, String actorRole) {
        if (from == to) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "DUPLICATE_ORDER_TRANSITION",
                    "Order is already in " + to + " status."
            );
        }
        if (from == OrderStatus.PICKED_UP && to == OrderStatus.CANCELLED) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "CANCELLATION_NOT_ALLOWED",
                    "Orders cannot be cancelled after pickup."
            );
        }
        if (isTerminal(from)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "INVALID_ORDER_TRANSITION",
                    "Order is already in terminal state " + from + " and cannot transition to " + to + "."
            );
        }
        if (!canTransition(from, to)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "INVALID_ORDER_TRANSITION",
                    "Cannot transition order from " + from + " to " + to + "."
            );
        }

        // Strict payment guard: restaurant may never accept an unpaid order
        if (to == OrderStatus.ACCEPTED
                && paymentStatus != PaymentStatus.SUCCEEDED
                && paymentStatus != PaymentStatus.PAID) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_REQUIRED",
                    "Order payment must be SUCCEEDED before the restaurant can accept it."
            );
        }

        // Role-level transition policy
        switch (to) {
            case ACCEPTED, PREPARING, READY -> {
                if (!"RESTAURANT".equals(actorRole) && !"ADMIN".equals(actorRole)) {
                    throw new AppException(
                            HttpStatus.FORBIDDEN,
                            "UNAUTHORIZED_TRANSITION",
                            "Only the restaurant can move an order to " + to + "."
                    );
                }
            }
            case PICKED_UP, DELIVERED -> {
                if (!"RIDER".equals(actorRole) && !"ADMIN".equals(actorRole)) {
                    throw new AppException(
                            HttpStatus.FORBIDDEN,
                            "UNAUTHORIZED_TRANSITION",
                            "Only an assigned rider can move an order to " + to + "."
                    );
                }
            }
            case CANCELLED -> {
                if ("CUSTOMER".equals(actorRole) && from != OrderStatus.PLACED) {
                    throw new AppException(
                            HttpStatus.CONFLICT,
                            "CANCELLATION_NOT_ALLOWED",
                            "Customers can only cancel orders while they are still PLACED."
                    );
                }
                if ("RESTAURANT".equals(actorRole)
                        && from != OrderStatus.PLACED
                        && from != OrderStatus.ACCEPTED
                        && from != OrderStatus.PREPARING) {
                    throw new AppException(
                            HttpStatus.CONFLICT,
                            "CANCELLATION_NOT_ALLOWED",
                            "Restaurants cannot cancel an order in " + from + " status."
                    );
                }
            }
            default -> throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "UNSUPPORTED_ORDER_STATUS",
                    "Unsupported target status: " + to
            );
        }
    }
}
