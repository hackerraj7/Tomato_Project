package com.tomato.restaurant.repository;

import com.tomato.restaurant.domain.RestaurantImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RestaurantImageRepository extends JpaRepository<RestaurantImage, UUID> {

    List<RestaurantImage> findByRestaurantIdOrderByDisplayOrderAscCreatedAtDesc(UUID restaurantId);
}
