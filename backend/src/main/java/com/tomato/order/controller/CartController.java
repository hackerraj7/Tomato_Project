package com.tomato.order.controller;

import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.order.service.CartService;
import com.tomato.order.service.CartService.CartDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/cart")
@PreAuthorize("hasRole('CUSTOMER')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Shopping Cart", description = "Single-restaurant customer shopping cart management")
public class CartController {

    public record AddCartItemRequest(
            @NotNull(message = "Menu item ID is required")
            UUID menuItemId,
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 99, message = "Quantity must not exceed 99")
            int quantity,
            boolean replaceCart
    ) {
    }

    public record UpdateCartQuantityRequest(
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 99, message = "Quantity must not exceed 99")
            int quantity
    ) {
    }

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    @Operation(summary = "Get the authenticated customer's active cart")
    public ResponseEntity<ApiResponse<CartDto>> getCart(@AuthenticationPrincipal AuthenticatedUser user) {
        return ResponseEntity.ok(ApiResponse.ok(cartService.getCart(user.getId())));
    }

    @PostMapping("/items")
    @Operation(summary = "Add a menu item to the cart (enforces single-restaurant rule)")
    public ResponseEntity<ApiResponse<CartDto>> addItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody AddCartItemRequest request
    ) {
        CartDto cart = cartService.addItem(
                user.getId(), request.menuItemId(), request.quantity(), request.replaceCart()
        );
        return ResponseEntity.ok(ApiResponse.ok(cart, "Item added to cart"));
    }

    @PatchMapping("/items/{itemId}")
    @Operation(summary = "Update quantity for a cart item")
    public ResponseEntity<ApiResponse<CartDto>> updateQuantity(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateCartQuantityRequest request
    ) {
        CartDto cart = cartService.updateItemQuantity(user.getId(), itemId, request.quantity());
        return ResponseEntity.ok(ApiResponse.ok(cart, "Cart updated"));
    }

    @DeleteMapping("/items/{itemId}")
    @Operation(summary = "Remove a single item from the cart")
    public ResponseEntity<ApiResponse<CartDto>> removeItem(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID itemId
    ) {
        CartDto cart = cartService.removeItem(user.getId(), itemId);
        return ResponseEntity.ok(ApiResponse.ok(cart, "Item removed from cart"));
    }

    @DeleteMapping
    @Operation(summary = "Clear the entire active cart")
    public ResponseEntity<ApiResponse<Void>> clearCart(@AuthenticationPrincipal AuthenticatedUser user) {
        cartService.clearCart(user.getId());
        return ResponseEntity.ok(ApiResponse.ok(null, "Cart cleared"));
    }
}
