package com.tomato.restaurant.repository;

import com.tomato.restaurant.domain.RestaurantAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RestaurantAuditLogRepository extends JpaRepository<RestaurantAuditLog, UUID> {

    List<RestaurantAuditLog> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);
}
