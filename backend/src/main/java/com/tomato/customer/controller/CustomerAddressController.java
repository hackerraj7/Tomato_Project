package com.tomato.customer.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.customer.dto.AddressDtos.AddressDto;
import com.tomato.customer.dto.AddressDtos.AddressUpsertRequest;
import com.tomato.customer.service.CustomerAddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/customers/me/addresses")
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Customer Addresses", description = "Manage delivery addresses for the authenticated customer")
public class CustomerAddressController {

    private final CustomerAddressService addressService;

    public CustomerAddressController(CustomerAddressService addressService) {
        this.addressService = addressService;
    }

    @GetMapping
    @Operation(summary = "List saved delivery addresses")
    public ResponseEntity<ApiResponse<List<AddressDto>>> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(addressService.listMyAddresses(user.getId())));
    }

    @GetMapping("/{addressId}")
    @Operation(summary = "Get a single saved address owned by the customer")
    public ResponseEntity<ApiResponse<AddressDto>> get(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID addressId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(addressService.getMyAddress(user.getId(), addressId)));
    }

    @PostMapping
    @Operation(summary = "Add a new delivery address")
    public ResponseEntity<ApiResponse<AddressDto>> create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AddressUpsertRequest request
    ) {
        AddressDto created = addressService.createAddress(user.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Address saved successfully"));
    }

    @PutMapping("/{addressId}")
    @Operation(summary = "Update a delivery address")
    public ResponseEntity<ApiResponse<AddressDto>> update(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID addressId,
            @Valid @RequestBody AddressUpsertRequest request
    ) {
        AddressDto updated = addressService.updateAddress(user.getId(), addressId, request);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Address updated successfully"));
    }

    @PatchMapping("/{addressId}/default")
    @Operation(summary = "Set an address as the default delivery address")
    public ResponseEntity<ApiResponse<AddressDto>> setDefault(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID addressId
    ) {
        AddressDto updated = addressService.setDefaultAddress(user.getId(), addressId);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Default address updated"));
    }

    @DeleteMapping("/{addressId}")
    @Operation(summary = "Delete a saved delivery address")
    public ResponseEntity<ApiResponse<Void>> delete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID addressId
    ) {
        addressService.deleteAddress(user.getId(), addressId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Address deleted successfully"));
    }
}
