package com.tomato.admin.service;

import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.menu.dto.MenuDtos.MenuItemDto;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.domain.RestaurantAuditLog;
import com.tomato.restaurant.dto.RestaurantDto;
import com.tomato.restaurant.repository.RestaurantAuditLogRepository;
import com.tomato.restaurant.repository.RestaurantRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AdminRestaurantService {

    public record AdminRestaurantDetailDto(
            RestaurantDto restaurant,
            long categoryCount,
            long menuItemCount,
            List<MenuItemDto> menuItems,
            List<RestaurantAuditLog> auditLogs
    ) {
    }

    private final RestaurantRepository restaurantRepository;
    private final RestaurantAuditLogRepository auditLogRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository menuItemRepository;

    public AdminRestaurantService(
            RestaurantRepository restaurantRepository,
            RestaurantAuditLogRepository auditLogRepository,
            MenuCategoryRepository categoryRepository,
            MenuItemRepository menuItemRepository
    ) {
        this.restaurantRepository = restaurantRepository;
        this.auditLogRepository = auditLogRepository;
        this.categoryRepository = categoryRepository;
        this.menuItemRepository = menuItemRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<RestaurantDto> listRestaurants(
            int page,
            int size,
            ApprovalStatus approvalStatus,
            String city,
            String search
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(100, Math.max(1, size)),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Specification<Restaurant> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (approvalStatus != null) {
                predicates.add(cb.equal(root.get("approvalStatus"), approvalStatus));
            }
            if (city != null && !city.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase(Locale.ROOT)));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("restaurantName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(root.get("city")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<RestaurantDto> mapped = restaurantRepository.findAll(spec, pageable).map(RestaurantDto::from);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public AdminRestaurantDetailDto getRestaurantDetail(UUID id) {
        Restaurant restaurant = restaurantRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", id));
        List<MenuItemDto> items = menuItemRepository
                .findByRestaurantIdAndActiveTrueOrderByDisplayOrderAscItemNameAsc(id)
                .stream()
                .map(MenuItemDto::from)
                .toList();
        return new AdminRestaurantDetailDto(
                RestaurantDto.from(restaurant),
                categoryRepository.countByRestaurantId(id),
                menuItemRepository.countByRestaurantId(id),
                items,
                auditLogRepository.findByRestaurantIdOrderByCreatedAtDesc(id)
        );
    }

    @Transactional
    public RestaurantDto updateApprovalStatus(
            UUID restaurantId,
            UUID adminUserId,
            ApprovalStatus newStatus,
            String notes
    ) {
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));

        ApprovalStatus previous = restaurant.getApprovalStatus();
        restaurant.setApprovalStatus(newStatus);
        restaurant.setApprovalNotes(notes != null && !notes.isBlank() ? notes.trim() : null);

        if (newStatus == ApprovalStatus.APPROVED) {
            restaurant.setApprovedBy(adminUserId);
            restaurant.setApprovedAt(Instant.now());
            restaurant.setActive(true);
        } else if (newStatus == ApprovalStatus.SUSPENDED) {
            restaurant.setOpen(false);
            restaurant.setActive(false);
        } else if (newStatus == ApprovalStatus.REJECTED) {
            restaurant.setOpen(false);
        }

        Restaurant saved = restaurantRepository.save(restaurant);
        auditLogRepository.save(new RestaurantAuditLog(
                restaurantId,
                adminUserId,
                "APPROVAL_STATUS_CHANGE",
                previous.name(),
                newStatus.name(),
                restaurant.getApprovalNotes()
        ));
        return RestaurantDto.from(saved);
    }

    @Transactional
    public RestaurantDto updateActiveStatus(
            UUID restaurantId,
            UUID adminUserId,
            boolean isActive,
            String reason
    ) {
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        String prev = restaurant.isActive() ? "ACTIVE" : "INACTIVE";
        restaurant.setActive(isActive);
        if (!isActive) {
            restaurant.setOpen(false);
        }
        Restaurant saved = restaurantRepository.save(restaurant);
        auditLogRepository.save(new RestaurantAuditLog(
                restaurantId,
                adminUserId,
                "ACTIVE_STATUS_CHANGE",
                prev,
                isActive ? "ACTIVE" : "INACTIVE",
                reason != null && !reason.isBlank() ? reason.trim() : null
        ));
        return RestaurantDto.from(saved);
    }
}
