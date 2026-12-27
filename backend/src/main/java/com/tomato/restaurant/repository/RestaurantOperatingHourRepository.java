package com.tomato.restaurant.repository;

import com.tomato.restaurant.domain.RestaurantOperatingHour;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RestaurantOperatingHourRepository extends JpaRepository<RestaurantOperatingHour, UUID> {

    List<RestaurantOperatingHour> findByRestaurantId(UUID restaurantId);

    void deleteByRestaurantId(UUID restaurantId);
}
