package com.tomato.menu.dto;

import com.tomato.menu.domain.FoodType;
import com.tomato.menu.domain.MenuCategory;
import com.tomato.menu.domain.MenuItem;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MenuDtos() {

    public record CategoryDto(
            UUID id,
            String categoryName,
            String description,
            int displayOrder,
            boolean isActive,
            long itemCount,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static CategoryDto from(MenuCategory c, long itemCount) {
            return new CategoryDto(
                    c.getId(),
                    c.getCategoryName(),
                    c.getDescription(),
                    c.getDisplayOrder(),
                    c.isActive(),
                    itemCount,
                    c.getCreatedAt(),
                    c.getUpdatedAt()
            );
        }
    }

    public record CategoryUpsertRequest(
            @NotBlank(message = "Category name is required")
            @Size(min = 2, max = 100, message = "Category name must be between 2 and 100 characters")
            String categoryName,

            @Size(max = 400, message = "Description must not exceed 400 characters")
            String description,

            @Min(value = 0, message = "Display order cannot be negative")
            Integer displayOrder,

            Boolean isActive
    ) {
    }

    public record MenuItemDto(
            UUID id,
            UUID categoryId,
            String categoryName,
            String itemName,
            String slug,
            String description,
            BigDecimal price,
            BigDecimal discountedPrice,
            String imageUrl,
            FoodType foodType,
            int preparationTimeMinutes,
            boolean isAvailable,
            boolean isFeatured,
            boolean isActive,
            int displayOrder,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static MenuItemDto from(MenuItem i) {
            return new MenuItemDto(
                    i.getId(),
                    i.getCategory().getId(),
                    i.getCategory().getCategoryName(),
                    i.getItemName(),
                    i.getSlug(),
                    i.getDescription(),
                    i.getPrice(),
                    i.getDiscountedPrice(),
                    i.getImageUrl(),
                    i.getFoodType(),
                    i.getPreparationTimeMinutes(),
                    i.isAvailable(),
                    i.isFeatured(),
                    i.isActive(),
                    i.getDisplayOrder(),
                    i.getCreatedAt(),
                    i.getUpdatedAt()
            );
        }
    }

    public record MenuItemUpsertRequest(
            @NotNull(message = "Category is required")
            UUID categoryId,

            @NotBlank(message = "Item name is required")
            @Size(min = 2, max = 150, message = "Item name must be between 2 and 150 characters")
            String itemName,

            @Size(max = 1000, message = "Description must not exceed 1000 characters")
            String description,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            BigDecimal price,

            @DecimalMin(value = "0.01", message = "Discounted price must be greater than zero")
            BigDecimal discountedPrice,

            @Size(max = 500)
            String imageUrl,

            @NotNull(message = "Food type is required")
            FoodType foodType,

            @NotNull(message = "Preparation time is required")
            @Min(value = 1, message = "Preparation time must be at least 1 minute")
            @Max(value = 180, message = "Preparation time must not exceed 180 minutes")
            Integer preparationTimeMinutes,

            Boolean isAvailable,
            Boolean isFeatured,
            Boolean isActive,
            @Min(value = 0)
            Integer displayOrder
    ) {
    }

    public record PublicMenuResponse(
            UUID restaurantId,
            String restaurantName,
            boolean isOpen,
            List<PublicMenuSection> categories
    ) {
    }

    public record PublicMenuSection(
            UUID categoryId,
            String categoryName,
            String description,
            int displayOrder,
            List<MenuItemDto> items
    ) {
    }
}
