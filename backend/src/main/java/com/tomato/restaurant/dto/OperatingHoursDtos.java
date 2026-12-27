package com.tomato.restaurant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

public record OperatingHoursDtos() {

    public record OperatingHourEntry(
            @NotNull(message = "Day of week is required")
            DayOfWeek dayOfWeek,
            LocalTime openingTime,
            LocalTime closingTime,
            boolean isClosed,
            boolean isOvernight
    ) {
    }

    public record UpdateOperatingHoursRequest(
            @NotEmpty(message = "Operating hours list cannot be empty")
            @Valid
            List<OperatingHourEntry> hours
    ) {
    }

    public record ToggleBooleanRequest(
            @NotNull(message = "Status value is required")
            Boolean value
    ) {
    }

    public record RestaurantSummaryStatsDto(
            boolean hasRestaurantProfile,
            int profileCompletionPercent,
            String approvalStatus,
            boolean isOpen,
            long totalCategories,
            long totalMenuItems,
            long availableMenuItems,
            long unavailableMenuItems
    ) {
    }
}
