package com.tomato.dispatch.service;

import com.tomato.auth.domain.User;
import com.tomato.auth.repository.UserRepository;
import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.dispatch.config.DispatchProperties;
import com.tomato.dispatch.domain.AssignmentStatus;
import com.tomato.dispatch.domain.DispatchAttempt;
import com.tomato.dispatch.domain.DispatchAttemptOutcome;
import com.tomato.dispatch.domain.DispatchJob;
import com.tomato.dispatch.domain.DispatchJobStatus;
import com.tomato.dispatch.domain.DispatchOutbox;
import com.tomato.dispatch.domain.OfferStatus;
import com.tomato.dispatch.domain.OutboxStatus;
import com.tomato.dispatch.domain.RiderAssignment;
import com.tomato.dispatch.domain.RiderOffer;
import com.tomato.dispatch.queue.DispatchStreamPublisher;
import com.tomato.dispatch.repository.DispatchAttemptRepository;
import com.tomato.dispatch.repository.DispatchJobRepository;
import com.tomato.dispatch.repository.DispatchOutboxRepository;
import com.tomato.dispatch.repository.RiderAssignmentRepository;
import com.tomato.dispatch.repository.RiderOfferRepository;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.repository.OrderRepository;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.rider.cache.RiderLocationCache;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.domain.RiderVerificationStatus;
import com.tomato.rider.repository.RiderRepository;
import com.tomato.tracking.service.OrderTrackingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class DispatchService {

    private static final Logger log = LoggerFactory.getLogger(DispatchService.class);

    public record OfferViewDto(
            UUID offer_id,
            UUID order_id,
            String order_number,
            String restaurant_name,
            double distance_meters,
            OfferStatus status,
            Instant created_at,
            Instant expires_at,
            long remaining_seconds
    ) {
    }

    public record OffersResponse(List<OfferViewDto> offers) {
    }

    public record AcceptOfferResult(
            UUID assignment_id,
            UUID offer_id,
            UUID order_id,
            UUID rider_id,
            OrderStatus order_status,
            AssignmentStatus assignment_status,
            int rider_active_orders,
            int rider_max_capacity,
            RiderAvailabilityStatus rider_availability,
            Instant assigned_at
    ) {
    }

    public record RestaurantDispatchStatusDto(
            UUID orderId,
            UUID dispatchJobId,
            DispatchJobStatus status,
            int attemptCount,
            double searchRadiusMeters,
            UUID assignedRiderId,
            String assignedRiderName,
            String assignedRiderVehicle,
            Instant updatedAt,
            String lastError
    ) {
    }

    public record DispatchMetricsDto(
            long pendingJobs,
            long searchingJobs,
            long offeredJobs,
            long assignedJobs,
            long exhaustedJobs,
            long cancelledJobs,
            long offersAccepted,
            long offersDeclined,
            long offersExpired
    ) {
    }

    public record DispatchAttemptDto(
            UUID id,
            UUID riderId,
            Double distanceMeters,
            DispatchAttemptOutcome outcome,
            String reason,
            Instant createdAt
    ) {
        static DispatchAttemptDto from(DispatchAttempt a) {
            return new DispatchAttemptDto(a.getId(), a.getRiderId(), a.getDistanceMeters(), a.getOutcome(), a.getReason(), a.getCreatedAt());
        }
    }

    public record DispatchJobDetailDto(
            UUID id,
            UUID orderId,
            DispatchJobStatus status,
            int attemptCount,
            double searchRadiusMeters,
            String lastError,
            Instant createdAt,
            Instant updatedAt,
            List<DispatchAttemptDto> attempts,
            List<OfferViewDto> offers
    ) {
    }

    private record Candidate(Rider rider, double distanceMeters) {
    }

    private final DispatchProperties props;
    private final DispatchOutboxRepository outboxRepository;
    private final DispatchJobRepository jobRepository;
    private final RiderOfferRepository offerRepository;
    private final RiderAssignmentRepository assignmentRepository;
    private final DispatchAttemptRepository attemptRepository;
    private final OrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final UserRepository userRepository;
    private final RiderLocationCache locationCache;
    private final DispatchStreamPublisher streamPublisher;
    private final OrderTrackingService trackingService;

    public DispatchService(
            DispatchProperties props,
            DispatchOutboxRepository outboxRepository,
            DispatchJobRepository jobRepository,
            RiderOfferRepository offerRepository,
            RiderAssignmentRepository assignmentRepository,
            DispatchAttemptRepository attemptRepository,
            OrderRepository orderRepository,
            RestaurantRepository restaurantRepository,
            RiderRepository riderRepository,
            UserRepository userRepository,
            RiderLocationCache locationCache,
            DispatchStreamPublisher streamPublisher,
            OrderTrackingService trackingService
    ) {
        this.props = props;
        this.outboxRepository = outboxRepository;
        this.jobRepository = jobRepository;
        this.offerRepository = offerRepository;
        this.assignmentRepository = assignmentRepository;
        this.attemptRepository = attemptRepository;
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.userRepository = userRepository;
        this.locationCache = locationCache;
        this.streamPublisher = streamPublisher;
        this.trackingService = trackingService;
    }

    // --- Transactional Outbox Creation ---

    @Transactional
    public void enqueueReadyOrderOutbox(Order order) {
        if (outboxRepository.existsByOrderIdAndEventType(order.getId(), "ORDER_READY")) {
            return;
        }
        String payload = "{\"orderId\":\"" + order.getId()
                + "\",\"orderNumber\":\"" + order.getOrderNumber()
                + "\",\"restaurantId\":\"" + order.getRestaurantId() + "\"}";
        outboxRepository.save(new DispatchOutbox("ORDER_READY", order.getId(), payload));
        log.info("Queued transactional dispatch outbox event for order={}", order.getOrderNumber());
    }

    /**
     * Publishes pending/failed outbox entries to Redis Streams and executes dispatch matching.
     * Safe against duplicate messages and worker restarts.
     */
    @Transactional
    public int processPendingOutbox() {
        List<DispatchOutbox> batch = outboxRepository.findTop50ByStatusInOrderByCreatedAtAsc(
                List.of(OutboxStatus.PENDING, OutboxStatus.FAILED)
        );
        int processed = 0;
        for (DispatchOutbox entry : batch) {
            try {
                streamPublisher.publishReadyOrder(entry.getId(), entry.getOrderId(), entry.getPayloadJson());
                entry.markPublished(Instant.now());
                outboxRepository.save(entry);
                dispatchOrder(entry.getOrderId());
                processed++;
            } catch (Exception ex) {
                log.warn("Outbox dispatch publish failed id={} orderId={} retry={}: {}",
                        entry.getId(), entry.getOrderId(), entry.getRetryCount() + 1, ex.getMessage());
                entry.recordFailure(ex.getMessage(), props.maxOutboxRetries());
                outboxRepository.save(entry);
            }
        }
        return processed;
    }

    /**
     * Idempotently dispatches a READY, unassigned order to the single closest eligible rider.
     */
    @Transactional
    public DispatchJob dispatchOrder(UUID orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        DispatchJob job = jobRepository.findByOrderIdForUpdate(orderId)
                .orElseGet(() -> {
                    try {
                        return jobRepository.saveAndFlush(new DispatchJob(orderId, props.initialRadiusMeters()));
                    } catch (DataIntegrityViolationException ex) {
                        return jobRepository.findByOrderIdForUpdate(orderId).orElseThrow(() -> ex);
                    }
                });

        // Terminal / already assigned guards
        if (job.getStatus() == DispatchJobStatus.ASSIGNED || job.getStatus() == DispatchJobStatus.CANCELLED) {
            return job;
        }
        if (order.getStatus() != OrderStatus.READY || order.getAssignedRiderId() != null) {
            if (order.getStatus() == OrderStatus.CANCELLED) {
                job.markCancelled("Order was cancelled before assignment");
            } else if (order.getAssignedRiderId() != null) {
                job.markAssigned();
            }
            return jobRepository.saveAndFlush(job);
        }

        // Enforce at most ONE active PENDING offer per order
        var existingOffer = offerRepository.findByOrderIdAndStatus(orderId, OfferStatus.PENDING);
        if (existingOffer.isPresent()) {
            return job;
        }

        if (job.getAttemptCount() >= props.maxAttempts()) {
            job.markExhausted("Maximum dispatch attempts reached (" + props.maxAttempts() + ")");
            attemptRepository.save(new DispatchAttempt(
                    job.getId(), orderId, null, null, DispatchAttemptOutcome.NO_RIDER_FOUND,
                    "Dispatch retry limit reached"
            ));
            log.warn("Dispatch EXHAUSTED orderId={} attempts={}", orderId, job.getAttemptCount());
            return jobRepository.saveAndFlush(job);
        }

        Restaurant restaurant = restaurantRepository.findById(order.getRestaurantId()).orElse(null);
        Instant now = Instant.now();
        long startNanos = System.nanoTime();

        Candidate selected = null;
        double usedRadius = props.initialRadiusMeters();

        for (double radius = props.initialRadiusMeters(); radius <= props.maxRadiusMeters(); radius += props.radiusStepMeters()) {
            usedRadius = radius;
            selected = findBestEligibleCandidate(job.getId(), restaurant, radius, now);
            if (selected != null) break;
        }

        long searchMs = (System.nanoTime() - startNanos) / 1_000_000L;
        job.markSearching(usedRadius);

        if (selected == null) {
            attemptRepository.save(new DispatchAttempt(
                    job.getId(), orderId, null, usedRadius, DispatchAttemptOutcome.NO_RIDER_FOUND,
                    "No eligible rider found within " + (int) usedRadius + "m"
            ));
            if (job.getAttemptCount() >= props.maxAttempts()) {
                job.markExhausted("No eligible rider available within " + (int) props.maxRadiusMeters() + "m");
            } else {
                job.markExhausted("No eligible rider found (searchMs=" + searchMs + ")");
            }
            log.info("Dispatch no candidate orderId={} radius={}m searchMs={}ms", orderId, usedRadius, searchMs);
            return jobRepository.saveAndFlush(job);
        }

        Instant expiresAt = now.plusSeconds(props.offerTimeoutSeconds());
        RiderOffer offer = offerRepository.saveAndFlush(new RiderOffer(
                job.getId(),
                orderId,
                selected.rider().getId(),
                selected.distanceMeters(),
                now,
                expiresAt
        ));

        job.markOffered(usedRadius);
        DispatchJob savedJob = jobRepository.saveAndFlush(job);

        attemptRepository.save(new DispatchAttempt(
                job.getId(),
                orderId,
                selected.rider().getId(),
                selected.distanceMeters(),
                DispatchAttemptOutcome.OFFERED,
                "Offered to closest eligible rider (expires in " + props.offerTimeoutSeconds() + "s)"
        ));

        log.info("Dispatch OFFERED orderId={} offerId={} riderId={} dist={}m searchMs={}ms",
                orderId, offer.getId(), selected.rider().getId(), Math.round(selected.distanceMeters()), searchMs);
        return savedJob;
    }

    private Candidate findBestEligibleCandidate(
            UUID dispatchJobId,
            Restaurant restaurant,
            double radiusMeters,
            Instant now
    ) {
        Instant freshSince = now.minusSeconds(props.locationMaxAgeSeconds());
        List<Rider> candidates = riderRepository.findFreshEligibleRiders(RiderAvailabilityStatus.AVAILABLE, freshSince);

        boolean hasRestCoords = restaurant != null
                && restaurant.getLatitude() != null
                && restaurant.getLongitude() != null;

        return candidates.stream()
                .filter(r -> !props.requireVerifiedRider() || r.getVerificationStatus() == RiderVerificationStatus.VERIFIED)
                .filter(Rider::hasRemainingCapacity)
                .filter(r -> r.getCurrentLatitude() != null && r.getCurrentLongitude() != null)
                .filter(r -> !offerRepository.existsByDispatchJobIdAndRiderId(dispatchJobId, r.getId()))
                .map(r -> {
                    double dist = hasRestCoords
                            ? GeoDistance.haversineMeters(
                                    restaurant.getLatitude(), restaurant.getLongitude(),
                                    r.getCurrentLatitude(), r.getCurrentLongitude())
                            : 0.0;
                    return new Candidate(r, dist);
                })
                .filter(c -> !hasRestCoords || c.distanceMeters() <= radiusMeters)
                .min(Comparator
                        .comparingDouble(Candidate::distanceMeters)
                        .thenComparingInt(c -> c.rider().getActiveOrderCount())
                        .thenComparing(c -> c.rider().getId()))
                .orElse(null);
    }

    // --- Rider Offer APIs ---

    @Transactional(readOnly = true)
    public OffersResponse getRiderPendingOffers(UUID authenticatedUserId, UUID pathRiderId) {
        Rider rider = requireOwnedRider(authenticatedUserId, pathRiderId);
        Instant now = Instant.now();

        List<OfferViewDto> offers = offerRepository
                .findByRiderIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(rider.getId(), OfferStatus.PENDING, now)
                .stream()
                .map(o -> toOfferView(o, now))
                .toList();

        return new OffersResponse(offers);
    }

    /**
     * Atomic offer acceptance with fixed lock ordering to prevent deadlocks and double assignment:
     * 1. Rider  2. Offer  3. Order  4. DispatchJob
     */
    @Transactional
    public AcceptOfferResult acceptOffer(UUID authenticatedUserId, UUID pathRiderId, UUID offerId) {
        // 1. Lock rider first (prevents shared->exclusive deadlock and exceeding maxOrderCapacity under concurrent accepts)
        Rider rider = riderRepository.findByIdForUpdate(pathRiderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", pathRiderId));
        if (!rider.getUserId().equals(authenticatedUserId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Not authorized to accept this offer.");
        }

        // 2. Lock offer
        RiderOffer offer = offerRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer", offerId));
        if (!offer.getRiderId().equals(rider.getId())) {
            throw new AppException(HttpStatus.FORBIDDEN, "FORBIDDEN", "This offer does not belong to you.");
        }

        Instant now = Instant.now();

        if (offer.getStatus() != OfferStatus.PENDING) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "OFFER_NOT_AVAILABLE",
                    "Offer is no longer pending (status: " + offer.getStatus() + ")."
            );
        }
        if (offer.isExpiredAt(now)) {
            offer.markExpired(now);
            offerRepository.saveAndFlush(offer);
            attemptRepository.save(new DispatchAttempt(
                    offer.getDispatchJobId(), offer.getOrderId(), rider.getId(),
                    offer.getDistanceMeters(), DispatchAttemptOutcome.EXPIRED, "Offer expired before accept"
            ));
            throw new AppException(HttpStatus.CONFLICT, "OFFER_EXPIRED", "This delivery offer has expired.");
        }

        // 3. Lock order
        Order order = orderRepository.findByIdForUpdate(offer.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", offer.getOrderId()));

        if (order.getStatus() != OrderStatus.READY) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_NOT_READY",
                    "Order is no longer READY for assignment (status: " + order.getStatus() + ")."
            );
        }
        if (order.getAssignedRiderId() != null
                || assignmentRepository.existsByOrderIdAndStatus(order.getId(), AssignmentStatus.ACTIVE)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_ALREADY_ASSIGNED",
                    "This order has already been assigned to another rider."
            );
        }

        // 4. Verify rider eligibility and capacity
        if (rider.getAvailabilityStatus() == RiderAvailabilityStatus.SUSPENDED
                || rider.getAvailabilityStatus() == RiderAvailabilityStatus.OFFLINE) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "RIDER_UNAVAILABLE",
                    "You must be online to accept a delivery offer."
            );
        }
        if (!rider.hasRemainingCapacity()) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "RIDER_CAPACITY_EXCEEDED",
                    "You have reached your maximum active order capacity."
            );
        }

        // 5. Lock dispatch job
        DispatchJob job = jobRepository.findByIdForUpdate(offer.getDispatchJobId())
                .orElseThrow(() -> new ResourceNotFoundException("DispatchJob", offer.getDispatchJobId()));

        // Atomic assignment & capacity update (order remains READY — pickup is a later rider action)
        offer.markAccepted(now);
        offerRepository.saveAndFlush(offer);

        RiderAssignment assignment = assignmentRepository.saveAndFlush(
                new RiderAssignment(order.getId(), rider.getId(), now)
        );

        order.setAssignedRiderId(rider.getId());
        orderRepository.saveAndFlush(order);

        rider.incrementActiveOrders();
        Rider savedRider = riderRepository.saveAndFlush(rider);
        if (!savedRider.hasRemainingCapacity()) {
            locationCache.removeFromActiveGeo(savedRider.getId());
        }

        job.markAssigned();
        jobRepository.saveAndFlush(job);

        attemptRepository.save(new DispatchAttempt(
                job.getId(), order.getId(), rider.getId(),
                offer.getDistanceMeters(), DispatchAttemptOutcome.ACCEPTED, "Accepted by rider"
        ));

        trackingService.publishRiderAssigned(order.getId(), savedRider);

        log.info("Order ASSIGNED atomically orderId={} riderId={} assignmentId={} activeOrders={}/{}",
                order.getId(), savedRider.getId(), assignment.getId(),
                savedRider.getActiveOrderCount(), savedRider.getMaxOrderCapacity());

        return new AcceptOfferResult(
                assignment.getId(),
                offer.getId(),
                order.getId(),
                savedRider.getId(),
                order.getStatus(),
                assignment.getStatus(),
                savedRider.getActiveOrderCount(),
                savedRider.getMaxOrderCapacity(),
                savedRider.getAvailabilityStatus(),
                assignment.getAssignedAt()
        );
    }

    @Transactional
    public OfferViewDto declineOffer(UUID authenticatedUserId, UUID pathRiderId, UUID offerId) {
        Rider rider = requireOwnedRider(authenticatedUserId, pathRiderId);
        RiderOffer offer = offerRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer", offerId));

        if (!offer.getRiderId().equals(rider.getId())) {
            throw new AppException(HttpStatus.FORBIDDEN, "FORBIDDEN", "This offer does not belong to you.");
        }
        if (offer.getStatus() != OfferStatus.PENDING) {
            throw new AppException(HttpStatus.CONFLICT, "OFFER_NOT_AVAILABLE", "Offer is already " + offer.getStatus() + ".");
        }

        Instant now = Instant.now();
        offer.markDeclined(now);
        offerRepository.saveAndFlush(offer);

        attemptRepository.save(new DispatchAttempt(
                offer.getDispatchJobId(), offer.getOrderId(), rider.getId(),
                offer.getDistanceMeters(), DispatchAttemptOutcome.DECLINED, "Declined by rider"
        ));

        // Immediately try the next eligible candidate
        dispatchOrder(offer.getOrderId());

        return toOfferView(offer, now);
    }

    // --- Offer Expiry Worker ---

    @Transactional
    public int expireStaleOffers() {
        Instant now = Instant.now();
        List<RiderOffer> expired = offerRepository
                .findByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(OfferStatus.PENDING, now);
        int count = 0;

        for (RiderOffer candidate : expired) {
            RiderOffer locked = offerRepository.findByIdForUpdate(candidate.getId()).orElse(null);
            if (locked == null || locked.getStatus() != OfferStatus.PENDING || !locked.isExpiredAt(now)) {
                continue;
            }
            locked.markExpired(now);
            offerRepository.saveAndFlush(locked);
            attemptRepository.save(new DispatchAttempt(
                    locked.getDispatchJobId(), locked.getOrderId(), locked.getRiderId(),
                    locked.getDistanceMeters(), DispatchAttemptOutcome.EXPIRED, "Offer timed out after " + props.offerTimeoutSeconds() + "s"
            ));
            count++;
            // Re-dispatch to next eligible rider
            dispatchOrder(locked.getOrderId());
        }
        return count;
    }

    // --- Lifecycle Hooks (Cancellation & Completion) ---

    @Transactional
    public void cancelDispatchForOrder(UUID orderId, String reason) {
        Instant now = Instant.now();
        jobRepository.findByOrderIdForUpdate(orderId).ifPresent(job -> {
            if (job.getStatus() != DispatchJobStatus.ASSIGNED && job.getStatus() != DispatchJobStatus.CANCELLED) {
                job.markCancelled(reason);
                jobRepository.save(job);
            }
        });
        offerRepository.findByOrderIdAndStatus(orderId, OfferStatus.PENDING).ifPresent(offer -> {
            offer.markCancelled(now);
            offerRepository.save(offer);
            attemptRepository.save(new DispatchAttempt(
                    offer.getDispatchJobId(), orderId, offer.getRiderId(),
                    offer.getDistanceMeters(), DispatchAttemptOutcome.CANCELLED, reason
            ));
        });
        assignmentRepository.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE).ifPresent(assignment -> {
            assignment.markCancelled(now);
            assignmentRepository.save(assignment);
            riderRepository.findByIdForUpdate(assignment.getRiderId()).ifPresent(rider -> {
                rider.decrementActiveOrders(now, props.locationMaxAgeSeconds());
                riderRepository.save(rider);
            });
        });
    }

    @Transactional
    public void completeAssignmentForOrder(UUID orderId) {
        Instant now = Instant.now();
        assignmentRepository.findByOrderIdAndStatus(orderId, AssignmentStatus.ACTIVE).ifPresent(assignment -> {
            assignment.markCompleted(now);
            assignmentRepository.save(assignment);
            riderRepository.findByIdForUpdate(assignment.getRiderId()).ifPresent(rider -> {
                rider.decrementActiveOrders(now, props.locationMaxAgeSeconds());
                riderRepository.save(rider);
            });
        });
    }

    // --- Restaurant & Admin Visibility ---

    @Transactional(readOnly = true)
    public RestaurantDispatchStatusDto getRestaurantOrderDispatchStatus(UUID ownerUserId, UUID orderId) {
        Restaurant restaurant = restaurantRepository.findByOwnerUserId(ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant for user", ownerUserId));
        Order order = orderRepository.findByIdAndRestaurantId(orderId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        DispatchJob job = jobRepository.findByOrderId(orderId).orElse(null);
        if (job == null) {
            return new RestaurantDispatchStatusDto(
                    order.getId(), null, DispatchJobStatus.PENDING, 0, props.initialRadiusMeters(),
                    order.getAssignedRiderId(), null, null, order.getUpdatedAt(), null
            );
        }

        String riderName = null;
        String riderVehicle = null;
        if (order.getAssignedRiderId() != null) {
            Rider rider = riderRepository.findById(order.getAssignedRiderId()).orElse(null);
            if (rider != null) {
                riderVehicle = rider.getVehicleType().name() + " · " + rider.getVehicleRegistrationNumber();
                User u = userRepository.findById(rider.getUserId()).orElse(null);
                riderName = u != null ? u.getFullName() : "Assigned Rider";
            }
        }

        return new RestaurantDispatchStatusDto(
                order.getId(),
                job.getId(),
                job.getStatus(),
                job.getAttemptCount(),
                job.getSearchRadiusMeters(),
                order.getAssignedRiderId(),
                riderName,
                riderVehicle,
                job.getUpdatedAt(),
                job.getLastError()
        );
    }

    @Transactional(readOnly = true)
    public DispatchMetricsDto getMetrics() {
        return new DispatchMetricsDto(
                jobRepository.countByStatus(DispatchJobStatus.PENDING),
                jobRepository.countByStatus(DispatchJobStatus.SEARCHING),
                jobRepository.countByStatus(DispatchJobStatus.OFFERED),
                jobRepository.countByStatus(DispatchJobStatus.ASSIGNED),
                jobRepository.countByStatus(DispatchJobStatus.EXHAUSTED),
                jobRepository.countByStatus(DispatchJobStatus.CANCELLED),
                offerRepository.countByStatus(OfferStatus.ACCEPTED),
                offerRepository.countByStatus(OfferStatus.DECLINED),
                offerRepository.countByStatus(OfferStatus.EXPIRED)
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<DispatchJobDetailDto> listJobsForAdmin(DispatchJobStatus status, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(50, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "updatedAt")
        );
        Page<DispatchJob> jobs = status != null
                ? jobRepository.findByStatus(status, pageable)
                : jobRepository.findAll(pageable);
        Instant now = Instant.now();
        return PageResponse.from(jobs.map(j -> toJobDetail(j, now)));
    }

    @Transactional(readOnly = true)
    public DispatchJobDetailDto getJobDetailForAdmin(UUID jobId) {
        DispatchJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("DispatchJob", jobId));
        return toJobDetail(job, Instant.now());
    }

    @Transactional
    public void retryOutboxEvent(UUID outboxId) {
        DispatchOutbox outbox = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new ResourceNotFoundException("DispatchOutbox", outboxId));
        outbox.resetForRetry();
        outboxRepository.saveAndFlush(outbox);
        processPendingOutbox();
    }

    /**
     * Safely resets an EXHAUSTED/PENDING dispatch job and immediately retries automatic rider matching.
     * Preserves strict 60s GPS freshness and zero-double-assignment guarantees.
     */
    @Transactional
    public DispatchJob retryDispatchForOrder(UUID orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        if (order.getStatus() != OrderStatus.READY) {
            throw new AppException(HttpStatus.CONFLICT, "ORDER_NOT_READY", "Only READY orders can be re-dispatched.");
        }
        if (order.getAssignedRiderId() != null) {
            throw new AppException(HttpStatus.CONFLICT, "ORDER_ALREADY_ASSIGNED", "Order is already assigned to a rider.");
        }
        jobRepository.findByOrderIdForUpdate(orderId).ifPresent(job -> {
            if (job.getStatus() == DispatchJobStatus.EXHAUSTED || job.getStatus() == DispatchJobStatus.SEARCHING) {
                job.resetForRetry();
                jobRepository.saveAndFlush(job);
            }
        });
        return dispatchOrder(orderId);
    }

    /**
     * Atomic Admin manual rider assignment fallback for EXHAUSTED or stuck READY orders.
     * Uses the exact same deadlock-safe pessimistic lock ordering as acceptOffer:
     * 1. Rider  2. Order  3. DispatchJob
     * Guarantees zero double assignment and never exceeds rider carrying capacity.
     */
    @Transactional
    public AcceptOfferResult assignRiderManually(UUID orderId, UUID riderId, UUID adminUserId) {
        // 1. Lock rider first (prevents concurrent capacity overflow)
        Rider rider = riderRepository.findByIdForUpdate(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", riderId));

        if (rider.getVerificationStatus() != RiderVerificationStatus.VERIFIED) {
            throw new AppException(HttpStatus.CONFLICT, "RIDER_NOT_VERIFIED", "Only verified riders can be assigned orders.");
        }
        if (rider.getAvailabilityStatus() == RiderAvailabilityStatus.SUSPENDED) {
            throw new AppException(HttpStatus.CONFLICT, "RIDER_SUSPENDED", "Suspended riders cannot be assigned orders.");
        }
        if (!rider.hasRemainingCapacity()) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "RIDER_CAPACITY_EXCEEDED",
                    "Selected rider has reached maximum active order capacity (" + rider.getMaxOrderCapacity() + ")."
            );
        }

        // 2. Lock order
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        if (order.getStatus() != OrderStatus.READY) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_NOT_READY",
                    "Only READY orders can be assigned to a rider (current status: " + order.getStatus() + ")."
            );
        }
        if (order.getAssignedRiderId() != null
                || assignmentRepository.existsByOrderIdAndStatus(order.getId(), AssignmentStatus.ACTIVE)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_ALREADY_ASSIGNED",
                    "This order is already assigned to a rider."
            );
        }

        Instant now = Instant.now();

        // 3. Cancel any stale PENDING offer on this order so no rider can later clash on accept
        offerRepository.findByOrderIdAndStatus(order.getId(), OfferStatus.PENDING).ifPresent(pendingOffer -> {
            pendingOffer.markCancelled(now);
            offerRepository.saveAndFlush(pendingOffer);
            attemptRepository.save(new DispatchAttempt(
                    pendingOffer.getDispatchJobId(), order.getId(), pendingOffer.getRiderId(),
                    pendingOffer.getDistanceMeters(), DispatchAttemptOutcome.CANCELLED,
                    "Superseded by admin manual assignment"
            ));
        });

        // 4. Lock or create dispatch job
        DispatchJob job = jobRepository.findByOrderIdForUpdate(order.getId())
                .orElseGet(() -> jobRepository.saveAndFlush(new DispatchJob(order.getId(), props.initialRadiusMeters())));

        // 5. Atomically create assignment, assign order, increment rider load, mark job ASSIGNED
        RiderAssignment assignment = assignmentRepository.saveAndFlush(
                new RiderAssignment(order.getId(), rider.getId(), now)
        );

        order.setAssignedRiderId(rider.getId());
        orderRepository.saveAndFlush(order);

        rider.incrementActiveOrders();
        Rider savedRider = riderRepository.saveAndFlush(rider);
        if (!savedRider.hasRemainingCapacity()) {
            locationCache.removeFromActiveGeo(savedRider.getId());
        }

        job.markAssigned();
        jobRepository.saveAndFlush(job);

        attemptRepository.save(new DispatchAttempt(
                job.getId(), order.getId(), savedRider.getId(), null,
                DispatchAttemptOutcome.ACCEPTED,
                "Manually assigned by admin (" + adminUserId + ")"
        ));

        trackingService.publishRiderAssigned(order.getId(), savedRider);

        log.info("Order ASSIGNED manually by admin={} orderId={} riderId={} activeOrders={}/{}",
                adminUserId, order.getId(), savedRider.getId(),
                savedRider.getActiveOrderCount(), savedRider.getMaxOrderCapacity());

        return new AcceptOfferResult(
                assignment.getId(),
                null,
                order.getId(),
                savedRider.getId(),
                order.getStatus(),
                assignment.getStatus(),
                savedRider.getActiveOrderCount(),
                savedRider.getMaxOrderCapacity(),
                savedRider.getAvailabilityStatus(),
                assignment.getAssignedAt()
        );
    }

    private DispatchJobDetailDto toJobDetail(DispatchJob job, Instant now) {
        List<DispatchAttemptDto> attempts = attemptRepository.findByDispatchJobIdOrderByCreatedAtAsc(job.getId())
                .stream().map(DispatchAttemptDto::from).toList();
        List<OfferViewDto> offers = offerRepository.findByDispatchJobIdOrderByCreatedAtDesc(job.getId())
                .stream().map(o -> toOfferView(o, now)).toList();
        return new DispatchJobDetailDto(
                job.getId(), job.getOrderId(), job.getStatus(), job.getAttemptCount(),
                job.getSearchRadiusMeters(), job.getLastError(), job.getCreatedAt(), job.getUpdatedAt(),
                attempts, offers
        );
    }

    private OfferViewDto toOfferView(RiderOffer o, Instant now) {
        Order order = orderRepository.findById(o.getOrderId()).orElse(null);
        String restName = "Restaurant";
        if (order != null) {
            restName = restaurantRepository.findById(order.getRestaurantId())
                    .map(Restaurant::getRestaurantName).orElse("Restaurant");
        }
        long remaining = o.getStatus() == OfferStatus.PENDING
                ? Math.max(0, Duration.between(now, o.getExpiresAt()).getSeconds())
                : 0;
        return new OfferViewDto(
                o.getId(),
                o.getOrderId(),
                order != null ? order.getOrderNumber() : "",
                restName,
                o.getDistanceMeters(),
                o.getStatus(),
                o.getCreatedAt(),
                o.getExpiresAt(),
                remaining
        );
    }

    private Rider requireOwnedRider(UUID authenticatedUserId, UUID pathRiderId) {
        Rider rider = riderRepository.findById(pathRiderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider", pathRiderId));
        if (!rider.getUserId().equals(authenticatedUserId)) {
            throw new AppException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not permitted to access another rider's offers.");
        }
        return rider;
    }
}
