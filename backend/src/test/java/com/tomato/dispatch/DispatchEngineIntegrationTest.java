package com.tomato.dispatch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.dispatch.domain.DispatchJob;
import com.tomato.dispatch.domain.DispatchJobStatus;
import com.tomato.dispatch.domain.OfferStatus;
import com.tomato.dispatch.domain.RiderOffer;
import com.tomato.dispatch.queue.NoOpDispatchStreamPublisher;
import com.tomato.dispatch.repository.DispatchAttemptRepository;
import com.tomato.dispatch.repository.DispatchJobRepository;
import com.tomato.dispatch.repository.DispatchOutboxRepository;
import com.tomato.dispatch.repository.RiderAssignmentRepository;
import com.tomato.dispatch.repository.RiderOfferRepository;
import com.tomato.dispatch.service.DispatchService;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.order.repository.CartItemRepository;
import com.tomato.order.repository.OrderItemRepository;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.repository.OrderStatusHistoryRepository;
import com.tomato.order.repository.ShoppingCartRepository;
import com.tomato.payment.repository.PaymentRepository;
import com.tomato.payment.repository.PaymentWebhookEventRepository;
import com.tomato.payment.security.WebhookSignatureVerifier;
import com.tomato.restaurant.repository.RestaurantAuditLogRepository;
import com.tomato.restaurant.repository.RestaurantImageRepository;
import com.tomato.restaurant.repository.RestaurantOperatingHourRepository;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.rider.cache.NoOpRiderLocationCache;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import com.tomato.rider.repository.RiderLocationHistoryRepository;
import com.tomato.rider.repository.RiderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DispatchEngineIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebhookSignatureVerifier signatureVerifier;
    @Autowired private DispatchService dispatchService;
    @Autowired private NoOpDispatchStreamPublisher streamPublisher;
    @Autowired private NoOpRiderLocationCache locationCache;
    @Autowired private RateLimitService rateLimitService;
    @Autowired private DispatchAttemptRepository attemptRepository;
    @Autowired private RiderOfferRepository offerRepository;
    @Autowired private RiderAssignmentRepository assignmentRepository;
    @Autowired private DispatchJobRepository jobRepository;
    @Autowired private DispatchOutboxRepository outboxRepository;
    @Autowired private RiderLocationHistoryRepository riderHistoryRepository;
    @Autowired private RiderRepository riderRepository;
    @Autowired private OrderStatusHistoryRepository orderHistoryRepository;
    @Autowired private PaymentWebhookEventRepository webhookEventRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private CartItemRepository cartItemRepository;
    @Autowired private ShoppingCartRepository shoppingCartRepository;
    @Autowired private CustomerAddressRepository addressRepository;
    @Autowired private MenuItemRepository menuItemRepository;
    @Autowired private MenuCategoryRepository menuCategoryRepository;
    @Autowired private RestaurantImageRepository imageRepository;
    @Autowired private RestaurantOperatingHourRepository hoursRepository;
    @Autowired private RestaurantAuditLogRepository auditLogRepository;
    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetDb() {
        rateLimitService.clearAll();
        streamPublisher.clear();
        locationCache.clearAll();
        attemptRepository.deleteAll();
        offerRepository.deleteAll();
        assignmentRepository.deleteAll();
        jobRepository.deleteAll();
        outboxRepository.deleteAll();
        orderHistoryRepository.deleteAll();
        webhookEventRepository.deleteAll();
        paymentRepository.deleteAll();
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
        cartItemRepository.deleteAll();
        shoppingCartRepository.deleteAll();
        addressRepository.deleteAll();
        menuItemRepository.deleteAll();
        menuCategoryRepository.deleteAll();
        imageRepository.deleteAll();
        hoursRepository.deleteAll();
        auditLogRepository.deleteAll();
        riderHistoryRepository.deleteAll();
        riderRepository.deleteAll();
        restaurantRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(u -> !"admin@tomatolive.test".equalsIgnoreCase(u.getEmail()))
                .forEach(userRepository::delete);
    }

    @Test
    void asyncOutboxSelectsNearestEligibleDeclineFallsBackAndAtomicAccept() throws Exception {
        String admin = loginAdmin();
        String owner = registerRestaurant("disp@k.com", "+919700000001", "Dispatch Kitchen");
        String cust = registerCustomer("dc@example.com", "+919700000002");

        // Restaurant at Hyderabad center (17.3850, 78.4867)
        String itemId = setupApprovedRestaurantAndItem(admin, owner, "Dispatch Kitchen", 17.3850, 78.4867);

        // Rider 1 (closest, 500m away, verified, online, capacity 2)
        RiderFixture r1 = setupVerifiedOnlineRider(admin, "r1@t.com", "+919700000011", 17.3890, 78.4867, 2);
        // Rider 2 (second closest, ~1.6km away, verified, online, capacity 2)
        RiderFixture r2 = setupVerifiedOnlineRider(admin, "r2@t.com", "+919700000012", 17.3990, 78.4867, 2);
        // Rider 3 (far outside 10km radius -> MUST be excluded)
        setupVerifiedOnlineRider(admin, "r3@t.com", "+919700000013", 17.6000, 78.8000, 2);

        OrderFixture ord = placePayAcceptAndMarkReady(owner, cust, itemId, "ord-disp-1");

        // 1. Outbox event persisted; dispatch NOT executed synchronously inside HTTP request
        assertThat(outboxRepository.existsByOrderIdAndEventType(UUID.fromString(ord.orderId), "ORDER_READY")).isTrue();
        assertThat(jobRepository.findByOrderId(UUID.fromString(ord.orderId))).isEmpty();

        // 2. Background worker processes outbox & creates offer for closest eligible rider (r1)
        int processed = dispatchService.processPendingOutbox();
        assertThat(processed).isEqualTo(1);
        assertThat(streamPublisher.getPublishedEvents()).hasSize(1);

        // Duplicate dispatch call creates NO second active offer
        dispatchService.dispatchOrder(UUID.fromString(ord.orderId));
        assertThat(offerRepository.findByOrderId(UUID.fromString(ord.orderId))).hasSize(1);

        // 3. Exact required GET /api/riders/{id}/offers contract
        MvcResult r1Offers = mockMvc.perform(get("/api/riders/" + r1.riderId + "/offers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(r1.token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offers[0].offer_id").isNotEmpty())
                .andExpect(jsonPath("$.offers[0].order_id").value(ord.orderId))
                .andReturn();
        String offer1Id = readJson(r1Offers).path("offers").get(0).path("offer_id").asText();

        // Unauthorized rider cannot accept r1's offer
        mockMvc.perform(post("/api/riders/" + r2.riderId + "/offers/" + offer1Id + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(r2.token)))
                .andExpect(status().isForbidden());

        // 4. r1 declines -> dispatch automatically offers to next closest eligible rider (r2)
        mockMvc.perform(post("/api/riders/" + r1.riderId + "/offers/" + offer1Id + "/decline")
                        .header(HttpHeaders.AUTHORIZATION, bearer(r1.token)))
                .andExpect(status().isOk());

        MvcResult r2Offers = mockMvc.perform(get("/api/riders/" + r2.riderId + "/offers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(r2.token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.offers[0].order_id").value(ord.orderId))
                .andReturn();
        String offer2Id = readJson(r2Offers).path("offers").get(0).path("offer_id").asText();

        // 5. Concurrent acceptance by r2 -> exactly ONE 200, ONE 409
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/riders/" + r2.riderId + "/offers/" + offer2Id + "/accept")
                                .header(HttpHeaders.AUTHORIZATION, bearer(r2.token)))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/riders/" + r2.riderId + "/offers/" + offer2Id + "/accept")
                                .header(HttpHeaders.AUTHORIZATION, bearer(r2.token)))
                        .andReturn().getResponse().getStatus();
            });
            ready.await();
            start.countDown();
            assertThat(List.of(
                    f1.get(15, java.util.concurrent.TimeUnit.SECONDS),
                    f2.get(15, java.util.concurrent.TimeUnit.SECONDS)
            )).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdown();
        }

        // Order remains READY (not PICKED_UP), rider active order count incremented to 1/2
        mockMvc.perform(get("/api/restaurants/me/orders/" + ord.orderId + "/dispatch")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.data.assignedRiderId").value(r2.riderId));

        Rider updatedR2 = riderRepository.findById(UUID.fromString(r2.riderId)).orElseThrow();
        assertThat(updatedR2.getActiveOrderCount()).isEqualTo(1);
        assertThat(updatedR2.getAvailabilityStatus()).isEqualTo(RiderAvailabilityStatus.AVAILABLE);

        // Admin metrics API works
        mockMvc.perform(get("/api/admin/dispatch/metrics")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedJobs").value(1))
                .andExpect(jsonPath("$.data.offersDeclined").value(1))
                .andExpect(jsonPath("$.data.offersAccepted").value(1));
    }

    @Test
    void expiredOfferCannotBeAcceptedAndNoRiderMarksExhausted() throws Exception {
        String admin = loginAdmin();
        String owner = registerRestaurant("exp@k.com", "+919700000021", "Expiry Kitchen");
        String cust = registerCustomer("ec@example.com", "+919700000022");
        String itemId = setupApprovedRestaurantAndItem(admin, owner, "Expiry Kitchen", 17.3850, 78.4867);

        // No riders -> EXHAUSTED
        OrderFixture noRiderOrder = placePayAcceptAndMarkReady(owner, cust, itemId, "ord-norider");
        dispatchService.processPendingOutbox();
        DispatchJob job = jobRepository.findByOrderId(UUID.fromString(noRiderOrder.orderId)).orElseThrow();
        assertThat(job.getStatus()).isEqualTo(DispatchJobStatus.EXHAUSTED);

        // Add rider and create manually expired offer -> accept rejected
        RiderFixture r = setupVerifiedOnlineRider(admin, "rexp@t.com", "+919700000023", 17.3860, 78.4867, 1);
        OrderFixture expOrd = placePayAcceptAndMarkReady(owner, cust, itemId, "ord-exp");
        dispatchService.processPendingOutbox();

        RiderOffer pending = offerRepository.findByOrderIdAndStatus(UUID.fromString(expOrd.orderId), OfferStatus.PENDING).orElseThrow();
        offerRepository.delete(pending);
        RiderOffer expired = offerRepository.saveAndFlush(new RiderOffer(
                pending.getDispatchJobId(),
                pending.getOrderId(),
                pending.getRiderId(),
                pending.getDistanceMeters(),
                Instant.now().minusSeconds(60),
                Instant.now().minusSeconds(5)
        ));

        mockMvc.perform(post("/api/riders/" + r.riderId + "/offers/" + expired.getId() + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(r.token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OFFER_EXPIRED"));
    }

    private record RiderFixture(String riderId, String token) {}
    private record OrderFixture(String orderId, BigDecimal total) {}

    private RiderFixture setupVerifiedOnlineRider(String admin, String email, String phone, double lat, double lng, int cap) throws Exception {
        String token = readJson(mockMvc.perform(post("/api/auth/register/rider")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Rider " + email,
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();

        String riderId = readJson(mockMvc.perform(post("/api/riders/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vehicleType", "MOTORCYCLE",
                                "vehicleRegistrationNumber", "TS09" + phone.substring(phone.length() - 4),
                                "maxOrderCapacity", cap
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        mockMvc.perform(patch("/api/admin/riders/" + riderId + "/verification")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationStatus\":\"VERIFIED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/riders/me/availability")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "availabilityStatus", "AVAILABLE",
                                "hasLocationPermission", true,
                                "latitude", lat,
                                "longitude", lng,
                                "accuracy", 10.0
                        ))))
                .andExpect(status().isOk());

        return new RiderFixture(riderId, token);
    }

    private OrderFixture placePayAcceptAndMarkReady(String owner, String cust, String itemId, String idemKey) throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("menuItemId", itemId, "quantity", 1, "replaceCart", true))))
                .andExpect(status().isOk());

        String addrId = readJson(mockMvc.perform(post("/api/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "addressLabel", "HOME", "recipientName", "Customer", "phoneNumber", "+919333333333",
                                "addressLine", "22 Park St", "city", "Hyderabad", "state", "Telangana",
                                "postalCode", "500033", "country", "India", "isDefault", true
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        JsonNode data = readJson(mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addrId))))
                .andExpect(status().isCreated()).andReturn()).path("data");

        String orderId = data.path("id").asText();
        BigDecimal total = new BigDecimal(data.path("total").asText());

        String raw = "{\"id\":\"evt_" + idemKey + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":" + total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signatureVerifier.signForLocalSimulation(raw, Instant.now().getEpochSecond()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(raw))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/restaurants/me/orders/" + orderId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/restaurants/me/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk());

        return new OrderFixture(orderId, total);
    }

    private String setupApprovedRestaurantAndItem(String admin, String owner, String name, double lat, double lng) throws Exception {
        String restId = readJson(mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("restaurantName", name),
                                Map.entry("email", name.toLowerCase().replace(" ", "") + "@k.com"),
                                Map.entry("phoneNumber", "+919111111111"),
                                Map.entry("addressLine", "1 Main Rd"),
                                Map.entry("city", "Hyderabad"),
                                Map.entry("state", "Telangana"),
                                Map.entry("postalCode", "500001"),
                                Map.entry("country", "India"),
                                Map.entry("latitude", lat),
                                Map.entry("longitude", lng),
                                Map.entry("cuisineTypes", List.of("Indian")),
                                Map.entry("averagePreparationMinutes", 20),
                                Map.entry("minimumOrderAmount", 50.00)
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        mockMvc.perform(patch("/api/admin/restaurants/" + restId + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approvalStatus\":\"APPROVED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/restaurants/me/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":true}"))
                .andExpect(status().isOk());

        String catId = readJson(mockMvc.perform(post("/api/restaurants/me/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryName\":\"Mains\",\"isActive\":true}"))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        return readJson(mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId, "itemName", "Biryani", "price", 240.00,
                                "foodType", "VEG", "preparationTimeMinutes", 15, "isAvailable", true
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();
    }

    private String registerCustomer(String email, String phone) throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Customer", "email", email, "phoneNumber", phone,
                                "password", "StrongPass!1", "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String registerRestaurant(String email, String phone, String name) throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/register/restaurant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Owner", "restaurantName", name, "email", email, "phoneNumber", phone,
                                "password", "StrongPass!1", "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test", "password", "AdminStrong!Password1"
                        ))))
                .andExpect(status().isOk()).andReturn()).path("data").path("accessToken").asText();
    }

    private JsonNode readJson(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
