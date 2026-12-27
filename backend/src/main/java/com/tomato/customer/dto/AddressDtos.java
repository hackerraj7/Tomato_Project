package com.tomato.customer.dto;

import com.tomato.customer.domain.AddressLabel;
import com.tomato.customer.domain.CustomerAddress;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public record AddressDtos() {

    public record AddressDto(
            UUID id,
            AddressLabel addressLabel,
            String recipientName,
            String phoneNumber,
            String addressLine,
            String landmark,
            String city,
            String state,
            String postalCode,
            String country,
            Double latitude,
            Double longitude,
            String deliveryInstructions,
            boolean isDefault,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static AddressDto from(CustomerAddress a) {
            return new AddressDto(
                    a.getId(),
                    a.getAddressLabel(),
                    a.getRecipientName(),
                    a.getPhoneNumber(),
                    a.getAddressLine(),
                    a.getLandmark(),
                    a.getCity(),
                    a.getState(),
                    a.getPostalCode(),
                    a.getCountry(),
                    a.getLatitude(),
                    a.getLongitude(),
                    a.getDeliveryInstructions(),
                    a.isDefault(),
                    a.getCreatedAt(),
                    a.getUpdatedAt()
            );
        }
    }

    public record AddressUpsertRequest(
            @NotNull(message = "Address label is required")
            AddressLabel addressLabel,

            @NotBlank(message = "Recipient name is required")
            @Size(min = 2, max = 120)
            String recipientName,

            @NotBlank(message = "Phone number is required")
            @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "Enter a valid phone number (10–15 digits)")
            String phoneNumber,

            @NotBlank(message = "Address line is required")
            @Size(min = 3, max = 255)
            String addressLine,

            @Size(max = 150)
            String landmark,

            @NotBlank(message = "City is required")
            @Size(min = 2, max = 100)
            String city,

            @NotBlank(message = "State is required")
            @Size(min = 2, max = 100)
            String state,

            @NotBlank(message = "Postal code is required")
            @Size(min = 3, max = 20)
            String postalCode,

            @Size(max = 80)
            String country,

            @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
            @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
            Double latitude,

            @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
            @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
            Double longitude,

            @Size(max = 400)
            String deliveryInstructions,

            Boolean isDefault
    ) {
    }
}
