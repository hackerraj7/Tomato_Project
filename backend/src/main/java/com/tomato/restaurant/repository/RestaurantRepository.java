package com.tomato.restaurant.repository;

import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface RestaurantRepository extends JpaRepository<Restaurant, UUID>, JpaSpecificationExecutor<Restaurant> {

    Optional<Restaurant> findByOwnerUserId(UUID ownerUserId);

    boolean existsByOwnerUserId(UUID ownerUserId);

    boolean existsBySlug(String slug);

    Optional<Restaurant> findByIdAndApprovalStatusAndActiveTrue(UUID id, ApprovalStatus status);

    Page<Restaurant> findByApprovalStatusAndActiveTrue(ApprovalStatus status, Pageable pageable);
}
