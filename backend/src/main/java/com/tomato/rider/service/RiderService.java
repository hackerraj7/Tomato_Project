package com.tomato.rider.service;

import com.tomato.auth.domain.User;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.auth.security.RateLimitService;
import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.service.OrderLifecycleService;
import com.tomato.order.service.OrderService;
import com.tomato.order.service.OrderService.OrderDto;
import com.tomato.order.service.OrderService.OrderSummaryDto;
import com.tomato.tracking.service.OrderTrackingService;
import com.tomato.rider.cache.RiderLocationCache;
import com.tomato.rider.cache.RiderLocationCache.CachedLocation;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.domain.RiderLocationHistory;
import com.tomato.rider.domain.RiderVehicleType;
import com.tomato.rider.domain.RiderVerificationStatus;
import com.tomato.rider.repository.RiderLocationHistoryRepository;
import com.tomato.rider.repository.RiderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class RiderService {

    public record RiderDto(
            UUID id,
            UUID userId,
            String fullName,
            String email,
            String phoneNumber,
            RiderVehicleType vehicleType,
            String vehicleRegistrationNumber,
            RiderVerificationStatus verificationStatus,
            RiderAvailabilityStatus availabilityStatus,
            RiderAvailabilityStatus effectiveAvailabilityStatus,
            boolean dispatchEligible,
            boolean locationFresh,
            Double currentLatitude,
            Double currentLongitude,
            Double currentAccuracyMeters,
            Double currentSpeedMps,
            Double currentHeadingDeg,
            Instant currentLocationAt,
            Instant lastSeenAt,
            int maxOrderCapacity,
            int activeOrderCount,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record RiderLocationDto(
            UUID riderId,
            double latitude,
            double longitude,
            Double accuracyMeters,
            Double speedMps,
            Double headingDeg,
            Instant recordedAt,
            Instant receivedAt,
            boolean locationFresh,
            boolean dispatchEligible
    ) {
    }

    public record CreateOrUpdateRiderProfileRequest(
            RiderVehicleType vehicleType,
            String vehicleRegistrationNumber,
            Integer maxOrderCapacity
    ) {
    }

    public record UpdateAvailabilityRequest(
            RiderAvailabilityStatus availabilityStatus,
            Boolean hasLocationPermission,
            Double latitude,
            Double longitude,
            Double accuracy
    ) {
    }

    public record LocationUpdateRequest(
            Double latitude,
            Double longitude,
            Double accuracy,
            Double speed,
            Double heading,
            Instant timestamp
    ) {
    }

    private final RiderRepository riderRepository;
    private final RiderLocationHistoryRepository historyRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    private final OrderService orderService;
    private final RiderLocationCache locationCache;
    private final PostGisLocationUpdater postGisUpdater;
    private final RateLimitService rateLimitService;
    private final OrderTrackingService trackingService;
    private final OrderLifecycleService orderLifecycleService;
    private final long offlineAfterSeconds;
    private final long maxStalenessSeconds;
    private final double maxAccuracyMeters;

    public RiderService(
            RiderRepository riderRepository,
            RiderLocationHistoryRepository historyRepository,
            UserRepository userRepository,
            OrderRepository orderRepository,
            OrderService orderService,
            RiderLocationCache locationCache,
            PostGisLocationUpdater postGisUpdater,
            RateLimitService rateLimitService,
            OrderTrackingService trackingService,
            OrderLifecycleService orderLifecycleService,
            @Value("${app.rider.location-offline-after-seconds:60}") long offlineAfterSeconds,
            @Value("${app.rider.location-max-staleness-seconds:60}") long maxStalenessSeconds,
            @Value("${app.rider.location-max-accuracy-meters:5000}") double maxAccuracyMeters
    ) {
        this.riderRepository = riderRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.orderService = orderService;
        this.locationCache = locationCache;
        this.postGisUpdater = postGisUpdater;
        this.rateLimitService = rateLimitService;
        this.trackingService = trackingService;
        this.orderLifecycleService = orderLifecycleService;
        this.offlineAfterSeconds = offlineAfterSeconds;
        this.maxStalenessSeconds = maxStalenessSeconds;
        this.maxAccuracyMeters = maxAccuracyMeters;
    }

    @Transactional
    public RiderDto createProfile(UUID userId, CreateOrUpdateRiderProfileRequest request) {
        if (riderRepository.existsByUserId(userId)) {
            throw new AppException(HttpStatus.CONFLICT, "RIDER_PROFILE_EXISTS", "A rider profile already exists for this account.");
        }
        int capacity = request.maxOrderCapacity() != null ? request.maxOrderCapacity() : 2;
        validateCapacity(capacity, 0);
        Rider rider = new Rider(
                userId,
                request.vehicleType(),
                normalizeRegistration(request.vehicleRegistrationNumber()),
                capacity
        );
        return toDto(riderRepository.saveAndFlush(rider), Instant.now());
    }

    @Transactional(readOnly = true)
    public RiderDto getMyProfile(UUID userId) {
        Rider rider = riderRepository.findByUserId(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "RIDER_PROFILE_NOT_FOUND",
                        "No rider profile found for this account."
                ));
        return toDto(rider, Instant.now());
    }

    @Transactional
    public RiderDto updateMyProfile(UUID userId, CreateOrUpdateRiderProfileRequest request) {
        Rider rider = riderRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "RIDER_PROFILE_NOT_FOUND",
                        "No rider profile found for this account."
                ));
        int capacity = request.maxOrderCapacity() != null ? request.maxOrderCapacity() : rider.getMaxOrderCapacity();
        validateCapacity(capacity, rider.getActiveOrderCount());
        rider.updateProfile(
                request.vehicleType(),
                normalizeRegistration(request.vehicleRegistrationNumber()),
                capacity
        );
        return toDto(riderRepository.saveAndFlush(rider), Instant.now());
    }

    @Transactional
    public RiderDto updateMyAvailability(UUID userId, UpdateAvailabilityRequest request) {
        if (request.availabilityStatus() == null) {
            throw new AppException(HttpStatus.BAD_REQUEST, "MISSING_AVAILABILITY", "Availability status is required.");
        }
        Rider rider = riderRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "RIDER_PROFILE_NOT_FOUND",
                        "No rider profile found for this account."
                ));

        if (rider.getAvailabilityStatus() == RiderAvailabilityStatus.SUSPENDED) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "RIDER_SUSPENDED",
                    "Suspended riders cannot change availability."
            );
        }

        RiderAvailabilityStatus target = request.availabilityStatus();
        if (target == RiderAvailabilityStatus.SUSPENDED) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "UNAUTHORIZED_AVAILABILITY_CHANGE",
                    "Riders cannot suspend themselves."
            );
        }

        Instant now = Instant.now();

        if (target == RiderAvailabilityStatus.AVAILABLE) {
            if (rider.getActiveOrderCount() >= rider.getMaxOrderCapacity()) {
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "RIDER_AT_CAPACITY",
                        "Finish active orders before becoming AVAILABLE for new assignments."
                );
            }
            if (rider.getActiveOrderCount() > 0) {
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "RIDER_HAS_ACTIVE_ORDERS",
                        "You currently have active assigned orders and cannot switch directly to AVAILABLE."
                );
            }
            if (Boolean.FALSE.equals(request.hasLocationPermission())) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "LOCATION_PERMISSION_REQUIRED",
                        "Location permission is required before going online."
                );
            }

            // Optional inline initial GPS fix when toggling online
            if (request.latitude() != null && request.longitude() != null) {
                validateCoordinates(request.latitude(), request.longitude(), request.accuracy(), null, null);
                rider.updateLocation(request.latitude(), request.longitude(), request.accuracy(), null, null, now, now);
                RiderLocationHistory savedHist = historyRepository.save(new RiderLocationHistory(
                        rider.getId(), request.latitude(), request.longitude(), request.accuracy(), null, null, now, now
                ));
                postGisUpdater.updateRiderPoint(rider.getId(), request.longitude(), request.latitude());
                postGisUpdater.updateHistoryPoint(savedHist.getId(), request.longitude(), request.latitude());
            } else if (!Boolean.TRUE.equals(request.hasLocationPermission())
                    && !rider.hasFreshLocation(now, offlineAfterSeconds)) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "LOCATION_REQUIRED",
                        "Grant location permission and send a valid GPS fix before going online."
                );
            }

            rider.setAvailabilityStatus(RiderAvailabilityStatus.AVAILABLE);
            Rider saved = riderRepository.saveAndFlush(rider);
            if (saved.getCurrentLatitude() != null && saved.getCurrentLongitude() != null) {
                locationCache.saveLatestLocation(new CachedLocation(
                        saved.getId(),
                        saved.getCurrentLatitude(),
                        saved.getCurrentLongitude(),
                        saved.getCurrentAccuracyMeters(),
                        saved.getCurrentSpeedMps(),
                        saved.getCurrentHeadingDeg(),
                        saved.getCurrentLocationAt() != null ? saved.getCurrentLocationAt() : now,
                        saved.getLastSeenAt() != null ? saved.getLastSeenAt() : now
                ), true);
            }
            return toDto(saved, now);
        }

        // OFFLINE or BUSY
        rider.setAvailabilityStatus(target);
        Rider saved = riderRepository.saveAndFlush(rider);
        locationCache.removeFromActiveGeo(saved.getId());
        return toDto(saved, now);
    }

    @Transactional
    public RiderLocationDto ingestLocation(UUID authenticatedUserId, UUID pathRiderId, LocationUpdateRequest req) {
        // Rate limit per rider (allows ~1 update every 2s including retry bursts)
        rateLimitService.checkLimit("rider-loc:" + pathRiderId, 30, 60);

        Rider rider = riderRepository.findByIdForUpdate(pathRiderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", pathRiderId));

        if (!rider.getUserId().equals(authenticatedUserId)) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "You are not permitted to update another rider's location."
            );
        }

        if (rider.getAvailabilityStatus() == RiderAvailabilityStatus.SUSPENDED) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "RIDER_SUSPENDED",
                    "Suspended riders cannot publish location updates."
            );
        }

        validateCoordinates(req.latitude(), req.longitude(), req.accuracy(), req.speed(), req.heading());

        Instant now = Instant.now();
        Instant recordedAt = req.timestamp() != null ? req.timestamp() : now;

        // Reject excessively future timestamps (> 30s ahead)
        if (recordedAt.isAfter(now.plusSeconds(30))) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_LOCATION_TIMESTAMP",
                    "Location timestamp cannot be far in the future."
            );
        }

        // Reject excessively stale timestamps
        if (recordedAt.isBefore(now.minusSeconds(maxStalenessSeconds))) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "STALE_LOCATION_TIMESTAMP",
                    "Location update is older than the allowed freshness window (" + maxStalenessSeconds + "s)."
            );
        }

        // Prevent out-of-order updates from overwriting newer coordinates
        if (rider.getCurrentLocationAt() != null && !recordedAt.isAfter(rider.getCurrentLocationAt())) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "OUT_OF_ORDER_LOCATION",
                    "A newer location fix has already been recorded for this rider."
            );
        }

        rider.updateLocation(
                req.latitude(),
                req.longitude(),
                req.accuracy(),
                req.speed(),
                req.heading(),
                recordedAt,
                now
        );
        Rider saved = riderRepository.saveAndFlush(rider);

        RiderLocationHistory hist = historyRepository.save(new RiderLocationHistory(
                saved.getId(),
                req.latitude(),
                req.longitude(),
                req.accuracy(),
                req.speed(),
                req.heading(),
                recordedAt,
                now
        ));

        postGisUpdater.updateRiderPoint(saved.getId(), req.longitude(), req.latitude());
        postGisUpdater.updateHistoryPoint(hist.getId(), req.longitude(), req.latitude());

        boolean addToGeo = saved.getAvailabilityStatus() == RiderAvailabilityStatus.AVAILABLE
                && saved.getActiveOrderCount() < saved.getMaxOrderCapacity();
        locationCache.saveLatestLocation(new CachedLocation(
                saved.getId(),
                req.latitude(),
                req.longitude(),
                req.accuracy(),
                req.speed(),
                req.heading(),
                recordedAt,
                now
        ), addToGeo);

        // Stream live rider position strictly to customers/riders tracking actively assigned orders
        trackingService.onRiderLocationUpdated(
                saved, req.latitude(), req.longitude(), req.accuracy(), req.speed(), req.heading(), recordedAt
        );

        return new RiderLocationDto(
                saved.getId(),
                req.latitude(),
                req.longitude(),
                req.accuracy(),
                req.speed(),
                req.heading(),
                recordedAt,
                now,
                saved.hasFreshLocation(now, offlineAfterSeconds),
                saved.isDispatchEligible(now, offlineAfterSeconds)
        );
    }

    @Transactional(readOnly = true)
    public RiderDto getPermittedRiderInfo(AuthenticatedUser requester, UUID riderId) {
        Rider rider = riderRepository.findById(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", riderId));

        boolean isAdmin = "ADMIN".equals(requester.getRole().name());
        boolean isOwner = rider.getUserId().equals(requester.getId());
        if (!isAdmin && !isOwner) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "FORBIDDEN",
                    "You are not authorized to access this rider's information."
            );
        }
        return toDto(rider, Instant.now());
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryDto> getMyAssignedOrders(UUID userId, int page, int size) {
        Rider rider = riderRepository.findByUserId(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND,
                        "RIDER_PROFILE_NOT_FOUND",
                        "No rider profile found for this account."
                ));
        Page<OrderSummaryDto> mapped = orderRepository.findByAssignedRiderIdOrderByCreatedAtDesc(
                rider.getId(),
                PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)))
        ).map(orderService::toSummaryDto);
        return PageResponse.from(mapped);
    }

    @Transactional
    public OrderDto confirmOrderPickup(UUID userId, UUID orderId) {
        Rider rider = requireAssignedRider(userId, orderId);
        return orderLifecycleService.transitionOrderAsRole(
                userId, "RIDER", orderId, OrderStatus.PICKED_UP,
                "Picked up by rider " + rider.getVehicleRegistrationNumber()
        );
    }

    @Transactional
    public OrderDto confirmOrderDelivery(UUID userId, UUID orderId) {
        Rider rider = requireAssignedRider(userId, orderId);
        return orderLifecycleService.transitionOrderAsRole(
                userId, "RIDER", orderId, OrderStatus.DELIVERED,
                "Delivered by rider " + rider.getVehicleRegistrationNumber()
        );
    }

    private Rider requireAssignedRider(UUID userId, UUID orderId) {
        Rider rider = riderRepository.findByUserId(userId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.NOT_FOUND, "RIDER_PROFILE_NOT_FOUND", "No rider profile found for this account."
                ));
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        if (order.getAssignedRiderId() == null || !order.getAssignedRiderId().equals(rider.getId())) {
            throw new AppException(
                    HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not the assigned rider for this order."
            );
        }
        return rider;
    }

    // --- Admin Operations ---

    @Transactional(readOnly = true)
    public PageResponse<RiderDto> listRidersForAdmin(
            RiderAvailabilityStatus availabilityStatus,
            RiderVerificationStatus verificationStatus,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(50, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Page<Rider> riders;
        if (availabilityStatus != null && verificationStatus != null) {
            riders = riderRepository.findByAvailabilityStatusAndVerificationStatus(
                    availabilityStatus, verificationStatus, pageable
            );
        } else if (availabilityStatus != null) {
            riders = riderRepository.findByAvailabilityStatus(availabilityStatus, pageable);
        } else if (verificationStatus != null) {
            riders = riderRepository.findByVerificationStatus(verificationStatus, pageable);
        } else {
            riders = riderRepository.findAll(pageable);
        }
        Instant now = Instant.now();
        return PageResponse.from(riders.map(r -> toDto(r, now)));
    }

    @Transactional
    public RiderDto updateVerificationStatus(UUID riderId, RiderVerificationStatus status) {
        Rider rider = riderRepository.findByIdForUpdate(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", riderId));
        rider.setVerificationStatus(status);
        return toDto(riderRepository.saveAndFlush(rider), Instant.now());
    }

    @Transactional
    public RiderDto updateSuspension(UUID riderId, boolean suspended) {
        Rider rider = riderRepository.findByIdForUpdate(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", riderId));
        if (suspended) {
            rider.setAvailabilityStatus(RiderAvailabilityStatus.SUSPENDED);
            locationCache.removeFromActiveGeo(rider.getId());
        } else if (rider.getAvailabilityStatus() == RiderAvailabilityStatus.SUSPENDED) {
            rider.setAvailabilityStatus(RiderAvailabilityStatus.OFFLINE);
        }
        return toDto(riderRepository.saveAndFlush(rider), Instant.now());
    }

    @Transactional(readOnly = true)
    public List<RiderDto> findFreshDispatchEligibleRiders() {
        Instant now = Instant.now();
        Instant freshSince = now.minusSeconds(offlineAfterSeconds);
        return riderRepository.findFreshEligibleRiders(RiderAvailabilityStatus.AVAILABLE, freshSince)
                .stream()
                .map(r -> toDto(r, now))
                .toList();
    }

    private void validateCoordinates(Double lat, Double lng, Double accuracy, Double speed, Double heading) {
        if (lat == null || lng == null || Double.isNaN(lat) || Double.isNaN(lng)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_COORDINATES", "Valid latitude and longitude are required.");
        }
        if (lat < -90.0 || lat > 90.0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_LATITUDE", "Latitude must be between -90 and 90.");
        }
        if (lng < -180.0 || lng > 180.0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_LONGITUDE", "Longitude must be between -180 and 180.");
        }
        if (accuracy != null && (accuracy < 0 || accuracy > maxAccuracyMeters)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_ACCURACY",
                    "GPS accuracy must be between 0 and " + (int) maxAccuracyMeters + " meters."
            );
        }
        if (speed != null && (speed < 0 || speed > 100)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_SPEED", "Speed must be between 0 and 100 m/s.");
        }
        if (heading != null && (heading < 0 || heading > 360)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_HEADING", "Heading must be between 0 and 360 degrees.");
        }
    }

    private void validateCapacity(int capacity, int activeCount) {
        if (capacity < 1 || capacity > 10) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_CAPACITY", "Max order capacity must be between 1 and 10.");
        }
        if (capacity < activeCount) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "CAPACITY_BELOW_ACTIVE_ORDERS",
                    "Max order capacity cannot be lower than current active orders."
            );
        }
    }

    private String normalizeRegistration(String reg) {
        if (reg == null || reg.isBlank()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_REGISTRATION", "Vehicle registration number is required.");
        }
        String trimmed = reg.trim().toUpperCase();
        if (trimmed.length() > 40) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_REGISTRATION", "Vehicle registration number is too long.");
        }
        return trimmed;
    }

    private RiderDto toDto(Rider r, Instant now) {
        User user = userRepository.findById(r.getUserId()).orElse(null);
        boolean fresh = r.hasFreshLocation(now, offlineAfterSeconds);
        return new RiderDto(
                r.getId(),
                r.getUserId(),
                user != null ? user.getFullName() : "Rider",
                user != null ? user.getEmail() : null,
                user != null ? user.getPhoneNumber() : null,
                r.getVehicleType(),
                r.getVehicleRegistrationNumber(),
                r.getVerificationStatus(),
                r.getAvailabilityStatus(),
                r.effectiveAvailability(now, offlineAfterSeconds),
                r.isDispatchEligible(now, offlineAfterSeconds),
                fresh,
                r.getCurrentLatitude(),
                r.getCurrentLongitude(),
                r.getCurrentAccuracyMeters(),
                r.getCurrentSpeedMps(),
                r.getCurrentHeadingDeg(),
                r.getCurrentLocationAt(),
                r.getLastSeenAt(),
                r.getMaxOrderCapacity(),
                r.getActiveOrderCount(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
