package com.tomato.dispatch.repository;

import com.tomato.dispatch.domain.AssignmentStatus;
import com.tomato.dispatch.domain.RiderAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface RiderAssignmentRepository extends JpaRepository<RiderAssignment, UUID> {

    Optional<RiderAssignment> findByOrderIdAndStatus(UUID orderId, AssignmentStatus status);

    boolean existsByOrderIdAndStatus(UUID orderId, AssignmentStatus status);

    Optional<RiderAssignment> findFirstByOrderIdOrderByAssignedAtDesc(UUID orderId);
}
