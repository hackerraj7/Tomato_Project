package com.tomato.tracking.service;

import com.tomato.auth.domain.User;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.customer.domain.CustomerAddress;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.dispatch.service.GeoDistance;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.repository.OrderRepository;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.repository.RiderRepository;
import com.tomato.tracking.config.TrackingProperties;
import com.tomato.tracking.dto.TrackingDtos.AssignedRiderTrackingDto;
import com.tomato.tracking.dto.TrackingDtos.DeliveryDestinationDto;
import com.tomato.tracking.dto.TrackingDtos.EtaResponse;
import com.tomato.tracking.dto.TrackingDtos.LocationPointDto;
import com.tomato.tracking.dto.TrackingDtos.OrderStatusEventPayload;
import com.tomato.tracking.dto.TrackingDtos.RestaurantLocationDto;
import com.tomato.tracking.dto.TrackingDtos.RiderAssignedEventPayload;
import com.tomato.tracking.dto.TrackingDtos.RiderLocationEventPayload;
import com.tomato.tracking.dto.TrackingDtos.TrackingEndedEventPayload;
import com.tomato.tracking.dto.TrackingDtos.TrackingEventEnvelope;
import com.tomato.tracking.dto.TrackingDtos.TrackingSnapshotDto;
import com.tomato.tracking.hub.OrderTrackingHub;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class OrderTrackingService {

    private record LastEtaAnchor(double lat, double lng) {}

    private final TrackingProperties props;
    private final OrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final CustomerAddressRepository addressRepository;
    private final RiderRepository riderRepository;
    private final UserRepository userRepository;
    private final DeliveryEtaService etaService;
    private final OrderTrackingHub trackingHub;

    // Throttle ETA recalculation so tiny GPS jitters don't cause excessive recalculations
    private final Map<UUID, LastEtaAnchor> lastEtaAnchors = new ConcurrentHashMap<>();

    public OrderTrackingService(
            TrackingProperties props,
            OrderRepository orderRepository,
            RestaurantRepository restaurantRepository,
            CustomerAddressRepository addressRepository,
            RiderRepository riderRepository,
            UserRepository userRepository,
            DeliveryEtaService etaService,
            OrderTrackingHub trackingHub
    ) {
        this.props = props;
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.addressRepository = addressRepository;
        this.riderRepository = riderRepository;
        this.userRepository = userRepository;
        this.etaService = etaService;
        this.trackingHub = trackingHub;
    }

    @Transactional(readOnly = true)
    public Order authorizeViewer(AuthenticatedUser user, UUID orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        String role = user.getRole().name();
        if ("ADMIN".equals(role)) {
            return order;
        }
        if ("CUSTOMER".equals(role) && order.getCustomerId().equals(user.getId())) {
            return order;
        }
        if ("RIDER".equals(role) && order.getAssignedRiderId() != null) {
            Rider rider = riderRepository.findByUserId(user.getId()).orElse(null);
            if (rider != null && rider.getId().equals(order.getAssignedRiderId())) {
                return order;
            }
        }
        throw new AppException(
                HttpStatus.FORBIDDEN,
                "FORBIDDEN",
                "You are not authorized to track this order."
        );
    }

    @Transactional(readOnly = true)
    public EtaResponse getEta(AuthenticatedUser user, UUID orderId) {
        Order order = authorizeViewer(user, orderId);
        Restaurant rest = restaurantRepository.findById(order.getRestaurantId()).orElse(null);
        CustomerAddress addr = addressRepository.findById(order.getDeliveryAddressId()).orElse(null);
        Rider rider = order.getAssignedRiderId() != null
                ? riderRepository.findById(order.getAssignedRiderId()).orElse(null)
                : null;
        return etaService.calculateEta(order, rest, addr, rider, Instant.now());
    }

    @Transactional(readOnly = true)
    public TrackingSnapshotDto getSnapshot(AuthenticatedUser user, UUID orderId) {
        Order order = authorizeViewer(user, orderId);
        return buildSnapshot(order, Instant.now());
    }

    @Transactional(readOnly = true)
    public SseEmitter openTrackingStream(AuthenticatedUser user, UUID orderId) {
        Order order = authorizeViewer(user, orderId);
        Instant now = Instant.now();
        TrackingSnapshotDto snapshot = buildSnapshot(order, now);

        SseEmitter emitter = trackingHub.register(orderId);
        long seq = Math.max(1, trackingHub.nextSequence(orderId));
        trackingHub.sendToEmitter(emitter, new TrackingEventEnvelope<>(
                "tracking_snapshot", seq, orderId, now, snapshot
        ));

        if (!snapshot.trackingActive()) {
            long endSeq = trackingHub.nextSequence(orderId);
            trackingHub.sendToEmitter(emitter, new TrackingEventEnvelope<>(
                    "tracking_ended",
                    endSeq,
                    orderId,
                    now,
                    new TrackingEndedEventPayload(order.getStatus(), "Order reached terminal state.")
            ));
            emitter.complete();
        }
        return emitter;
    }

    // --- Event Publishing Hooks (called post-commit) ---

    public void publishOrderStatusChanged(UUID orderId, OrderStatus prev, OrderStatus next, String reason) {
        trackingHub.publish(orderId, "order_status", new OrderStatusEventPayload(next, prev, reason));

        orderRepository.findById(orderId).ifPresent(order -> {
            Restaurant rest = restaurantRepository.findById(order.getRestaurantId()).orElse(null);
            CustomerAddress addr = addressRepository.findById(order.getDeliveryAddressId()).orElse(null);
            Rider rider = order.getAssignedRiderId() != null
                    ? riderRepository.findById(order.getAssignedRiderId()).orElse(null)
                    : null;
            EtaResponse eta = etaService.calculateEta(order, rest, addr, rider, Instant.now());
            trackingHub.publish(orderId, "eta_updated", eta);
        });

        if (isTerminal(next)) {
            lastEtaAnchors.remove(orderId);
            trackingHub.publish(orderId, "tracking_ended",
                    new TrackingEndedEventPayload(next, "Order reached terminal state " + next + "."));
            trackingHub.completeOrderStream(orderId);
        }
    }

    public void publishRiderAssigned(UUID orderId, Rider rider) {
        User u = userRepository.findById(rider.getUserId()).orElse(null);
        trackingHub.publish(orderId, "rider_assigned", new RiderAssignedEventPayload(
                rider.getId(),
                u != null ? u.getFullName() : "Assigned Rider",
                rider.getVehicleType(),
                rider.getVehicleRegistrationNumber()
        ));
    }

    public void onRiderLocationUpdated(
            Rider rider,
            double latitude,
            double longitude,
            Double accuracyMeters,
            Double speedMps,
            Double headingDeg,
            Instant recordedAt
    ) {
        Instant now = Instant.now();
        // Do not stream stale location updates as current
        if (recordedAt.isBefore(now.minusSeconds(props.locationFreshnessSeconds()))) {
            return;
        }

        orderRepository.findActiveAssignedOrdersForRider(rider.getId()).forEach(order -> {
            if (isTerminal(order.getStatus())) return;

            trackingHub.publish(order.getId(), "rider_location", new RiderLocationEventPayload(
                    rider.getId(), latitude, longitude, accuracyMeters, speedMps, headingDeg, recordedAt
            ));

            // Recalculate ETA only when rider moves meaningfully
            LastEtaAnchor prev = lastEtaAnchors.get(order.getId());
            boolean movedEnough = prev == null
                    || GeoDistance.haversineMeters(prev.lat(), prev.lng(), latitude, longitude)
                            >= props.minEtaRecalcMoveMeters();
            if (movedEnough) {
                lastEtaAnchors.put(order.getId(), new LastEtaAnchor(latitude, longitude));
                Restaurant rest = restaurantRepository.findById(order.getRestaurantId()).orElse(null);
                CustomerAddress addr = addressRepository.findById(order.getDeliveryAddressId()).orElse(null);
                EtaResponse eta = etaService.calculateEta(order, rest, addr, rider, now);
                trackingHub.publish(order.getId(), "eta_updated", eta);
            }
        });
    }

    private TrackingSnapshotDto buildSnapshot(Order order, Instant now) {
        Restaurant rest = restaurantRepository.findById(order.getRestaurantId()).orElse(null);
        CustomerAddress addr = addressRepository.findById(order.getDeliveryAddressId()).orElse(null);
        boolean active = !isTerminal(order.getStatus());

        // Privacy rule: NEVER expose rider info/location before assignment or after terminal state
        AssignedRiderTrackingDto riderDto = null;
        Rider riderEntity = null;
        if (order.getAssignedRiderId() != null && active) {
            riderEntity = riderRepository.findById(order.getAssignedRiderId()).orElse(null);
            if (riderEntity != null) {
                User u = userRepository.findById(riderEntity.getUserId()).orElse(null);
                boolean fresh = riderEntity.hasFreshLocation(now, props.locationFreshnessSeconds());
                LocationPointDto loc = (riderEntity.getCurrentLatitude() != null
                        && riderEntity.getCurrentLongitude() != null)
                        ? new LocationPointDto(
                                riderEntity.getCurrentLatitude(),
                                riderEntity.getCurrentLongitude(),
                                riderEntity.getCurrentAccuracyMeters(),
                                riderEntity.getCurrentLocationAt(),
                                fresh
                        )
                        : null;
                riderDto = new AssignedRiderTrackingDto(
                        riderEntity.getId(),
                        u != null ? u.getFullName() : "Assigned Rider",
                        riderEntity.getVehicleType(),
                        riderEntity.getVehicleRegistrationNumber(),
                        loc
                );
            }
        }

        EtaResponse eta = etaService.calculateEta(order, rest, addr, riderEntity, now);

        return new TrackingSnapshotDto(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getPaymentStatus(),
                active,
                trackingHub.currentSequence(order.getId()),
                now,
                rest != null
                        ? new RestaurantLocationDto(
                                rest.getId(), rest.getRestaurantName(),
                                rest.getAddressLine() + ", " + rest.getCity(),
                                rest.getLatitude(), rest.getLongitude())
                        : null,
                new DeliveryDestinationDto(
                        order.getDeliveryAddressLine(),
                        addr != null ? addr.getLatitude() : null,
                        addr != null ? addr.getLongitude() : null
                ),
                riderDto,
                eta
        );
    }

    private boolean isTerminal(OrderStatus status) {
        return status == OrderStatus.DELIVERED
                || status == OrderStatus.CANCELLED
                || status == OrderStatus.REJECTED;
    }
}
