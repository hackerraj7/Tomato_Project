package com.tomato.auth.dto;

import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(description = "Authenticated user summary (never includes password hash)")
public record UserSummaryDto(
        UUID id,
        String fullName,
        String email,
        String phoneNumber,
        UserRole role,
        String accountStatus,
        boolean emailVerified,
        String restaurantName,
        Instant createdAt,
        Instant lastLoginAt
) {
    public static UserSummaryDto from(User user) {
        return new UserSummaryDto(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getRole(),
                user.getAccountStatus().name(),
                user.isEmailVerified(),
                user.getRestaurantName(),
                user.getCreatedAt(),
                user.getLastLoginAt()
        );
    }
}
