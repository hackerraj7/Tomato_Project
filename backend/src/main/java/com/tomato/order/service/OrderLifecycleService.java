package com.tomato.order.service;

import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.dispatch.service.DispatchService;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStateMachine;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.OrderStatusHistory;
import com.tomato.order.event.OrderStatusChangedEvent;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.repository.OrderStatusHistoryRepository;
import com.tomato.order.service.OrderService.OrderDto;
import com.tomato.order.service.OrderService.OrderStatusHistoryDto;
import com.tomato.order.service.OrderService.OrderSummaryDto;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class OrderLifecycleService {

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final RestaurantRepository restaurantRepository;
    private final OrderService orderService;
    private final DispatchService dispatchService;
    private final ApplicationEventPublisher eventPublisher;

    public OrderLifecycleService(
            OrderRepository orderRepository,
            OrderStatusHistoryRepository historyRepository,
            RestaurantRepository restaurantRepository,
            OrderService orderService,
            DispatchService dispatchService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.orderRepository = orderRepository;
        this.historyRepository = historyRepository;
        this.restaurantRepository = restaurantRepository;
        this.orderService = orderService;
        this.dispatchService = dispatchService;
        this.eventPublisher = eventPublisher;
    }

    // --- Restaurant Operations ---

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryDto> listRestaurantOrders(
            UUID ownerUserId,
            List<OrderStatus> statuses,
            int page,
            int size
    ) {
        Restaurant restaurant = requireOwnedRestaurant(ownerUserId);
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)));

        Page<Order> orderPage = (statuses == null || statuses.isEmpty())
                ? orderRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurant.getId(), pageable)
                : orderRepository.findByRestaurantIdAndStatusInOrderByCreatedAtDesc(restaurant.getId(), statuses, pageable);

        return PageResponse.from(orderPage.map(orderService::toSummaryDto));
    }

    @Transactional(readOnly = true)
    public OrderDto getRestaurantOrder(UUID ownerUserId, UUID orderId) {
        Restaurant restaurant = requireOwnedRestaurant(ownerUserId);
        Order order = orderRepository.findByIdAndRestaurantId(orderId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return orderService.toOrderDto(order);
    }

    @Transactional(readOnly = true)
    public List<OrderStatusHistoryDto> getRestaurantOrderHistory(UUID ownerUserId, UUID orderId) {
        Restaurant restaurant = requireOwnedRestaurant(ownerUserId);
        orderRepository.findByIdAndRestaurantId(orderId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return historyRepository.findByOrderIdOrderByCreatedAtAsc(orderId)
                .stream()
                .map(OrderStatusHistoryDto::from)
                .toList();
    }

    @Transactional
    public OrderDto acceptOrder(UUID ownerUserId, UUID orderId) {
        Restaurant restaurant = requireOwnedRestaurant(ownerUserId);
        Order order = orderRepository.findByIdAndRestaurantIdForUpdate(orderId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return applyLockedTransition(order, OrderStatus.ACCEPTED, ownerUserId, "RESTAURANT", "Accepted by restaurant");
    }

    @Transactional
    public OrderDto rejectOrder(UUID ownerUserId, UUID orderId, String reason) {
        String normalizedReason = requireReason(reason, "A rejection reason is required.");
        Restaurant restaurant = requireOwnedRestaurant(ownerUserId);
        Order order = orderRepository.findByIdAndRestaurantIdForUpdate(orderId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return applyLockedTransition(order, OrderStatus.CANCELLED, ownerUserId, "RESTAURANT", normalizedReason);
    }

    @Transactional
    public OrderDto updateRestaurantOrderStatus(
            UUID ownerUserId,
            UUID orderId,
            OrderStatus targetStatus,
            String reason
    ) {
        if (targetStatus == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MISSING_STATUS", "Target order status is required.");
        }
        if (targetStatus == OrderStatus.CANCELLED) {
            return rejectOrder(ownerUserId, orderId, reason);
        }
        Restaurant restaurant = requireOwnedRestaurant(ownerUserId);
        Order order = orderRepository.findByIdAndRestaurantIdForUpdate(orderId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        String note = (reason != null && !reason.isBlank())
                ? reason.trim()
                : switch (targetStatus) {
                    case ACCEPTED -> "Accepted by restaurant";
                    case PREPARING -> "Kitchen started preparing order";
                    case READY -> "Order marked ready for pickup";
                    default -> "Updated to " + targetStatus;
                };

        return applyLockedTransition(order, targetStatus, ownerUserId, "RESTAURANT", note);
    }

    // --- Customer Operations ---

    @Transactional(readOnly = true)
    public List<OrderStatusHistoryDto> getCustomerOrderHistory(UUID customerId, UUID orderId) {
        orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return historyRepository.findByOrderIdOrderByCreatedAtAsc(orderId)
                .stream()
                .map(OrderStatusHistoryDto::from)
                .toList();
    }

    @Transactional
    public OrderDto cancelCustomerOrder(UUID customerId, UUID orderId, String reason) {
        Order order = orderRepository.findByIdAndCustomerIdForUpdate(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        String note = (reason != null && !reason.isBlank())
                ? reason.trim()
                : "Cancelled by customer";
        return applyLockedTransition(order, OrderStatus.CANCELLED, customerId, "CUSTOMER", note);
    }

    /**
     * Reusable locked transition entry point for future Phase 7–8 rider pickup/delivery hooks.
     */
    @Transactional
    public OrderDto transitionOrderAsRole(
            UUID actorUserId,
            String actorRole,
            UUID orderId,
            OrderStatus targetStatus,
            String reason
    ) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return applyLockedTransition(order, targetStatus, actorUserId, actorRole, reason);
    }

    private OrderDto applyLockedTransition(
            Order order,
            OrderStatus targetStatus,
            UUID actorUserId,
            String actorRole,
            String reason
    ) {
        OrderStatus previousStatus = order.getStatus();
        OrderStateMachine.validateTransition(previousStatus, targetStatus, order.getPaymentStatus(), actorRole);

        Instant now = Instant.now();
        order.applyTransition(targetStatus, actorRole, reason, now);
        Order saved = orderRepository.saveAndFlush(order);

        historyRepository.saveAndFlush(new OrderStatusHistory(
                saved.getId(),
                previousStatus,
                targetStatus,
                actorUserId,
                actorRole,
                reason
        ));

        // Transactional outbox / lifecycle hooks (no rider search inside HTTP request)
        if (targetStatus == OrderStatus.READY) {
            dispatchService.enqueueReadyOrderOutbox(saved);
        } else if (targetStatus == OrderStatus.CANCELLED) {
            dispatchService.cancelDispatchForOrder(saved.getId(), reason);
        } else if (targetStatus == OrderStatus.DELIVERED) {
            dispatchService.completeAssignmentForOrder(saved.getId());
        }

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                saved.getId(),
                saved.getOrderNumber(),
                saved.getCustomerId(),
                saved.getRestaurantId(),
                previousStatus,
                targetStatus,
                actorUserId,
                actorRole,
                reason,
                saved.isRefundRequired(),
                now
        ));

        return orderService.toOrderDto(saved);
    }

    private Restaurant requireOwnedRestaurant(UUID ownerUserId) {
        return restaurantRepository.findByOwnerUserId(ownerUserId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "RESTAURANT_PROFILE_NOT_FOUND",
                        "No restaurant profile found for this account."
                ));
    }

    private String requireReason(String reason, String message) {
        if (reason == null || reason.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", message);
        }
        String trimmed = reason.trim();
        if (trimmed.length() > 400) {
            throw new AppException(HttpStatus.BAD_REQUEST, "REASON_TOO_LONG", "Reason must not exceed 400 characters.");
        }
        return trimmed;
    }
}
