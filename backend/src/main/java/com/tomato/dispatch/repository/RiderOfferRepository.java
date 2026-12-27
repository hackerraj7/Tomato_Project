package com.tomato.dispatch.repository;

import com.tomato.dispatch.domain.OfferStatus;
import com.tomato.dispatch.domain.RiderOffer;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderOfferRepository extends JpaRepository<RiderOffer, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM RiderOffer o WHERE o.id = :id")
    Optional<RiderOffer> findByIdForUpdate(@Param("id") UUID id);

    Optional<RiderOffer> findByOrderIdAndStatus(UUID orderId, OfferStatus status);

    List<RiderOffer> findByRiderIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
            UUID riderId,
            OfferStatus status,
            Instant now
    );

    List<RiderOffer> findByStatusAndExpiresAtLessThanEqualOrderByExpiresAtAsc(
            OfferStatus status,
            Instant now
    );

    List<RiderOffer> findByDispatchJobIdOrderByCreatedAtDesc(UUID dispatchJobId);

    List<RiderOffer> findByOrderId(UUID orderId);

    boolean existsByDispatchJobIdAndRiderId(UUID dispatchJobId, UUID riderId);

    long countByStatus(OfferStatus status);
}
