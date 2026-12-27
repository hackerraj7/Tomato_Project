package com.tomato.menu.service;

import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.common.util.SlugUtils;
import com.tomato.menu.domain.FoodType;
import com.tomato.menu.domain.MenuCategory;
import com.tomato.menu.domain.MenuItem;
import com.tomato.menu.dto.MenuDtos.CategoryDto;
import com.tomato.menu.dto.MenuDtos.CategoryUpsertRequest;
import com.tomato.menu.dto.MenuDtos.MenuItemDto;
import com.tomato.menu.dto.MenuDtos.MenuItemUpsertRequest;
import com.tomato.menu.dto.MenuDtos.PublicMenuResponse;
import com.tomato.menu.dto.MenuDtos.PublicMenuSection;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.restaurant.service.RestaurantService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class MenuService {

    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository itemRepository;
    private final RestaurantRepository restaurantRepository;
    private final RestaurantService restaurantService;

    public MenuService(
            MenuCategoryRepository categoryRepository,
            MenuItemRepository itemRepository,
            RestaurantRepository restaurantRepository,
            RestaurantService restaurantService
    ) {
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.restaurantRepository = restaurantRepository;
        this.restaurantService = restaurantService;
    }

    // --- Categories (Owner) ---

    @Transactional(readOnly = true)
    public List<CategoryDto> listMyCategories(UUID ownerUserId) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        return categoryRepository
                .findByRestaurantIdOrderByDisplayOrderAscCategoryNameAsc(restaurant.getId())
                .stream()
                .map(c -> CategoryDto.from(c, itemRepository.countByCategoryId(c.getId())))
                .toList();
    }

    @Transactional
    public CategoryDto createCategory(UUID ownerUserId, CategoryUpsertRequest request) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        String name = request.categoryName().trim();

        if (categoryRepository.existsByRestaurantIdAndCategoryNameIgnoreCase(restaurant.getId(), name)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_ALREADY_EXISTS",
                    "A category named '" + name + "' already exists."
            );
        }

        int order = request.displayOrder() != null
                ? request.displayOrder()
                : (int) categoryRepository.countByRestaurantId(restaurant.getId());
        MenuCategory category = new MenuCategory(restaurant, name, trimOrNull(request.description()), order);
        if (request.isActive() != null) {
            category.setActive(request.isActive());
        }
        return CategoryDto.from(categoryRepository.save(category), 0);
    }

    @Transactional
    public CategoryDto updateCategory(UUID ownerUserId, UUID categoryId, CategoryUpsertRequest request) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuCategory category = categoryRepository.findByIdAndRestaurantId(categoryId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu category", categoryId));

        String name = request.categoryName().trim();
        if (categoryRepository.existsByRestaurantIdAndCategoryNameIgnoreCaseAndIdNot(
                restaurant.getId(), name, categoryId)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_ALREADY_EXISTS",
                    "Another category named '" + name + "' already exists."
            );
        }

        category.setCategoryName(name);
        category.setDescription(trimOrNull(request.description()));
        if (request.displayOrder() != null) {
            category.setDisplayOrder(request.displayOrder());
        }
        if (request.isActive() != null) {
            category.setActive(request.isActive());
        }

        long count = itemRepository.countByCategoryId(category.getId());
        return CategoryDto.from(categoryRepository.save(category), count);
    }

    @Transactional
    public CategoryDto updateCategoryStatus(UUID ownerUserId, UUID categoryId, boolean isActive) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuCategory category = categoryRepository.findByIdAndRestaurantId(categoryId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu category", categoryId));
        category.setActive(isActive);
        long count = itemRepository.countByCategoryId(category.getId());
        return CategoryDto.from(categoryRepository.save(category), count);
    }

    @Transactional
    public void deleteCategory(UUID ownerUserId, UUID categoryId) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuCategory category = categoryRepository.findByIdAndRestaurantId(categoryId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu category", categoryId));

        long itemCount = itemRepository.countByCategoryId(categoryId);
        if (itemCount > 0) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "CATEGORY_NOT_EMPTY",
                    "Move or delete the " + itemCount + " menu item(s) in this category before deleting it."
            );
        }
        categoryRepository.delete(category);
    }

    // --- Menu Items (Owner) ---

    @Transactional(readOnly = true)
    public PageResponse<MenuItemDto> listMyMenuItems(
            UUID ownerUserId,
            int page,
            int size,
            UUID categoryId,
            FoodType foodType,
            Boolean available,
            String search,
            String sort
    ) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(100, Math.max(1, size)),
                resolveItemSort(sort)
        );

        Specification<MenuItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("restaurant").get("id"), restaurant.getId()));

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (foodType != null) {
                predicates.add(cb.equal(root.get("foodType"), foodType));
            }
            if (available != null) {
                predicates.add(cb.equal(root.get("available"), available));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("itemName")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<MenuItemDto> mapped = itemRepository.findAll(spec, pageable).map(MenuItemDto::from);
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public MenuItemDto getMyMenuItem(UUID ownerUserId, UUID itemId) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuItem item = itemRepository.findByIdAndRestaurantId(itemId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu item", itemId));
        return MenuItemDto.from(item);
    }

    @Transactional
    public MenuItemDto createMenuItem(UUID ownerUserId, MenuItemUpsertRequest request) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuCategory category = resolveOwnedCategory(restaurant.getId(), request.categoryId());
        validatePricing(request.price(), request.discountedPrice());

        String slug = generateUniqueItemSlug(restaurant.getId(), request.itemName());
        MenuItem item = new MenuItem(restaurant, category, request.itemName().trim(), slug);
        applyItemFields(item, category, request);
        return MenuItemDto.from(itemRepository.save(item));
    }

    @Transactional
    public MenuItemDto updateMenuItem(UUID ownerUserId, UUID itemId, MenuItemUpsertRequest request) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuItem item = itemRepository.findByIdAndRestaurantId(itemId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu item", itemId));
        MenuCategory category = resolveOwnedCategory(restaurant.getId(), request.categoryId());
        validatePricing(request.price(), request.discountedPrice());

        if (!item.getItemName().equalsIgnoreCase(request.itemName().trim())) {
            item.setSlug(generateUniqueItemSlug(restaurant.getId(), request.itemName()));
        }
        applyItemFields(item, category, request);
        return MenuItemDto.from(itemRepository.save(item));
    }

    @Transactional
    public MenuItemDto updateAvailability(UUID ownerUserId, UUID itemId, boolean isAvailable) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuItem item = itemRepository.findByIdAndRestaurantId(itemId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu item", itemId));
        item.setAvailable(isAvailable);
        return MenuItemDto.from(itemRepository.save(item));
    }

    @Transactional
    public MenuItemDto updateFeatured(UUID ownerUserId, UUID itemId, boolean isFeatured) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuItem item = itemRepository.findByIdAndRestaurantId(itemId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu item", itemId));
        item.setFeatured(isFeatured);
        return MenuItemDto.from(itemRepository.save(item));
    }

    @Transactional
    public void deleteMenuItem(UUID ownerUserId, UUID itemId) {
        Restaurant restaurant = restaurantService.getOwnedRestaurantEntity(ownerUserId);
        MenuItem item = itemRepository.findByIdAndRestaurantId(itemId, restaurant.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Menu item", itemId));
        itemRepository.delete(item);
    }

    // --- Public Storefront Catalogue ---

    @Transactional(readOnly = true)
    public List<CategoryDto> getPublicCategories(UUID restaurantId) {
        ensurePublicRestaurant(restaurantId);
        return categoryRepository
                .findByRestaurantIdAndActiveTrueOrderByDisplayOrderAscCategoryNameAsc(restaurantId)
                .stream()
                .map(c -> CategoryDto.from(c, itemRepository.countByCategoryId(c.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public PublicMenuResponse getPublicMenu(UUID restaurantId) {
        Restaurant restaurant = ensurePublicRestaurant(restaurantId);
        List<MenuCategory> categories = categoryRepository
                .findByRestaurantIdAndActiveTrueOrderByDisplayOrderAscCategoryNameAsc(restaurantId);
        List<MenuItem> activeItems = itemRepository
                .findByRestaurantIdAndActiveTrueOrderByDisplayOrderAscItemNameAsc(restaurantId);

        Map<UUID, List<MenuItemDto>> itemsByCategory = activeItems.stream()
                .filter(i -> i.getCategory().isActive())
                .map(MenuItemDto::from)
                .collect(Collectors.groupingBy(MenuItemDto::categoryId));

        List<PublicMenuSection> sections = categories.stream()
                .map(c -> new PublicMenuSection(
                        c.getId(),
                        c.getCategoryName(),
                        c.getDescription(),
                        c.getDisplayOrder(),
                        itemsByCategory.getOrDefault(c.getId(), List.of())
                ))
                .toList();

        return new PublicMenuResponse(
                restaurant.getId(),
                restaurant.getRestaurantName(),
                restaurant.isOpen(),
                sections
        );
    }

    private Restaurant ensurePublicRestaurant(UUID restaurantId) {
        return restaurantRepository
                .findByIdAndApprovalStatusAndActiveTrue(restaurantId, ApprovalStatus.APPROVED)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
    }

    private MenuCategory resolveOwnedCategory(UUID restaurantId, UUID categoryId) {
        return categoryRepository.findByIdAndRestaurantId(categoryId, restaurantId)
                .orElseThrow(() -> new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_CATEGORY",
                        "Selected category does not exist for your restaurant."
                ));
    }

    private void validatePricing(BigDecimal price, BigDecimal discountedPrice) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_PRICE", "Price must be greater than zero.");
        }
        if (discountedPrice != null && discountedPrice.compareTo(price) > 0) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DISCOUNT",
                    "Discounted price cannot exceed the original price."
            );
        }
    }

    private void applyItemFields(MenuItem item, MenuCategory category, MenuItemUpsertRequest req) {
        item.setCategory(category);
        item.setItemName(req.itemName().trim());
        item.setDescription(trimOrNull(req.description()));
        item.setPrice(req.price());
        item.setDiscountedPrice(req.discountedPrice());
        item.setImageUrl(trimOrNull(req.imageUrl()));
        item.setFoodType(req.foodType());
        item.setPreparationTimeMinutes(req.preparationTimeMinutes());
        if (req.isAvailable() != null) item.setAvailable(req.isAvailable());
        if (req.isFeatured() != null) item.setFeatured(req.isFeatured());
        if (req.isActive() != null) item.setActive(req.isActive());
        if (req.displayOrder() != null) item.setDisplayOrder(req.displayOrder());
    }

    private String generateUniqueItemSlug(UUID restaurantId, String name) {
        String base = SlugUtils.slugify(name);
        String candidate = base;
        int suffix = 1;
        while (itemRepository.existsByRestaurantIdAndSlug(restaurantId, candidate)) {
            candidate = base + "-" + (++suffix);
        }
        return candidate;
    }

    private Sort resolveItemSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "displayOrder").and(Sort.by(Sort.Direction.ASC, "itemName"));
        }
        return switch (sort) {
            case "price_asc" -> Sort.by(Sort.Direction.ASC, "price");
            case "price_desc" -> Sort.by(Sort.Direction.DESC, "price");
            case "name_asc" -> Sort.by(Sort.Direction.ASC, "itemName");
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt");
            default -> Sort.by(Sort.Direction.ASC, "displayOrder").and(Sort.by(Sort.Direction.ASC, "itemName"));
        };
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
