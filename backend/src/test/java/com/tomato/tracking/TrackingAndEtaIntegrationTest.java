package com.tomato.tracking;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.tomato.tracking.hub.OrderTrackingHub;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrackingAndEtaIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebhookSignatureVerifier signatureVerifier;
    @Autowired private DispatchService dispatchService;
    @Autowired private OrderTrackingHub trackingHub;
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
    void trackingPrivacyEtaAuthorizationAndFullDeliveryLifecycle() throws Exception {
        String admin = loginAdmin();
        String owner = registerRestaurant("trk@k.com", "+919800000001", "Live Kitchen");
        String custA = registerCustomer("tca@example.com", "+919800000002");
        String custB = registerCustomer("tcb@example.com", "+919800000003");
        RiderFixture rAssigned = setupVerifiedOnlineRider(admin, "tr1@t.com", "+919800000011", 17.3870, 78.4867);
        RiderFixture rOther = setupVerifiedOnlineRider(admin, "tr2@t.com", "+919800000012", 17.4200, 78.5200);

        String itemId = setupApprovedRestaurantAndItem(admin, owner, "Live Kitchen", 17.3850, 78.4867);
        OrderFixture ord = placeOrderWithCoords(custA, itemId, 17.4050, 78.4967, "trk-ord-1");
        payAndAcceptMarkReady(owner, ord.orderId, ord.total);

        // Unauthorized customer & unassigned rider blocked
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/tracking/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/eta")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rOther.token)))
                .andExpect(status().isForbidden());

        // Before assignment: customer sees NO rider info/location
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/tracking/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedRider").doesNotExist())
                .andExpect(jsonPath("$.data.eta.available").value(true))
                .andExpect(jsonPath("$.data.eta.distanceBasis").value("HAVERSINE_ROAD_APPROX"));

        // Dispatch & assign closest rider (rAssigned)
        dispatchService.processPendingOutbox();
        RiderOffer offer = offerRepository.findByOrderIdAndStatus(
                UUID.fromString(ord.orderId), OfferStatus.PENDING).orElseThrow();
        mockMvc.perform(post("/api/riders/" + rAssigned.riderId + "/offers/" + offer.getId() + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rAssigned.token)))
                .andExpect(status().isOk());

        // Now assigned rider IS visible & authorized; unassigned rider still forbidden
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/tracking/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedRider.riderId").value(rAssigned.riderId))
                .andExpect(jsonPath("$.data.assignedRider.location.fresh").value(true));

        mockMvc.perform(get("/api/orders/" + ord.orderId + "/tracking/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rAssigned.token)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/tracking/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rOther.token)))
                .andExpect(status().isForbidden());

        // SSE stream opens successfully for authorized customer
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/track")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk());

        // Rider streams GPS update -> triggers ETA update
        mockMvc.perform(post("/api/riders/" + rAssigned.riderId + "/location")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rAssigned.token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "latitude", 17.3920, "longitude", 78.4900,
                                "accuracy", 8.0, "timestamp", Instant.now().toString()
                        ))))
                .andExpect(status().isOk());

        // Unassigned rider cannot confirm pickup
        mockMvc.perform(post("/api/riders/me/orders/" + ord.orderId + "/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rOther.token)))
                .andExpect(status().isForbidden());

        // Assigned rider picks up & delivers -> tracking ends cleanly
        mockMvc.perform(post("/api/riders/me/orders/" + ord.orderId + "/pickup")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rAssigned.token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PICKED_UP"));

        mockMvc.perform(get("/api/orders/" + ord.orderId + "/eta")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("EN_ROUTE"))
                .andExpect(jsonPath("$.data.available").value(true));

        mockMvc.perform(post("/api/riders/me/orders/" + ord.orderId + "/deliver")
                        .header(HttpHeaders.AUTHORIZATION, bearer(rAssigned.token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        // After delivery: trackingActive is false, assignedRider cleared for privacy, ETA is TERMINAL
        mockMvc.perform(get("/api/orders/" + ord.orderId + "/tracking/snapshot")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.trackingActive").value(false))
                .andExpect(jsonPath("$.data.assignedRider").doesNotExist())
                .andExpect(jsonPath("$.data.eta.status").value("TERMINAL"));

        assertThat(trackingHub.getTotalEventsPublished()).isGreaterThan(0);
    }

    private record RiderFixture(String riderId, String token) {}
    private record OrderFixture(String orderId, BigDecimal total) {}

    private RiderFixture setupVerifiedOnlineRider(String admin, String email, String phone, double lat, double lng) throws Exception {
        String token = readJson(mockMvc.perform(post("/api/auth/register/rider")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Rider " + email, "email", email, "phoneNumber", phone,
                                "password", "StrongPass!1", "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();

        String riderId = readJson(mockMvc.perform(post("/api/riders/me/profile")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vehicleType", "MOTORCYCLE",
                                "vehicleRegistrationNumber", "TS09" + phone.substring(phone.length() - 4),
                                "maxOrderCapacity", 2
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
                                "availabilityStatus", "AVAILABLE", "hasLocationPermission", true,
                                "latitude", lat, "longitude", lng, "accuracy", 8.0
                        ))))
                .andExpect(status().isOk());
        return new RiderFixture(riderId, token);
    }

    private OrderFixture placeOrderWithCoords(String cust, String itemId, double lat, double lng, String idemKey) throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("menuItemId", itemId, "quantity", 1, "replaceCart", true))))
                .andExpect(status().isOk());

        String addrId = readJson(mockMvc.perform(post("/api/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("addressLabel", "HOME"),
                                Map.entry("recipientName", "Customer"),
                                Map.entry("phoneNumber", "+919333333333"),
                                Map.entry("addressLine", "22 Park St"),
                                Map.entry("city", "Hyderabad"),
                                Map.entry("state", "Telangana"),
                                Map.entry("postalCode", "500033"),
                                Map.entry("country", "India"),
                                Map.entry("latitude", lat),
                                Map.entry("longitude", lng),
                                Map.entry("isDefault", true)
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        JsonNode data = readJson(mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addrId))))
                .andExpect(status().isCreated()).andReturn()).path("data");

        return new OrderFixture(data.path("id").asText(), new BigDecimal(data.path("total").asText()));
    }

    private void payAndAcceptMarkReady(String owner, String orderId, BigDecimal total) throws Exception {
        String raw = "{\"id\":\"evt_" + orderId + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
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
