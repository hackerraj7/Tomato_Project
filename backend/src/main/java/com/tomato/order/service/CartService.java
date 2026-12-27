package com.tomato.order.service;

import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.menu.domain.FoodType;
import com.tomato.menu.domain.MenuItem;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.order.domain.CartItem;
import com.tomato.order.domain.ShoppingCart;
import com.tomato.order.repository.CartItemRepository;
import com.tomato.order.repository.ShoppingCartRepository;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class CartService {

    public record CartItemDto(
            UUID id,
            UUID menuItemId,
            String itemName,
            String imageUrl,
            FoodType foodType,
            BigDecimal originalPrice,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal subtotal,
            boolean isAvailable,
            boolean isActive
    ) {
    }

    public record CartDto(
            UUID cartId,
            UUID restaurantId,
            String restaurantName,
            boolean restaurantOpen,
            boolean restaurantOrderable,
            BigDecimal minimumOrderAmount,
            int totalItems,
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal estimatedTotal,
            boolean hasUnavailableItems,
            List<CartItemDto> items
    ) {
        public static CartDto empty() {
            BigDecimal zero = new BigDecimal("0.00");
            return new CartDto(null, null, null, false, false, zero, 0, zero, zero, zero, zero, zero, false, List.of());
        }
    }

    private final ShoppingCartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final MenuItemRepository menuItemRepository;
    private final OrderPricingService pricingService;

    public CartService(
            ShoppingCartRepository cartRepository,
            CartItemRepository cartItemRepository,
            MenuItemRepository menuItemRepository,
            OrderPricingService pricingService
    ) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.menuItemRepository = menuItemRepository;
        this.pricingService = pricingService;
    }

    @Transactional(readOnly = true)
    public CartDto getCart(UUID customerId) {
        return cartRepository.findByCustomerId(customerId)
                .map(this::buildCartDto)
                .orElseGet(CartDto::empty);
    }

    @Transactional
    public CartDto addItem(UUID customerId, UUID menuItemId, int quantity, boolean replaceCart) {
        if (quantity < 1 || quantity > 99) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", "Quantity must be between 1 and 99.");
        }

        MenuItem menuItem = menuItemRepository.findById(menuItemId)
                .orElseThrow(() -> new ResourceNotFoundException("Menu item", menuItemId));

        Restaurant restaurant = menuItem.getRestaurant();
        if (!restaurant.isPubliclyVisible()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "RESTAURANT_UNAVAILABLE", "This restaurant is not currently accepting orders.");
        }
        if (!restaurant.isOpen()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "RESTAURANT_CLOSED", "This restaurant is currently closed.");
        }
        if (!menuItem.isActive() || !menuItem.getCategory().isActive() || !menuItem.isAvailable()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "ITEM_UNAVAILABLE", "This menu item is currently unavailable.");
        }

        ShoppingCart cart = cartRepository.findByCustomerId(customerId).orElse(null);

        if (cart != null && !cart.getRestaurant().getId().equals(restaurant.getId())) {
            if (!replaceCart) {
                throw new AppException(
                        HttpStatus.CONFLICT,
                        "CART_RESTAURANT_CONFLICT",
                        "Your cart already contains items from " + cart.getRestaurant().getRestaurantName()
                                + ". Replace your cart to add items from " + restaurant.getRestaurantName() + "?"
                );
            }
            cartItemRepository.deleteByCartId(cart.getId());
            cartItemRepository.flush();
            cart.setRestaurant(restaurant);
            cart = cartRepository.saveAndFlush(cart);
        } else if (cart == null) {
            cart = cartRepository.saveAndFlush(new ShoppingCart(customerId, restaurant));
        }

        CartItem existing = cartItemRepository.findByCartIdAndMenuItemId(cart.getId(), menuItem.getId()).orElse(null);
        if (existing != null) {
            int nextQty = existing.getQuantity() + quantity;
            if (nextQty > 99) {
                throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", "Maximum quantity per item is 99.");
            }
            existing.setQuantity(nextQty);
            cartItemRepository.save(existing);
        } else {
            cartItemRepository.save(new CartItem(cart, menuItem, quantity));
        }

        return buildCartDto(cart);
    }

    @Transactional
    public CartDto updateItemQuantity(UUID customerId, UUID cartItemId, int quantity) {
        if (quantity < 1 || quantity > 99) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_QUANTITY", "Quantity must be between 1 and 99.");
        }

        CartItem item = cartItemRepository.findByIdAndCartCustomerId(cartItemId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item", cartItemId));

        if (!item.getMenuItem().isActive() || !item.getMenuItem().isAvailable()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "ITEM_UNAVAILABLE", "This menu item is currently unavailable.");
        }

        item.setQuantity(quantity);
        cartItemRepository.save(item);
        return buildCartDto(item.getCart());
    }

    @Transactional
    public CartDto removeItem(UUID customerId, UUID cartItemId) {
        CartItem item = cartItemRepository.findByIdAndCartCustomerId(cartItemId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart item", cartItemId));
        ShoppingCart cart = item.getCart();
        cartItemRepository.delete(item);
        cartItemRepository.flush();

        if (cartItemRepository.findByCartIdOrderByCreatedAtAsc(cart.getId()).isEmpty()) {
            cartRepository.delete(cart);
            return CartDto.empty();
        }
        return buildCartDto(cart);
    }

    @Transactional
    public void clearCart(UUID customerId) {
        cartRepository.findByCustomerId(customerId).ifPresent(cart -> {
            cartItemRepository.deleteByCartId(cart.getId());
            cartRepository.delete(cart);
        });
    }

    private CartDto buildCartDto(ShoppingCart cart) {
        Restaurant r = cart.getRestaurant();
        List<CartItem> rows = cartItemRepository.findByCartIdOrderByCreatedAtAsc(cart.getId());
        if (rows.isEmpty()) {
            return CartDto.empty();
        }

        boolean hasUnavailable = false;
        int totalItems = 0;
        BigDecimal subtotal = BigDecimal.ZERO;

        List<CartItemDto> itemDtos = new java.util.ArrayList<>();
        for (CartItem row : rows) {
            MenuItem mi = row.getMenuItem();
            boolean available = mi.isActive() && mi.getCategory().isActive() && mi.isAvailable();
            if (!available) hasUnavailable = true;

            BigDecimal unitPrice = pricingService.effectiveUnitPrice(mi);
            BigDecimal lineTotal = pricingService.scale(unitPrice.multiply(BigDecimal.valueOf(row.getQuantity())));
            subtotal = subtotal.add(lineTotal);
            totalItems += row.getQuantity();

            itemDtos.add(new CartItemDto(
                    row.getId(),
                    mi.getId(),
                    mi.getItemName(),
                    mi.getImageUrl(),
                    mi.getFoodType(),
                    pricingService.scale(mi.getPrice()),
                    unitPrice,
                    row.getQuantity(),
                    lineTotal,
                    available,
                    mi.isActive()
            ));
        }

        OrderPricingService.PriceBreakdown pricing = pricingService.calculate(subtotal);
        boolean orderable = r.isActive() && r.getApprovalStatus() == ApprovalStatus.APPROVED && r.isOpen();

        return new CartDto(
                cart.getId(),
                r.getId(),
                r.getRestaurantName(),
                r.isOpen(),
                orderable,
                pricingService.scale(r.getMinimumOrderAmount()),
                totalItems,
                pricing.subtotal(),
                pricing.deliveryFee(),
                pricing.taxAmount(),
                pricing.discountAmount(),
                pricing.total(),
                hasUnavailable,
                itemDtos
        );
    }
}
