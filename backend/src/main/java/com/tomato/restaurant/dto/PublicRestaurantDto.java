package com.tomato.restaurant.dto;

import com.tomato.restaurant.domain.Restaurant;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Public storefront projection — never exposes ownerUserId, internal approval notes, or admin metadata.
 */
public record PublicRestaurantDto(
        UUID id,
        String restaurantName,
        String slug,
        String description,
        String addressLine,
        String city,
        String state,
        Double latitude,
        Double longitude,
        List<String> cuisineTypes,
        int averagePreparationMinutes,
        BigDecimal minimumOrderAmount,
        String restaurantImageUrl,
        String bannerImageUrl,
        boolean isOpen
) {
    public static PublicRestaurantDto from(Restaurant r) {
        List<String> cuisines = r.getCuisineTypes() == null || r.getCuisineTypes().isBlank()
                ? List.of()
                : Arrays.stream(r.getCuisineTypes().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
        return new PublicRestaurantDto(
                r.getId(),
                r.getRestaurantName(),
                r.getSlug(),
                r.getDescription(),
                r.getAddressLine(),
                r.getCity(),
                r.getState(),
                r.getLatitude(),
                r.getLongitude(),
                cuisines,
                r.getAveragePreparationMinutes(),
                r.getMinimumOrderAmount(),
                r.getRestaurantImageUrl(),
                r.getBannerImageUrl(),
                r.isOpen()
        );
    }
}
