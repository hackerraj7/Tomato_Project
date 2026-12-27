package com.tomato.order.repository;

import com.tomato.order.domain.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CartItemRepository extends JpaRepository<CartItem, UUID> {

    List<CartItem> findByCartIdOrderByCreatedAtAsc(UUID cartId);

    Optional<CartItem> findByCartIdAndMenuItemId(UUID cartId, UUID menuItemId);

    Optional<CartItem> findByIdAndCartCustomerId(UUID id, UUID customerId);

    void deleteByCartId(UUID cartId);
}
