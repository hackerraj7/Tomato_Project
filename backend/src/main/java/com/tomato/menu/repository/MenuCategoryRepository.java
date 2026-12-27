package com.tomato.menu.repository;

import com.tomato.menu.domain.MenuCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MenuCategoryRepository extends JpaRepository<MenuCategory, UUID> {

    List<MenuCategory> findByRestaurantIdOrderByDisplayOrderAscCategoryNameAsc(UUID restaurantId);

    List<MenuCategory> findByRestaurantIdAndActiveTrueOrderByDisplayOrderAscCategoryNameAsc(UUID restaurantId);

    Optional<MenuCategory> findByIdAndRestaurantId(UUID id, UUID restaurantId);

    boolean existsByRestaurantIdAndCategoryNameIgnoreCase(UUID restaurantId, String categoryName);

    boolean existsByRestaurantIdAndCategoryNameIgnoreCaseAndIdNot(UUID restaurantId, String categoryName, UUID id);

    long countByRestaurantId(UUID restaurantId);
}
