package com.tomato.menu.repository;

import com.tomato.menu.domain.MenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuItemRepository extends JpaRepository<MenuItem, UUID>, JpaSpecificationExecutor<MenuItem> {

    Optional<MenuItem> findByIdAndRestaurantId(UUID id, UUID restaurantId);

    boolean existsByRestaurantIdAndSlug(UUID restaurantId, String slug);

    long countByCategoryId(UUID categoryId);

    long countByRestaurantId(UUID restaurantId);

    long countByRestaurantIdAndAvailableTrueAndActiveTrue(UUID restaurantId);

    long countByRestaurantIdAndAvailableFalseAndActiveTrue(UUID restaurantId);

    List<MenuItem> findByRestaurantIdAndActiveTrueOrderByDisplayOrderAscItemNameAsc(UUID restaurantId);
}
