package com.tomato.restaurant.service;

import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.common.util.SlugUtils;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.domain.RestaurantImage;
import com.tomato.restaurant.domain.RestaurantImageType;
import com.tomato.restaurant.domain.RestaurantOperatingHour;
import com.tomato.restaurant.dto.OperatingHoursDtos.OperatingHourEntry;
import com.tomato.restaurant.dto.OperatingHoursDtos.RestaurantSummaryStatsDto;
import com.tomato.restaurant.dto.PublicRestaurantDto;
import com.tomato.restaurant.dto.RestaurantDto;
import com.tomato.restaurant.dto.RestaurantUpsertRequest;
import com.tomato.restaurant.repository.RestaurantImageRepository;
import com.tomato.restaurant.repository.RestaurantOperatingHourRepository;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.restaurant.storage.ImageStorageService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class RestaurantService {

    private final RestaurantRepository restaurantRepository;
    private final RestaurantOperatingHourRepository hoursRepository;
    private final RestaurantImageRepository imageRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository menuItemRepository;
    private final ImageStorageService imageStorageService;

    public RestaurantService(
            RestaurantRepository restaurantRepository,
            RestaurantOperatingHourRepository hoursRepository,
            RestaurantImageRepository imageRepository,
            MenuCategoryRepository categoryRepository,
            MenuItemRepository menuItemRepository,
            ImageStorageService imageStorageService
    ) {
        this.restaurantRepository = restaurantRepository;
        this.hoursRepository = hoursRepository;
        this.imageRepository = imageRepository;
        this.categoryRepository = categoryRepository;
        this.menuItemRepository = menuItemRepository;
        this.imageStorageService = imageStorageService;
    }

    @Transactional(readOnly = true)
    public Restaurant getOwnedRestaurantEntity(UUID ownerUserId) {
        return restaurantRepository.findByOwnerUserId(ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant profile for current user", ownerUserId));
    }

    @Transactional
    public RestaurantDto createRestaurant(UUID ownerUserId, RestaurantUpsertRequest request) {
        if (restaurantRepository.existsByOwnerUserId(ownerUserId)) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "RESTAURANT_ALREADY_EXISTS",
                    "A restaurant profile already exists for this account."
            );
        }

        String slug = generateUniqueSlug(request.restaurantName());
        Restaurant restaurant = new Restaurant(ownerUserId, request.restaurantName().trim(), slug);
        applyProfileFields(restaurant, request);
        restaurant.setApprovalStatus(ApprovalStatus.PENDING);
        restaurant.setActive(true);
        restaurant.setOpen(false);

        Restaurant saved = restaurantRepository.save(restaurant);
        initializeDefaultHours(saved);
        return RestaurantDto.from(saved);
    }

    @Transactional(readOnly = true)
    public RestaurantDto getMyRestaurant(UUID ownerUserId) {
        return RestaurantDto.from(getOwnedRestaurantEntity(ownerUserId));
    }

    @Transactional(readOnly = true)
    public RestaurantSummaryStatsDto getMySummary(UUID ownerUserId) {
        var opt = restaurantRepository.findByOwnerUserId(ownerUserId);
        if (opt.isEmpty()) {
            return new RestaurantSummaryStatsDto(false, 0, "NOT_CREATED", false, 0, 0, 0, 0);
        }
        Restaurant r = opt.get();
        long categories = categoryRepository.countByRestaurantId(r.getId());
        long totalItems = menuItemRepository.countByRestaurantId(r.getId());
        long availableItems = menuItemRepository.countByRestaurantIdAndAvailableTrueAndActiveTrue(r.getId());
        long unavailableItems = menuItemRepository.countByRestaurantIdAndAvailableFalseAndActiveTrue(r.getId());
        int completion = calculateCompletion(r, categories, totalItems);

        return new RestaurantSummaryStatsDto(
                true,
                completion,
                r.getApprovalStatus().name(),
                r.isOpen(),
                categories,
                totalItems,
                availableItems,
                unavailableItems
        );
    }

    @Transactional
    public RestaurantDto updateMyRestaurant(UUID ownerUserId, RestaurantUpsertRequest request) {
        Restaurant restaurant = getOwnedRestaurantEntity(ownerUserId);
        if (!restaurant.getRestaurantName().equalsIgnoreCase(request.restaurantName().trim())) {
            restaurant.setSlug(generateUniqueSlug(request.restaurantName()));
        }
        applyProfileFields(restaurant, request);
        return RestaurantDto.from(restaurantRepository.save(restaurant));
    }

    @Transactional
    public RestaurantDto updateMyOpenStatus(UUID ownerUserId, boolean isOpen) {
        Restaurant restaurant = getOwnedRestaurantEntity(ownerUserId);
        restaurant.setOpen(isOpen);
        return RestaurantDto.from(restaurantRepository.save(restaurant));
    }

    @Transactional(readOnly = true)
    public List<OperatingHourEntry> getMyHours(UUID ownerUserId) {
        Restaurant restaurant = getOwnedRestaurantEntity(ownerUserId);
        return mapHoursOrdered(hoursRepository.findByRestaurantId(restaurant.getId()));
    }

    @Transactional
    public List<OperatingHourEntry> updateMyHours(UUID ownerUserId, List<OperatingHourEntry> entries) {
        Restaurant restaurant = getOwnedRestaurantEntity(ownerUserId);

        Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
        for (OperatingHourEntry entry : entries) {
            if (!seen.add(entry.dayOfWeek())) {
                throw new AppException(
                        HttpStatus.BAD_REQUEST,
                        "DUPLICATE_DAY",
                        "Duplicate operating hour entry for " + entry.dayOfWeek() + "."
                );
            }
            if (!entry.isClosed()) {
                if (entry.openingTime() == null || entry.closingTime() == null) {
                    throw new AppException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_HOURS",
                            "Opening and closing times are required for " + entry.dayOfWeek() + "."
                    );
                }
                if (entry.openingTime().equals(entry.closingTime())) {
                    throw new AppException(
                            HttpStatus.BAD_REQUEST,
                            "INVALID_HOURS",
                            "Opening and closing times cannot be identical for " + entry.dayOfWeek() + "."
                    );
                }
            }
        }

        hoursRepository.deleteByRestaurantId(restaurant.getId());
        hoursRepository.flush();

        List<RestaurantOperatingHour> entities = entries.stream()
                .map(entry -> new RestaurantOperatingHour(
                        restaurant,
                        entry.dayOfWeek(),
                        entry.isClosed() ? null : entry.openingTime(),
                        entry.isClosed() ? null : entry.closingTime(),
                        entry.isClosed()
                ))
                .toList();

        return mapHoursOrdered(hoursRepository.saveAll(entities));
    }

    @Transactional
    public RestaurantImageUploadResult uploadMyImage(
            UUID ownerUserId,
            MultipartFile file,
            RestaurantImageType imageType
    ) {
        Restaurant restaurant = getOwnedRestaurantEntity(ownerUserId);
        ImageStorageService.StoredImage stored = imageStorageService.store(file);

        int nextOrder = imageRepository
                .findByRestaurantIdOrderByDisplayOrderAscCreatedAtDesc(restaurant.getId())
                .size();
        RestaurantImage image = new RestaurantImage(restaurant, stored.publicUrl(), imageType, nextOrder);
        RestaurantImage saved = imageRepository.save(image);

        if (imageType == RestaurantImageType.LOGO) {
            restaurant.setRestaurantImageUrl(stored.publicUrl());
            restaurantRepository.save(restaurant);
        } else if (imageType == RestaurantImageType.BANNER) {
            restaurant.setBannerImageUrl(stored.publicUrl());
            restaurantRepository.save(restaurant);
        }

        return new RestaurantImageUploadResult(
                saved.getId(),
                saved.getImageUrl(),
                saved.getImageType(),
                stored.contentType(),
                stored.sizeBytes()
        );
    }

    @Transactional(readOnly = true)
    public PublicRestaurantDto getPublicRestaurant(UUID restaurantId) {
        Restaurant restaurant = restaurantRepository
                .findByIdAndApprovalStatusAndActiveTrue(restaurantId, ApprovalStatus.APPROVED)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        return PublicRestaurantDto.from(restaurant);
    }

    @Transactional(readOnly = true)
    public PageResponse<PublicRestaurantDto> listPublicRestaurants(
            int page,
            int size,
            String search,
            String cuisine,
            String city,
            Boolean openOnly,
            String sort
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(50, Math.max(1, size)),
                resolvePublicSort(sort)
        );

        Specification<Restaurant> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("approvalStatus"), ApprovalStatus.APPROVED));
            predicates.add(cb.isTrue(root.get("active")));

            if (Boolean.TRUE.equals(openOnly)) {
                predicates.add(cb.isTrue(root.get("open")));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("restaurantName")), pattern),
                        cb.like(cb.lower(root.get("cuisineTypes")), pattern),
                        cb.like(cb.lower(root.get("city")), pattern)
                ));
            }
            if (cuisine != null && !cuisine.isBlank()) {
                predicates.add(cb.like(
                        cb.lower(root.get("cuisineTypes")),
                        "%" + cuisine.trim().toLowerCase(Locale.ROOT) + "%"
                ));
            }
            if (city != null && !city.isBlank()) {
                predicates.add(cb.equal(
                        cb.lower(root.get("city")),
                        city.trim().toLowerCase(Locale.ROOT)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<PublicRestaurantDto> mapped = restaurantRepository.findAll(spec, pageable)
                .map(PublicRestaurantDto::from);
        return PageResponse.from(mapped);
    }

    private void applyProfileFields(Restaurant r, RestaurantUpsertRequest req) {
        r.setRestaurantName(req.restaurantName().trim());
        r.setDescription(req.description() != null ? req.description().trim() : null);
        r.setEmail(req.email().trim().toLowerCase(Locale.ROOT));
        r.setPhoneNumber(req.phoneNumber().trim());
        r.setAddressLine(req.addressLine().trim());
        r.setCity(req.city().trim());
        r.setState(req.state().trim());
        r.setPostalCode(req.postalCode().trim());
        r.setCountry(req.country() != null && !req.country().isBlank() ? req.country().trim() : "India");
        r.setLatitude(req.latitude());
        r.setLongitude(req.longitude());
        String joinedCuisines = req.cuisineTypes() == null
                ? ""
                : req.cuisineTypes().stream()
                        .filter(s -> s != null && !s.isBlank())
                        .map(String::trim)
                        .distinct()
                        .collect(Collectors.joining(", "));
        r.setCuisineTypes(joinedCuisines);
        r.setAveragePreparationMinutes(req.averagePreparationMinutes());
        r.setMinimumOrderAmount(req.minimumOrderAmount() != null ? req.minimumOrderAmount() : BigDecimal.ZERO);
    }

    private void initializeDefaultHours(Restaurant restaurant) {
        List<RestaurantOperatingHour> defaults = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            defaults.add(new RestaurantOperatingHour(
                    restaurant,
                    day,
                    LocalTime.of(10, 0),
                    LocalTime.of(22, 30),
                    false
            ));
        }
        hoursRepository.saveAll(defaults);
    }

    private List<OperatingHourEntry> mapHoursOrdered(List<RestaurantOperatingHour> rows) {
        Map<DayOfWeek, RestaurantOperatingHour> byDay = rows.stream()
                .collect(Collectors.toMap(RestaurantOperatingHour::getDayOfWeek, Function.identity(), (a, b) -> a));

        List<OperatingHourEntry> ordered = new ArrayList<>();
        for (DayOfWeek day : DayOfWeek.values()) {
            RestaurantOperatingHour h = byDay.get(day);
            if (h != null) {
                ordered.add(new OperatingHourEntry(
                        day,
                        h.getOpeningTime(),
                        h.getClosingTime(),
                        h.isClosed(),
                        h.isOvernight()
                ));
            } else {
                ordered.add(new OperatingHourEntry(day, null, null, true, false));
            }
        }
        return ordered;
    }

    private int calculateCompletion(Restaurant r, long categories, long items) {
        int score = 0;
        if (r.getRestaurantName() != null && !r.getRestaurantName().isBlank()) score += 15;
        if (r.getDescription() != null && !r.getDescription().isBlank()) score += 15;
        if (r.getCuisineTypes() != null && !r.getCuisineTypes().isBlank()) score += 15;
        if (r.getAddressLine() != null && !r.getAddressLine().isBlank()) score += 15;
        if (r.getRestaurantImageUrl() != null && !r.getRestaurantImageUrl().isBlank()) score += 10;
        if (r.getBannerImageUrl() != null && !r.getBannerImageUrl().isBlank()) score += 10;
        if (categories > 0) score += 10;
        if (items > 0) score += 10;
        return Math.min(100, score);
    }

    private String generateUniqueSlug(String name) {
        String base = SlugUtils.slugify(name);
        String candidate = base;
        int suffix = 1;
        while (restaurantRepository.existsBySlug(candidate)) {
            candidate = base + "-" + (++suffix);
        }
        return candidate;
    }

    @Transactional(readOnly = true)
    public List<OperatingHourEntry> getPublicHours(UUID restaurantId) {
        Restaurant restaurant = restaurantRepository
                .findByIdAndApprovalStatusAndActiveTrue(restaurantId, ApprovalStatus.APPROVED)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant", restaurantId));
        return mapHoursOrdered(hoursRepository.findByRestaurantId(restaurant.getId()));
    }

    private Sort resolvePublicSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "open").and(Sort.by(Sort.Direction.ASC, "restaurantName"));
        }
        return switch (sort) {
            case "name_asc" -> Sort.by(Sort.Direction.ASC, "restaurantName");
            case "prep_asc" -> Sort.by(Sort.Direction.ASC, "averagePreparationMinutes");
            case "min_order_asc" -> Sort.by(Sort.Direction.ASC, "minimumOrderAmount");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }

    public record RestaurantImageUploadResult(
            UUID id,
            String imageUrl,
            RestaurantImageType imageType,
            String contentType,
            long sizeBytes
    ) {
    }
}
