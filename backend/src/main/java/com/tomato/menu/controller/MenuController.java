package com.tomato.menu.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.menu.domain.FoodType;
import com.tomato.menu.dto.MenuDtos.CategoryDto;
import com.tomato.menu.dto.MenuDtos.CategoryUpsertRequest;
import com.tomato.menu.dto.MenuDtos.MenuItemDto;
import com.tomato.menu.dto.MenuDtos.MenuItemUpsertRequest;
import com.tomato.menu.dto.MenuDtos.PublicMenuResponse;
import com.tomato.menu.service.MenuService;
import com.tomato.restaurant.dto.OperatingHoursDtos.ToggleBooleanRequest;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/restaurants")
@Tag(name = "Menu & Catalogue", description = "Category management, menu item CRUD, and public menu endpoints")
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    // --- Owner categories ---

    @GetMapping("/me/categories")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List menu categories for the owner's restaurant")
    public ResponseEntity<ApiResponse<List<CategoryDto>>> listMyCategories(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.listMyCategories(user.getId())));
    }

    @PostMapping("/me/categories")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a menu category")
    public ResponseEntity<ApiResponse<CategoryDto>> createCategory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CategoryUpsertRequest request
    ) {
        CategoryDto created = menuService.createCategory(user.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Category created successfully"));
    }

    @PutMapping("/me/categories/{categoryId}")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update a menu category owned by the authenticated restaurant")
    public ResponseEntity<ApiResponse<CategoryDto>> updateCategory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID categoryId,
            @Valid @RequestBody CategoryUpsertRequest request
    ) {
        CategoryDto updated = menuService.updateCategory(user.getId(), categoryId, request);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Category updated successfully"));
    }

    @PatchMapping("/me/categories/{categoryId}/status")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Enable or disable a menu category")
    public ResponseEntity<ApiResponse<CategoryDto>> updateCategoryStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID categoryId,
            @Valid @RequestBody ToggleBooleanRequest request
    ) {
        CategoryDto updated = menuService.updateCategoryStatus(user.getId(), categoryId, request.value());
        return ResponseEntity.ok(ApiResponse.ok(updated, "Category status updated"));
    }

    @DeleteMapping("/me/categories/{categoryId}")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Delete an empty menu category")
    public ResponseEntity<ApiResponse<Void>> deleteCategory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID categoryId
    ) {
        menuService.deleteCategory(user.getId(), categoryId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Category deleted successfully"));
    }

    // --- Owner menu items ---

    @GetMapping("/me/menu-items")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "List menu items for the owner's restaurant with filters and pagination")
    public ResponseEntity<ApiResponse<PageResponse<MenuItemDto>>> listMyMenuItems(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) FoodType foodType,
            @RequestParam(required = false) Boolean available,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String sort
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                menuService.listMyMenuItems(user.getId(), page, size, categoryId, foodType, available, search, sort)
        ));
    }

    @GetMapping("/me/menu-items/{itemId}")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Get a single menu item owned by the authenticated restaurant")
    public ResponseEntity<ApiResponse<MenuItemDto>> getMyMenuItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.getMyMenuItem(user.getId(), itemId)));
    }

    @PostMapping("/me/menu-items")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a new menu item")
    public ResponseEntity<ApiResponse<MenuItemDto>> createMenuItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody MenuItemUpsertRequest request
    ) {
        MenuItemDto created = menuService.createMenuItem(user.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(created, "Menu item created successfully"));
    }

    @PutMapping("/me/menu-items/{itemId}")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update a menu item owned by the authenticated restaurant")
    public ResponseEntity<ApiResponse<MenuItemDto>> updateMenuItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId,
            @Valid @RequestBody MenuItemUpsertRequest request
    ) {
        MenuItemDto updated = menuService.updateMenuItem(user.getId(), itemId, request);
        return ResponseEntity.ok(ApiResponse.ok(updated, "Menu item updated successfully"));
    }

    @PatchMapping("/me/menu-items/{itemId}/availability")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Toggle menu item stock availability")
    public ResponseEntity<ApiResponse<MenuItemDto>> updateAvailability(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId,
            @Valid @RequestBody ToggleBooleanRequest request
    ) {
        MenuItemDto updated = menuService.updateAvailability(user.getId(), itemId, request.value());
        return ResponseEntity.ok(ApiResponse.ok(updated, "Item availability updated"));
    }

    @PatchMapping("/me/menu-items/{itemId}/featured")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Toggle featured status for a menu item")
    public ResponseEntity<ApiResponse<MenuItemDto>> updateFeatured(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId,
            @Valid @RequestBody ToggleBooleanRequest request
    ) {
        MenuItemDto updated = menuService.updateFeatured(user.getId(), itemId, request.value());
        return ResponseEntity.ok(ApiResponse.ok(updated, "Featured status updated"));
    }

    @DeleteMapping("/me/menu-items/{itemId}")
    @PreAuthorize("hasRole('RESTAURANT')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Delete a menu item owned by the authenticated restaurant")
    public ResponseEntity<ApiResponse<Void>> deleteMenuItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId
    ) {
        menuService.deleteMenuItem(user.getId(), itemId);
        return ResponseEntity.ok(ApiResponse.ok(null, "Menu item deleted successfully"));
    }

    // --- Public storefront menu endpoints ---

    @GetMapping("/{restaurantId}/categories")
    @Operation(summary = "List active categories for an approved public restaurant")
    public ResponseEntity<ApiResponse<List<CategoryDto>>> getPublicCategories(@PathVariable UUID restaurantId) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.getPublicCategories(restaurantId)));
    }

    @GetMapping("/{restaurantId}/menu")
    @Operation(summary = "Get active menu sections and items for an approved public restaurant")
    public ResponseEntity<ApiResponse<PublicMenuResponse>> getPublicMenu(@PathVariable UUID restaurantId) {
        return ResponseEntity.ok(ApiResponse.ok(menuService.getPublicMenu(restaurantId)));
    }
}
