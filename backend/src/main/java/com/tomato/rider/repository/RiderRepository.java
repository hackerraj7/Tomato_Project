package com.tomato.rider.repository;

import com.tomato.rider.domain.Rider;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.domain.RiderVerificationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RiderRepository extends JpaRepository<Rider, UUID> {

    Optional<Rider> findByUserId(UUID userId);

    boolean existsByUserId(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Rider r WHERE r.id = :id")
    Optional<Rider> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Rider r WHERE r.userId = :userId")
    Optional<Rider> findByUserIdForUpdate(@Param("userId") UUID userId);

    Page<Rider> findByAvailabilityStatus(RiderAvailabilityStatus status, Pageable pageable);

    Page<Rider> findByVerificationStatus(RiderVerificationStatus status, Pageable pageable);

    Page<Rider> findByAvailabilityStatusAndVerificationStatus(
            RiderAvailabilityStatus availabilityStatus,
            RiderVerificationStatus verificationStatus,
            Pageable pageable
    );

    @Query("""
            SELECT r FROM Rider r
            WHERE r.availabilityStatus = :status
              AND r.activeOrderCount < r.maxOrderCapacity
              AND r.lastSeenAt IS NOT NULL
              AND r.lastSeenAt >= :freshSince
            """)
    List<Rider> findFreshEligibleRiders(
            @Param("status") RiderAvailabilityStatus status,
            @Param("freshSince") Instant freshSince
    );
}
