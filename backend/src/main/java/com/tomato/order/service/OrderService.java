package com.tomato.order.service;

import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.customer.domain.CustomerAddress;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.menu.domain.MenuItem;
import com.tomato.order.domain.CartItem;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderItem;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.OrderStatusHistory;
import com.tomato.order.domain.PaymentStatus;
import com.tomato.order.domain.ShoppingCart;
import com.tomato.order.event.OrderStatusChangedEvent;
import com.tomato.order.repository.CartItemRepository;
import com.tomato.order.repository.OrderItemRepository;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.repository.OrderStatusHistoryRepository;
import com.tomato.order.repository.ShoppingCartRepository;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    public record OrderItemSnapshotDto(
            UUID id,
            UUID menuItemId,
            String itemName,
            String itemImageUrl,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal subtotal
    ) {
    }

    public record OrderStatusHistoryDto(
            UUID id,
            UUID orderId,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            UUID changedByUserId,
            String actorRole,
            String reason,
            Instant createdAt
    ) {
        public static OrderStatusHistoryDto from(OrderStatusHistory h) {
            return new OrderStatusHistoryDto(
                    h.getId(),
                    h.getOrderId(),
                    h.getPreviousStatus(),
                    h.getNewStatus(),
                    h.getChangedByUserId(),
                    h.getActorRole(),
                    h.getReason(),
                    h.getCreatedAt()
            );
        }
    }

    public record OrderDto(
            UUID id,
            String orderNumber,
            UUID restaurantId,
            String restaurantName,
            UUID deliveryAddressId,
            String deliveryRecipientName,
            String deliveryPhone,
            String deliveryAddressLine,
            String deliveryInstructions,
            OrderStatus status,
            PaymentStatus paymentStatus,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal total,
            String specialInstructions,
            List<OrderItemSnapshotDto> items,
            Instant acceptedAt,
            Instant preparingStartedAt,
            Instant readyAt,
            Instant pickedUpAt,
            Instant deliveredAt,
            Instant cancelledAt,
            String cancellationReason,
            String cancelledByRole,
            boolean refundRequired,
            boolean canCancel,
            boolean eligibleForAcceptance,
            Instant lastStatusUpdatedAt,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record OrderSummaryDto(
            UUID id,
            String orderNumber,
            UUID restaurantId,
            String restaurantName,
            OrderStatus status,
            PaymentStatus paymentStatus,
            BigDecimal total,
            int itemCount,
            boolean refundRequired,
            boolean eligibleForAcceptance,
            Instant lastStatusUpdatedAt,
            Instant createdAt
    ) {
    }

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final ShoppingCartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final CustomerAddressRepository addressRepository;
    private final RestaurantRepository restaurantRepository;
    private final OrderPricingService pricingService;
    private final ApplicationEventPublisher eventPublisher;

    public OrderService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository historyRepository,
            ShoppingCartRepository cartRepository,
            CartItemRepository cartItemRepository,
            CustomerAddressRepository addressRepository,
            RestaurantRepository restaurantRepository,
            OrderPricingService pricingService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.addressRepository = addressRepository;
        this.restaurantRepository = restaurantRepository;
        this.pricingService = pricingService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public OrderDto createOrder(
            UUID customerId,
            UUID deliveryAddressId,
            String specialInstructions,
            String idempotencyKey
    ) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "MISSING_IDEMPOTENCY_KEY",
                    "Idempotency-Key header is required to create an order."
            );
        }
        String normalizedKey = idempotencyKey.trim();
        if (normalizedKey.length() > 128) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key header must not exceed 128 characters."
            );
        }

        // Fast-path idempotency return for repeated requests
        var existingOrder = orderRepository.findByCustomerIdAndIdempotencyKey(customerId, normalizedKey);
        if (existingOrder.isPresent()) {
            return toOrderDto(existingOrder.get());
        }

        ShoppingCart cart = cartRepository.findByCustomerId(customerId)
                .orElseThrow(() -> new AppException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty."));

        List<CartItem> cartItems = cartItemRepository.findByCartIdOrderByCreatedAtAsc(cart.getId());
        if (cartItems.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "CART_EMPTY", "Your cart is empty.");
        }

        Restaurant restaurant = cart.getRestaurant();
        if (!restaurant.isPubliclyVisible()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "RESTAURANT_UNAVAILABLE",
                    "This restaurant is no longer accepting orders."
            );
        }
        if (!restaurant.isOpen()) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "RESTAURANT_CLOSED",
                    "This restaurant is currently closed. Please try again when it reopens."
            );
        }

        CustomerAddress address = addressRepository.findByIdAndCustomerId(deliveryAddressId, customerId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_ADDRESS",
                        "Selected delivery address does not belong to your account."
                ));

        // Authoritative server-side subtotal & item validation
        BigDecimal subtotal = BigDecimal.ZERO;
        List<OrderItem> pendingSnapshots = new ArrayList<>();

        for (CartItem ci : cartItems) {
            MenuItem mi = ci.getMenuItem();
            if (!mi.getRestaurant().getId().equals(restaurant.getId())) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "CART_RESTAURANT_MISMATCH",
                        "Cart contains items from multiple restaurants."
                );
            }
            if (!mi.isActive() || !mi.getCategory().isActive() || !mi.isAvailable()) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "ITEM_UNAVAILABLE",
                        mi.getItemName() + " is currently unavailable. Please remove it from your cart."
                );
            }
            if (ci.getQuantity() < 1 || ci.getQuantity() > 99) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", "Invalid quantity for " + mi.getItemName());
            }

            BigDecimal unitPrice = pricingService.effectiveUnitPrice(mi);
            BigDecimal lineSubtotal = pricingService.scale(unitPrice.multiply(BigDecimal.valueOf(ci.getQuantity())));
            subtotal = subtotal.add(lineSubtotal);

            pendingSnapshots.add(new OrderItem(
                    null,
                    mi.getId(),
                    mi.getItemName(),
                    mi.getImageUrl(),
                    unitPrice,
                    ci.getQuantity(),
                    lineSubtotal
            ));
        }

        if (subtotal.compareTo(restaurant.getMinimumOrderAmount()) < 0) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "MIN_ORDER_NOT_MET",
                    "Minimum order amount for " + restaurant.getRestaurantName()
                            + " is ₹" + pricingService.scale(restaurant.getMinimumOrderAmount()) + "."
            );
        }

        OrderPricingService.PriceBreakdown pricing = pricingService.calculate(subtotal);
        String orderNumber = "TL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        Order order = new Order(
                orderNumber,
                customerId,
                restaurant.getId(),
                address.getId(),
                address.getRecipientName(),
                address.getPhoneNumber(),
                address.formattedAddress(),
                address.getDeliveryInstructions(),
                normalizedKey,
                pricing.subtotal(),
                pricing.deliveryFee(),
                pricing.taxAmount(),
                pricing.discountAmount(),
                pricing.total(),
                specialInstructions != null && !specialInstructions.isBlank() ? specialInstructions.trim() : null
        );

        Order savedOrder;
        try {
            savedOrder = orderRepository.saveAndFlush(order);
        } catch (DataIntegrityViolationException ex) {
            // Concurrent duplicate request with identical Idempotency-Key
            return orderRepository.findByCustomerIdAndIdempotencyKey(customerId, normalizedKey)
                    .map(this::toOrderDto)
                    .orElseThrow(() -> ex);
        }

        List<OrderItem> snapshotsToSave = new ArrayList<>();
        for (OrderItem draft : pendingSnapshots) {
            snapshotsToSave.add(new OrderItem(
                    savedOrder.getId(),
                    draft.getMenuItemId(),
                    draft.getItemName(),
                    draft.getItemImageUrl(),
                    draft.getUnitPrice(),
                    draft.getQuantity(),
                    draft.getSubtotal()
            ));
        }
        orderItemRepository.saveAllAndFlush(snapshotsToSave);

        // Record initial PLACED history row
        historyRepository.saveAndFlush(new OrderStatusHistory(
                savedOrder.getId(),
                null,
                OrderStatus.PLACED,
                customerId,
                "CUSTOMER",
                "Order placed"
        ));

        eventPublisher.publishEvent(new OrderStatusChangedEvent(
                savedOrder.getId(),
                savedOrder.getOrderNumber(),
                savedOrder.getCustomerId(),
                savedOrder.getRestaurantId(),
                null,
                OrderStatus.PLACED,
                customerId,
                "CUSTOMER",
                "Order placed",
                false,
                savedOrder.getCreatedAt()
        ));

        // Clear cart atomically inside the same transaction
        cartItemRepository.deleteByCartId(cart.getId());
        cartRepository.delete(cart);

        return toOrderDto(savedOrder);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryDto> listMyOrders(UUID customerId, int page, int size) {
        Page<Order> orderPage = orderRepository.findByCustomerIdOrderByCreatedAtDesc(
                customerId,
                PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)))
        );

        Page<OrderSummaryDto> mapped = orderPage.map(this::toSummaryDto);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public OrderDto getMyOrder(UUID customerId, UUID orderId) {
        Order order = orderRepository.findByIdAndCustomerId(orderId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return toOrderDto(order);
    }

    public OrderSummaryDto toSummaryDto(Order o) {
        String restaurantName = restaurantRepository.findById(o.getRestaurantId())
                .map(Restaurant::getRestaurantName)
                .orElse("Restaurant");
        int itemCount = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(o.getId())
                .stream()
                .mapToInt(OrderItem::getQuantity)
                .sum();
        boolean eligible = o.getStatus() == OrderStatus.PLACED
                && (o.getPaymentStatus() == PaymentStatus.SUCCEEDED || o.getPaymentStatus() == PaymentStatus.PAID);
        return new OrderSummaryDto(
                o.getId(),
                o.getOrderNumber(),
                o.getRestaurantId(),
                restaurantName,
                o.getStatus(),
                o.getPaymentStatus(),
                o.getTotal(),
                itemCount,
                o.isRefundRequired(),
                eligible,
                o.getLastStatusUpdatedAt() != null ? o.getLastStatusUpdatedAt() : o.getUpdatedAt(),
                o.getCreatedAt()
        );
    }

    public OrderDto toOrderDto(Order o) {
        String restaurantName = restaurantRepository.findById(o.getRestaurantId())
                .map(Restaurant::getRestaurantName)
                .orElse("Restaurant");
        List<OrderItemSnapshotDto> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(o.getId())
                .stream()
                .map(i -> new OrderItemSnapshotDto(
                        i.getId(),
                        i.getMenuItemId(),
                        i.getItemName(),
                        i.getItemImageUrl(),
                        i.getUnitPrice(),
                        i.getQuantity(),
                        i.getSubtotal()
                ))
                .toList();

        boolean eligible = o.getStatus() == OrderStatus.PLACED
                && (o.getPaymentStatus() == PaymentStatus.SUCCEEDED || o.getPaymentStatus() == PaymentStatus.PAID);
        boolean canCancel = o.getStatus() == OrderStatus.PLACED;

        return new OrderDto(
                o.getId(),
                o.getOrderNumber(),
                o.getRestaurantId(),
                restaurantName,
                o.getDeliveryAddressId(),
                o.getDeliveryRecipientName(),
                o.getDeliveryPhone(),
                o.getDeliveryAddressLine(),
                o.getDeliveryInstructions(),
                o.getStatus(),
                o.getPaymentStatus(),
                o.getSubtotal(),
                o.getDeliveryFee(),
                o.getTaxAmount(),
                o.getDiscountAmount(),
                o.getTotal(),
                o.getSpecialInstructions(),
                items,
                o.getAcceptedAt(),
                o.getPreparingStartedAt(),
                o.getReadyAt(),
                o.getPickedUpAt(),
                o.getDeliveredAt(),
                o.getCancelledAt(),
                o.getCancellationReason(),
                o.getCancelledByRole(),
                o.isRefundRequired(),
                canCancel,
                eligible,
                o.getLastStatusUpdatedAt() != null ? o.getLastStatusUpdatedAt() : o.getUpdatedAt(),
                o.getCreatedAt(),
                o.getUpdatedAt()
        );
    }
}
