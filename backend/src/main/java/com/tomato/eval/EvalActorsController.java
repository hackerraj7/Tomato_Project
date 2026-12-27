package com.tomato.eval;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.tomato.auth.domain.AccountStatus;
import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.JwtService;
import com.tomato.customer.domain.AddressLabel;
import com.tomato.customer.domain.CustomerAddress;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.menu.domain.FoodType;
import com.tomato.menu.domain.MenuCategory;
import com.tomato.menu.domain.MenuItem;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.rider.cache.RiderLocationCache;
import com.tomato.rider.cache.RiderLocationCache.CachedLocation;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.domain.RiderVehicleType;
import com.tomato.rider.domain.RiderVerificationStatus;
import com.tomato.rider.repository.RiderRepository;
import com.tomato.rider.service.PostGisLocationUpdater;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Automated evaluation actor provisioning endpoint.
 * Strictly disabled by default; enable only on isolated test/eval deployments via EVAL_HOOKS_ENABLED=true.
 */
@RestController
@RequestMapping("/api/eval")
@ConditionalOnProperty(name = "app.eval.enabled", havingValue = "true")
@Tag(name = "Eval Hooks", description = "Env-gated automated evaluation actor provisioning (EVAL_HOOKS_ENABLED=true)")
public class EvalActorsController {

    private static final Logger log = LoggerFactory.getLogger(EvalActorsController.class);
    private static final double DEFAULT_LAT = 17.3850;
    private static final double DEFAULT_LNG = 78.4867;

    public record Near(double lat, double lng) {
    }

    public record EvalActorsRequest(
            @Min(0) @Max(500) int riders,
            @Min(0) @Max(100) int restaurants,
            @Min(0) @Max(500) int customers,
            Near near,
            @JsonProperty("rider_capacity") @Min(1) @Max(10) Integer riderCapacity
    ) {
    }

    public record RiderActor(UUID id, String token, int capacity) {
    }

    public record SimpleActor(UUID id, String token) {
    }

    public record EvalActorsResponse(
            List<RiderActor> riders,
            List<SimpleActor> restaurants,
            List<SimpleActor> customers
    ) {
    }

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuCategoryRepository categoryRepository;
    private final MenuItemRepository menuItemRepository;
    private final RiderRepository riderRepository;
    private final CustomerAddressRepository addressRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RiderLocationCache locationCache;
    private final PostGisLocationUpdater postGisUpdater;

    public EvalActorsController(
            UserRepository userRepository,
            RestaurantRepository restaurantRepository,
            MenuCategoryRepository categoryRepository,
            MenuItemRepository menuItemRepository,
            RiderRepository riderRepository,
            CustomerAddressRepository addressRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RiderLocationCache locationCache,
            PostGisLocationUpdater postGisUpdater
    ) {
        this.userRepository = userRepository;
        this.restaurantRepository = restaurantRepository;
        this.categoryRepository = categoryRepository;
        this.menuItemRepository = menuItemRepository;
        this.riderRepository = riderRepository;
        this.addressRepository = addressRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.locationCache = locationCache;
        this.postGisUpdater = postGisUpdater;
    }

    @PostMapping("/actors")
    @Transactional
    @Operation(
            summary = "Provision test riders, restaurants, and customers near a coordinate",
            description = "Enabled only when EVAL_HOOKS_ENABLED=true. Returns exact flat { riders, restaurants, customers } tokens contract."
    )
    public ResponseEntity<EvalActorsResponse> provisionActors(@Valid @RequestBody EvalActorsRequest request) {
        double baseLat = request.near() != null ? request.near().lat() : DEFAULT_LAT;
        double baseLng = request.near() != null ? request.near().lng() : DEFAULT_LNG;
        int capacity = request.riderCapacity() != null ? request.riderCapacity() : 2;
        String batch = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String sharedHash = passwordEncoder.encode("Eval!" + UUID.randomUUID());
        Instant now = Instant.now();

        List<RiderActor> ridersOut = new ArrayList<>(request.riders());
        for (int i = 0; i < request.riders(); i++) {
            String phone = uniquePhone("91", batch, i);
            User user = new User(
                    null,
                    "Eval Rider " + batch + "-" + i,
                    "eval-rider-" + batch + "-" + i + "@tomatolive.eval",
                    phone,
                    sharedHash,
                    UserRole.RIDER,
                    AccountStatus.ACTIVE,
                    null
            );
            user.setEmailVerified(true);
            user = userRepository.save(user);

            double lat = baseLat + ((i % 10) - 5) * 0.0005;
            double lng = baseLng + (((i / 10) % 10) - 5) * 0.0005;

            Rider rider = new Rider(user.getId(), RiderVehicleType.MOTORCYCLE, "EV" + batch.toUpperCase() + i, capacity);
            rider.setVerificationStatus(RiderVerificationStatus.VERIFIED);
            rider.setAvailabilityStatus(RiderAvailabilityStatus.AVAILABLE);
            rider.updateLocation(lat, lng, 5.0, 0.0, 0.0, now, now);
            rider = riderRepository.save(rider);

            postGisUpdater.updateRiderPoint(rider.getId(), lng, lat);
            try {
                locationCache.saveLatestLocation(new CachedLocation(
                        rider.getId(), lat, lng, 5.0, 0.0, 0.0, now, now
                ), true);
            } catch (Exception ex) {
                log.debug("Redis location cache unavailable during eval actor provisioning: {}", ex.getMessage());
            }

            ridersOut.add(new RiderActor(rider.getId(), jwtService.generateAccessToken(user), capacity));
        }

        List<SimpleActor> restaurantsOut = new ArrayList<>(request.restaurants());
        for (int i = 0; i < request.restaurants(); i++) {
            String restName = "Eval Kitchen " + batch + "-" + i;
            User owner = new User(
                    null,
                    "Eval Owner " + batch + "-" + i,
                    "eval-rest-" + batch + "-" + i + "@tomatolive.eval",
                    uniquePhone("92", batch, i),
                    sharedHash,
                    UserRole.RESTAURANT,
                    AccountStatus.ACTIVE,
                    restName
            );
            owner.setEmailVerified(true);
            owner = userRepository.save(owner);

            double lat = baseLat + ((i % 5) - 2) * 0.0004;
            double lng = baseLng + (((i / 5) % 5) - 2) * 0.0004;

            Restaurant restaurant = new Restaurant(owner.getId(), restName, "eval-kitchen-" + batch + "-" + i);
            restaurant.setDescription("Automated evaluation restaurant");
            restaurant.setEmail(owner.getEmail());
            restaurant.setPhoneNumber(owner.getPhoneNumber());
            restaurant.setAddressLine("Eval Street " + (i + 1));
            restaurant.setCity("Hyderabad");
            restaurant.setState("Telangana");
            restaurant.setPostalCode("500001");
            restaurant.setCountry("India");
            restaurant.setLatitude(lat);
            restaurant.setLongitude(lng);
            restaurant.setCuisineTypes("Indian,Fast Food");
            restaurant.setAveragePreparationMinutes(15);
            restaurant.setMinimumOrderAmount(BigDecimal.ZERO);
            restaurant.setApprovalStatus(ApprovalStatus.APPROVED);
            restaurant.setApprovedAt(now);
            restaurant.setActive(true);
            restaurant.setOpen(true);
            restaurant = restaurantRepository.save(restaurant);

            MenuCategory category = categoryRepository.save(
                    new MenuCategory(restaurant, "Eval Specials", "Evaluation menu category", 0)
            );
            MenuItem item = new MenuItem(restaurant, category, "Eval Signature Meal", "eval-meal-" + batch + "-" + i);
            item.setDescription("Standard item provisioned for automated dispatch evaluation.");
            item.setPrice(new BigDecimal("200.00"));
            item.setFoodType(FoodType.VEG);
            item.setPreparationTimeMinutes(10);
            item.setAvailable(true);
            item.setActive(true);
            menuItemRepository.save(item);

            restaurantsOut.add(new SimpleActor(restaurant.getId(), jwtService.generateAccessToken(owner)));
        }

        List<SimpleActor> customersOut = new ArrayList<>(request.customers());
        for (int i = 0; i < request.customers(); i++) {
            User customer = new User(
                    null,
                    "Eval Customer " + batch + "-" + i,
                    "eval-cust-" + batch + "-" + i + "@tomatolive.eval",
                    uniquePhone("93", batch, i),
                    sharedHash,
                    UserRole.CUSTOMER,
                    AccountStatus.ACTIVE,
                    null
            );
            customer.setEmailVerified(true);
            customer = userRepository.save(customer);

            CustomerAddress address = new CustomerAddress(customer.getId());
            address.setAddressLabel(AddressLabel.HOME);
            address.setRecipientName(customer.getFullName());
            address.setPhoneNumber(customer.getPhoneNumber());
            address.setAddressLine("Eval Drop Block " + (i + 1));
            address.setCity("Hyderabad");
            address.setState("Telangana");
            address.setPostalCode("500001");
            address.setCountry("India");
            address.setLatitude(baseLat + 0.01 + ((i % 10) * 0.0005));
            address.setLongitude(baseLng + 0.01 + (((i / 10) % 10) * 0.0005));
            address.setDefault(true);
            addressRepository.save(address);

            customersOut.add(new SimpleActor(customer.getId(), jwtService.generateAccessToken(customer)));
        }

        userRepository.flush();
        log.info("Provisioned eval actors batch={} riders={} restaurants={} customers={} capacity={}",
                batch, ridersOut.size(), restaurantsOut.size(), customersOut.size(), capacity);

        return ResponseEntity.ok(new EvalActorsResponse(ridersOut, restaurantsOut, customersOut));
    }

    private String uniquePhone(String prefix, String batch, int index) {
        // Produce deterministic 12-digit E.164-like numeric string guaranteed unique per batch/index
        long hash = Integer.toUnsignedLong(batch.hashCode()) % 1_000_000L;
        return String.format("+91%s%06d%03d", prefix, hash, index % 1000);
    }
}
