package com.tomato.support.service;

import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.customer.domain.CustomerAddress;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.dispatch.domain.DispatchJob;
import com.tomato.dispatch.repository.DispatchJobRepository;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.PaymentStatus;
import com.tomato.order.repository.OrderRepository;
import com.tomato.payment.domain.Payment;
import com.tomato.payment.repository.PaymentRepository;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.repository.RiderRepository;
import com.tomato.tracking.config.TrackingProperties;
import com.tomato.tracking.dto.TrackingDtos.EtaResponse;
import com.tomato.tracking.service.DeliveryEtaService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Controlled, strictly read-only tool allowlist for AI support grounding.
 * Every order tool enforces customer ownership before returning data.
 */
@Service
public class SupportOrderTools {

    public static final Set<String> ALLOWED_TOOLS = Set.of(
            "getOrderDetails",
            "getOrderStatus",
            "getPaymentStatus",
            "getDeliveryTracking",
            "getDeliveryETA",
            "getRestaurantDetails"
    );

    public record OrderStatusFact(
            UUID orderId,
            String orderNumber,
            OrderStatus status,
            PaymentStatus paymentStatus,
            UUID restaurantId,
            String restaurantName,
            BigDecimal total,
            boolean canCancel,
            boolean refundRequired,
            boolean riderAssigned,
            Instant createdAt,
            Instant acceptedAt,
            Instant readyAt,
            Instant pickedUpAt,
            Instant deliveredAt,
            Instant cancelledAt,
            String cancellationReason
    ) {
    }

    public record PaymentFact(
            UUID orderId,
            String orderNumber,
            PaymentStatus orderPaymentStatus,
            BigDecimal amount,
            String latestProviderStatus,
            String failureReason,
            Instant paidAt
    ) {
    }

    public record TrackingFact(
            UUID orderId,
            OrderStatus status,
            boolean riderAssigned,
            boolean riderLocationFresh,
            Double latitude,
            Double longitude,
            Instant recordedAt
    ) {
    }

    public record RestaurantFact(
            UUID restaurantId,
            String name,
            String city,
            boolean open,
            int averagePreparationMinutes
    ) {
    }

    public record DispatchFact(
            String jobStatus,
            int attemptCount,
            String lastError
    ) {
    }

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final RestaurantRepository restaurantRepository;
    private final CustomerAddressRepository addressRepository;
    private final RiderRepository riderRepository;
    private final DispatchJobRepository dispatchJobRepository;
    private final DeliveryEtaService etaService;
    private final TrackingProperties trackingProperties;

    public SupportOrderTools(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            RestaurantRepository restaurantRepository,
            CustomerAddressRepository addressRepository,
            RiderRepository riderRepository,
            DispatchJobRepository dispatchJobRepository,
            DeliveryEtaService etaService,
            TrackingProperties trackingProperties
    ) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.restaurantRepository = restaurantRepository;
        this.addressRepository = addressRepository;
        this.riderRepository = riderRepository;
        this.dispatchJobRepository = dispatchJobRepository;
        this.etaService = etaService;
        this.trackingProperties = trackingProperties;
    }

    public boolean isToolAllowed(String toolName) {
        return toolName != null && ALLOWED_TOOLS.contains(toolName);
    }

    public Order requireOwnedOrder(UUID customerId, UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        if (!order.getCustomerId().equals(customerId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You can only access support information for your own orders.");
        }
        return order;
    }

    @Transactional(readOnly = true)
    public OrderStatusFact getOrderDetails(UUID customerId, UUID orderId) {
        return getOrderStatus(customerId, orderId);
    }

    @Transactional(readOnly = true)
    public OrderStatusFact getOrderStatus(UUID customerId, UUID orderId) {
        Order o = requireOwnedOrder(customerId, orderId);
        String restName = restaurantRepository.findById(o.getRestaurantId())
                .map(Restaurant::getRestaurantName)
                .orElse("the restaurant");
        return new OrderStatusFact(
                o.getId(), o.getOrderNumber(), o.getStatus(), o.getPaymentStatus(),
                o.getRestaurantId(), restName, o.getTotal(),
                o.getStatus() == OrderStatus.PLACED, o.isRefundRequired(),
                o.getAssignedRiderId() != null,
                o.getCreatedAt(), o.getAcceptedAt(), o.getReadyAt(),
                o.getPickedUpAt(), o.getDeliveredAt(), o.getCancelledAt(), o.getCancellationReason()
        );
    }

    @Transactional(readOnly = true)
    public PaymentFact getPaymentStatus(UUID customerId, UUID orderId) {
        Order o = requireOwnedOrder(customerId, orderId);
        Payment latest = paymentRepository.findFirstByOrderIdOrderByCreatedAtDesc(orderId).orElse(null);
        return new PaymentFact(
                o.getId(), o.getOrderNumber(), o.getPaymentStatus(), o.getTotal(),
                latest != null ? latest.getStatus().name() : null,
                latest != null ? latest.getFailureReason() : null,
                latest != null ? latest.getPaidAt() : null
        );
    }

    @Transactional(readOnly = true)
    public TrackingFact getDeliveryTracking(UUID customerId, UUID orderId) {
        Order o = requireOwnedOrder(customerId, orderId);
        if (o.getAssignedRiderId() == null) {
            return new TrackingFact(o.getId(), o.getStatus(), false, false, null, null, null);
        }
        Rider rider = riderRepository.findById(o.getAssignedRiderId()).orElse(null);
        if (rider == null) {
            return new TrackingFact(o.getId(), o.getStatus(), true, false, null, null, null);
        }
        boolean fresh = rider.hasFreshLocation(Instant.now(), trackingProperties.locationFreshnessSeconds());
        return new TrackingFact(
                o.getId(),
                o.getStatus(),
                true,
                fresh,
                fresh ? rider.getCurrentLatitude() : null,
                fresh ? rider.getCurrentLongitude() : null,
                rider.getCurrentLocationAt()
        );
    }

    @Transactional(readOnly = true)
    public EtaResponse getDeliveryETA(UUID customerId, UUID orderId) {
        Order o = requireOwnedOrder(customerId, orderId);
        Restaurant rest = restaurantRepository.findById(o.getRestaurantId()).orElse(null);
        CustomerAddress addr = addressRepository.findById(o.getDeliveryAddressId()).orElse(null);
        Rider rider = o.getAssignedRiderId() != null ? riderRepository.findById(o.getAssignedRiderId()).orElse(null) : null;
        return etaService.calculateEta(o, rest, addr, rider, Instant.now());
    }

    @Transactional(readOnly = true)
    public RestaurantFact getRestaurantDetails(UUID restaurantId) {
        Restaurant r = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        return new RestaurantFact(r.getId(), r.getRestaurantName(), r.getCity(), r.isOpen(), r.getAveragePreparationMinutes());
    }

    @Transactional(readOnly = true)
    public DispatchFact getDispatchSummaryForOrder(UUID customerId, UUID orderId) {
        requireOwnedOrder(customerId, orderId);
        DispatchJob job = dispatchJobRepository.findByOrderId(orderId).orElse(null);
        if (job == null) return null;
        return new DispatchFact(job.getStatus().name(), job.getAttemptCount(), job.getLastError());
    }

    @Transactional(readOnly = true)
    public List<UUID> getRecentCustomerOrderIds(UUID customerId) {
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(
                        customerId,
                        org.springframework.data.domain.PageRequest.of(0, 1))
                .stream()
                .map(Order::getId)
                .toList();
    }
}
