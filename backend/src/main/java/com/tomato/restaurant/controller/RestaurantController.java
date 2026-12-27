package com.tomato.restaurant.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.restaurant.domain.RestaurantImageType;
import com.tomato.restaurant.dto.OperatingHoursDtos.OperatingHourEntry;
import com.tomato.restaurant.dto.OperatingHoursDtos.RestaurantSummaryStatsDto;
import com.tomato.restaurant.dto.OperatingHoursDtos.ToggleBooleanRequest;
import com.tomato.restaurant.dto.OperatingHoursDtos.UpdateOperatingHoursRequest;
import com.tomato.restaurant.dto.PublicRestaurantDto;
import com.tomato.restaurant.dto.RestaurantDto;
import com.tomato.restaurant.dto.RestaurantUpsertRequest;
import com.tomato.restaurant.service.RestaurantService;
import com.tomato.restaurant.service.RestaurantService.RestaurantImageUploadResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/restaurants")
@Tag(name = "Restaurants", description = "Restaurant onboarding, profile, operating hours, image upload, and public discovery")
public class RestaurantController {

    private final RestaurantService restaurantService;

    public RestaurantController(RestaurantService restaurantService) {
        this.restaurantService = restaurantService;
    }

    // --- Owner endpoints ---

    @PostMapping
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create restaurant profile for the authenticated restaurant owner")
    public ResponseEntity<ApiResponse<RestaurantDto>> createRestaurant(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RestaurantUpsertRequest request
    ) {
        RestaurantDto created = restaurantService.createRestaurant(user.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Restaurant profile created and submitted for approval"));
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get the authenticated owner's restaurant profile")
    public ResponseEntity<ApiResponse<RestaurantDto>> getMyRestaurant(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(restaurantService.getMyRestaurant(user.getId())));
    }

    @GetMapping("/me/summary")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get real operational counts and completion summary for the owner's dashboard")
    public ResponseEntity<ApiResponse<RestaurantSummaryStatsDto>> getMySummary(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(restaurantService.getMySummary(user.getId())));
    }

    @PutMapping("/me")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update the authenticated owner's restaurant profile")
    public ResponseEntity<ApiResponse<RestaurantDto>> updateMyRestaurant(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RestaurantUpsertRequest request
    ) {
        RestaurantDto updated = restaurantService.updateMyRestaurant(user.getId(), request);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Restaurant profile updated successfully"));
    }

    @PatchMapping("/me/status")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Toggle restaurant open/closed manual override status")
    public ResponseEntity<ApiResponse<RestaurantDto>> updateMyStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ToggleBooleanRequest request
    ) {
        RestaurantDto updated = restaurantService.updateMyOpenStatus(user.getId(), request.value());
        String msg = updated.isOpen() ? "Restaurant is now open" : "Restaurant is now closed";
        return ResponseEntity.ok(ApiResponse.ok(updated, msg));
    }

    @GetMapping("/me/hours")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get weekly operating hours for the owner's restaurant")
    public ResponseEntity<ApiResponse<List<OperatingHourEntry>>> getMyHours(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(restaurantService.getMyHours(user.getId())));
    }

    @PutMapping("/me/hours")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Replace weekly operating hours (supports overnight schedules)")
    public ResponseEntity<ApiResponse<List<OperatingHourEntry>>> updateMyHours(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UpdateOperatingHoursRequest request
    ) {
        List<OperatingHourEntry> updated = restaurantService.updateMyHours(user.getId(), request.hours());
        return ResponseEntity.ok(ApiResponse.ok(updated, "Operating hours saved successfully"));
    }

    @PostMapping(value = "/me/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Upload restaurant logo, banner, gallery, or menu item image")
    public ResponseEntity<ApiResponse<RestaurantImageUploadResult>> uploadImage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "type", defaultValue = "MENU_ITEM") RestaurantImageType type
    ) {
        RestaurantImageUploadResult uploaded = restaurantService.uploadMyImage(user.getId(), file, type);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(uploaded, "Image uploaded successfully"));
    }

    // --- Public discovery endpoints ---

    @GetMapping
    @Operation(summary = "List publicly discoverable approved & active restaurants")
    public ResponseEntity<ApiResponse<PageResponse<PublicRestaurantDto>>> listPublicRestaurants(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String cuisine,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Boolean openOnly,
            @RequestParam(required = false) String sort
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                restaurantService.listPublicRestaurants(page, size, search, cuisine, city, openOnly, sort)
        ));
    }

    @GetMapping("/{id}/hours")
    @Operation(summary = "Get weekly operating hours for an approved public restaurant")
    public ResponseEntity<ApiResponse<List<OperatingHourEntry>>> getPublicHours(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(restaurantService.getPublicHours(id)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get public details of an approved, active restaurant")
    public ResponseEntity<ApiResponse<PublicRestaurantDto>> getPublicRestaurant(@PathVariable UUID id) {
        return ResponseEntity.ok(ApiResponse.ok(restaurantService.getPublicRestaurant(id)));
    }
}
