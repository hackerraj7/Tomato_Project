package com.tomato.restaurant.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public record RestaurantUpsertRequest(
        @NotBlank(message = "Restaurant name is required")
        @Size(min = 2, max = 150, message = "Restaurant name must be between 2 and 150 characters")
        String restaurantName,

        @Size(max = 1000, message = "Description must not exceed 1000 characters")
        String description,

        @NotBlank(message = "Contact email is required")
        @Email(message = "Enter a valid email address")
        String email,

        @NotBlank(message = "Contact phone number is required")
        @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Enter a valid phone number (10–15 digits)")
        String phoneNumber,

        @NotBlank(message = "Address is required")
        @Size(max = 255)
        String addressLine,

        @NotBlank(message = "City is required")
        @Size(max = 100)
        String city,

        @NotBlank(message = "State is required")
        @Size(max = 100)
        String state,

        @NotBlank(message = "Postal code is required")
        @Size(max = 20)
        String postalCode,

        @Size(max = 80)
        String country,

        Double latitude,
        Double longitude,

        List<String> cuisineTypes,

        @NotNull(message = "Average preparation time is required")
        @Min(value = 5, message = "Preparation time must be at least 5 minutes")
        @Max(value = 180, message = "Preparation time must not exceed 180 minutes")
        Integer averagePreparationMinutes,

        @NotNull(message = "Minimum order amount is required")
        @DecimalMin(value = "0.00", message = "Minimum order amount cannot be negative")
        BigDecimal minimumOrderAmount
) {
}
