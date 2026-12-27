package com.tomato.order.repository;

import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findByIdAndCustomerId(UUID id, UUID customerId);

    Optional<Order> findByIdAndRestaurantId(UUID id, UUID restaurantId);

    Optional<Order> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    Page<Order> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    Page<Order> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId, Pageable pageable);

    Page<Order> findByRestaurantIdAndStatusInOrderByCreatedAtDesc(
            UUID restaurantId,
            Collection<OrderStatus> statuses,
            Pageable pageable
    );

    Page<Order> findByAssignedRiderIdOrderByCreatedAtDesc(UUID riderId, Pageable pageable);

    @Query("""
            SELECT o FROM Order o
            WHERE o.assignedRiderId = :riderId
              AND o.status NOT IN (com.tomato.order.domain.OrderStatus.DELIVERED,
                                   com.tomato.order.domain.OrderStatus.CANCELLED,
                                   com.tomato.order.domain.OrderStatus.REJECTED)
            """)
    List<Order> findActiveAssignedOrdersForRider(@Param("riderId") UUID riderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.restaurantId = :restaurantId")
    Optional<Order> findByIdAndRestaurantIdForUpdate(
            @Param("id") UUID id,
            @Param("restaurantId") UUID restaurantId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.customerId = :customerId")
    Optional<Order> findByIdAndCustomerIdForUpdate(
            @Param("id") UUID id,
            @Param("customerId") UUID customerId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") UUID id);
}
