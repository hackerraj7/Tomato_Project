package com.tomato.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.admin.repository.AdminAuditLogRepository;
import com.tomato.admin.service.AdminAnalyticsService;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.customer.repository.CustomerAddressRepository;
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
import com.tomato.rider.repository.RiderLocationHistoryRepository;
import com.tomato.rider.repository.RiderRepository;
import com.tomato.support.repository.SupportConversationRepository;
import com.tomato.support.repository.SupportMessageRepository;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end journey test covering Phases 1–11 integrated seamlessly:
 * signup -> approve -> menu -> order -> webhook payment -> accept -> READY ->
 * async dispatch -> accept -> GPS -> ETA -> SSE -> pickup -> delivery ->
 * AI support -> admin analytics -> audit logs + cross-role isolation.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EndToEndWorkflowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebhookSignatureVerifier signatureVerifier;
    @Autowired private DispatchService dispatchService;
    @Autowired private AdminAnalyticsService analyticsService;
    @Autowired private AdminAuditLogRepository auditLogRepository;
    @Autowired private NoOpDispatchStreamPublisher streamPublisher;
    @Autowired private NoOpRiderLocationCache locationCache;
    @Autowired private RateLimitService rateLimitService;
    @Autowired private SupportMessageRepository supportMessageRepository;
    @Autowired private SupportConversationRepository supportConversationRepository;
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
    @Autowired private RestaurantAuditLogRepository restAuditLogRepository;
    @Autowired private RestaurantRepository restaurantRepository;
    @Autowired private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetDb() {
        rateLimitService.clearAll();
        analyticsService.invalidateCache();
        streamPublisher.clear();
        locationCache.clearAll();
        auditLogRepository.deleteAll();
        supportMessageRepository.deleteAll();
        supportConversationRepository.deleteAll();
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
        restAuditLogRepository.deleteAll();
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
    void scenarioA_fullSuccessfulDeliveryAndAccessControl() throws Exception {
        // 0. Health check emits X-Request-ID correlation header
        mockMvc.perform(get("/api/health").header("X-Request-ID", "e2e-trace-001"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-ID", "e2e-trace-001"))
                .andExpect(jsonPath("$.status").value("UP"));

        // 1. Register users
        String admin = loginAdmin();
        String owner = register("owner@e2e.com", "+919000000001", "restaurant", "E2E Spice");
        String customer = register("cust@e2e.com", "+919000000002", "customer", null);
        String intruder = register("bad@e2e.com", "+919000000003", "customer", null);
        String rider = register("rider@e2e.com", "+919000000004", "rider", null);

        // 2. Restaurant onboarding + admin approval + menu item
        String restId = readJson(mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("restaurantName", "E2E Spice"), Map.entry("email", "info@e2e.com"),
                                Map.entry("phoneNumber", "+919111111111"), Map.entry("addressLine", "10 Road"),
                                Map.entry("city", "Hyderabad"), Map.entry("state", "Telangana"),
                                Map.entry("postalCode", "500001"), Map.entry("country", "India"),
                                Map.entry("latitude", 17.3850), Map.entry("longitude", 78.4867),
                                Map.entry("cuisineTypes", List.of("Indian")),
                                Map.entry("averagePreparationMinutes", 20), Map.entry("minimumOrderAmount", 50.00)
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
        String itemId = readJson(mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId, "itemName", "Hyderabadi Biryani", "price", 300.00,
                                "foodType", "NON_VEG", "preparationTimeMinutes", 20, "isAvailable", true
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        // 3. Rider onboarding + verification + online with GPS
        String riderId = readJson(mockMvc.perform(post("/api/riders/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rider))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleType\":\"MOTORCYCLE\",\"vehicleRegistrationNumber\":\"TS09E2E1\",\"maxOrderCapacity\":2}"))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();
        mockMvc.perform(patch("/api/admin/riders/" + riderId + "/verification")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationStatus\":\"VERIFIED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/riders/me/availability")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rider))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"AVAILABLE\",\"hasLocationPermission\":true,\"latitude\":17.3870,\"longitude\":78.4867,\"accuracy\":8.0}"))
                .andExpect(status().isOk());

        // 4. Customer cart, address & idempotent order creation
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("menuItemId", itemId, "quantity", 1, "replaceCart", true))))
                .andExpect(status().isOk());
        String addrId = readJson(mockMvc.perform(post("/api/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("addressLabel", "HOME"), Map.entry("recipientName", "E2E Customer"),
                                Map.entry("phoneNumber", "+919333333333"), Map.entry("addressLine", "42 Hills"),
                                Map.entry("city", "Hyderabad"), Map.entry("state", "Telangana"),
                                Map.entry("postalCode", "500033"), Map.entry("country", "India"),
                                Map.entry("latitude", 17.4050), Map.entry("longitude", 78.4967), Map.entry("isDefault", true)
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        JsonNode ordData = readJson(mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .header("Idempotency-Key", "e2e-order-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addrId))))
                .andExpect(status().isCreated()).andReturn()).path("data");
        String orderId = ordData.path("id").asText();
        BigDecimal total = new BigDecimal(ordData.path("total").asText());

        // 5. Payment intent + signed webhook verification
        mockMvc.perform(post("/api/payments/orders/" + orderId + "/intent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isCreated());
        String whBody = "{\"id\":\"evt_e2e_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":" + total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signatureVerifier.signForLocalSimulation(whBody, Instant.now().getEpochSecond()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(whBody))
                .andExpect(status().isOk());

        // 6. Restaurant accepts & marks READY -> async dispatch outbox created
        mockMvc.perform(post("/api/restaurants/me/orders/" + orderId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/restaurants/me/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk());

        // 7. Dispatch worker assigns rider
        assertThat(dispatchService.processPendingOutbox()).isEqualTo(1);
        RiderOffer offer = offerRepository.findByOrderIdAndStatus(UUID.fromString(orderId), OfferStatus.PENDING).orElseThrow();
        mockMvc.perform(post("/api/riders/" + riderId + "/offers/" + offer.getId() + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rider)))
                .andExpect(status().isOk());

        // 8. Rider updates GPS -> ETA & live tracking active
        mockMvc.perform(post("/api/riders/" + riderId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rider))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.3920, "longitude", 78.4900, "accuracy", 7.5, "timestamp", Instant.now().toString()
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId + "/eta")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.available").value(true));

        // 9. Access control check (Scenario F)
        mockMvc.perform(get("/api/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(intruder)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/support/chat")
                        .header(HttpHeaders.AUTHORIZATION, bearer(intruder))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Where is my order?", "orderId", orderId))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer)))
                .andExpect(status().isForbidden());

        // 10. Rider pickup & delivery completion
        mockMvc.perform(post("/api/riders/me/orders/" + orderId + "/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rider)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PICKED_UP"));
        mockMvc.perform(post("/api/riders/me/orders/" + orderId + "/deliver")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rider)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        // 11. AI Support reports real DELIVERED status
        mockMvc.perform(post("/api/support/chat")
                        .header(HttpHeaders.AUTHORIZATION, bearer(customer))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Where is my order?", "orderId", orderId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message").value(org.hamcrest.Matchers.containsString("DELIVERED")));

        // 12. Admin dashboard & audit log reflect real persisted data
        analyticsService.invalidateCache();
        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOrders").value(1))
                .andExpect(jsonPath("$.data.completedOrders").value(1))
                .andExpect(jsonPath("$.data.grossSuccessfulPaymentVolume").value(total.doubleValue()));

        assertThat(orderHistoryRepository.findByOrderIdOrderByCreatedAtAsc(UUID.fromString(orderId))).hasSizeGreaterThanOrEqualTo(5);
        assertThat(auditLogRepository.count()).isGreaterThanOrEqualTo(2);
    }

    private String register(String email, String phone, String type, String restName) throws Exception {
        Map<String, Object> body = "restaurant".equals(type)
                ? Map.of("fullName", "Owner", "restaurantName", restName, "email", email, "phoneNumber", phone, "password", "StrongPass!1", "confirmPassword", "StrongPass!1")
                : Map.of("fullName", "User " + type, "email", email, "phoneNumber", phone, "password", "StrongPass!1", "confirmPassword", "StrongPass!1");
        return readJson(mockMvc.perform(post("/api/auth/register/" + type)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "admin@tomatolive.test", "password", "AdminStrong!Password1"))))
                .andExpect(status().isOk()).andReturn()).path("data").path("accessToken").asText();
    }

    private JsonNode readJson(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
