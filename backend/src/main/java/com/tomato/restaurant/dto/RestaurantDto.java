package com.tomato.restaurant.dto;

import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public record RestaurantDto(
        UUID id,
        UUID ownerUserId,
        String restaurantName,
        String slug,
        String description,
        String email,
        String phoneNumber,
        String addressLine,
        String city,
        String state,
        String postalCode,
        String country,
        Double latitude,
        Double longitude,
        List<String> cuisineTypes,
        int averagePreparationMinutes,
        BigDecimal minimumOrderAmount,
        String restaurantImageUrl,
        String bannerImageUrl,
        boolean isOpen,
        boolean isActive,
        ApprovalStatus approvalStatus,
        String approvalNotes,
        Instant approvedAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static RestaurantDto from(Restaurant r) {
        List<String> cuisines = r.getCuisineTypes() == null || r.getCuisineTypes().isBlank()
                ? List.of()
                : Arrays.stream(r.getCuisineTypes().split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .toList();
        return new RestaurantDto(
                r.getId(),
                r.getOwnerUserId(),
                r.getRestaurantName(),
                r.getSlug(),
                r.getDescription(),
                r.getEmail(),
                r.getPhoneNumber(),
                r.getAddressLine(),
                r.getCity(),
                r.getState(),
                r.getPostalCode(),
                r.getCountry(),
                r.getLatitude(),
                r.getLongitude(),
                cuisines,
                r.getAveragePreparationMinutes(),
                r.getMinimumOrderAmount(),
                r.getRestaurantImageUrl(),
                r.getBannerImageUrl(),
                r.isOpen(),
                r.isActive(),
                r.getApprovalStatus(),
                r.getApprovalNotes(),
                r.getApprovedAt(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
