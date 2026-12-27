package com.tomato.dispatch.repository;

import com.tomato.dispatch.domain.DispatchJob;
import com.tomato.dispatch.domain.DispatchJobStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface DispatchJobRepository extends JpaRepository<DispatchJob, UUID> {

    Optional<DispatchJob> findByOrderId(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM DispatchJob j WHERE j.id = :id")
    Optional<DispatchJob> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT j FROM DispatchJob j WHERE j.orderId = :orderId")
    Optional<DispatchJob> findByOrderIdForUpdate(@Param("orderId") UUID orderId);

    Page<DispatchJob> findByStatus(DispatchJobStatus status, Pageable pageable);

    long countByStatus(DispatchJobStatus status);
}
