package com.tomato.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.dispatch.repository.DispatchAttemptRepository;
import com.tomato.dispatch.repository.DispatchJobRepository;
import com.tomato.dispatch.repository.DispatchOutboxRepository;
import com.tomato.dispatch.repository.RiderAssignmentRepository;
import com.tomato.dispatch.repository.RiderOfferRepository;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.repository.CartItemRepository;
import com.tomato.order.repository.OrderItemRepository;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.repository.OrderStatusHistoryRepository;
import com.tomato.order.repository.ShoppingCartRepository;
import com.tomato.order.service.OrderLifecycleService;
import com.tomato.payment.repository.PaymentRepository;
import com.tomato.payment.repository.PaymentWebhookEventRepository;
import com.tomato.payment.security.WebhookSignatureVerifier;
import com.tomato.restaurant.repository.RestaurantAuditLogRepository;
import com.tomato.restaurant.repository.RestaurantImageRepository;
import com.tomato.restaurant.repository.RestaurantOperatingHourRepository;
import com.tomato.restaurant.repository.RestaurantRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderLifecycleIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebhookSignatureVerifier signatureVerifier;
    @Autowired private OrderLifecycleService lifecycleService;
    @Autowired private RateLimitService rateLimitService;
    @Autowired private OrderStatusHistoryRepository historyRepository;
    @Autowired private DispatchAttemptRepository dispatchAttemptRepository;
    @Autowired private RiderAssignmentRepository riderAssignmentRepository;
    @Autowired private RiderOfferRepository riderOfferRepository;
    @Autowired private DispatchJobRepository dispatchJobRepository;
    @Autowired private DispatchOutboxRepository dispatchOutboxRepository;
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
        dispatchAttemptRepository.deleteAll();
        riderOfferRepository.deleteAll();
        riderAssignmentRepository.deleteAll();
        dispatchJobRepository.deleteAll();
        dispatchOutboxRepository.deleteAll();
        historyRepository.deleteAll();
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
        restaurantRepository.deleteAll();
        passwordResetTokenRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(u -> !"admin@tomatolive.test".equalsIgnoreCase(u.getEmail()))
                .forEach(userRepository::delete);
    }

    @Test
    void fullPaidOrderLifecycleHistoryAndAuthorization() throws Exception {
        String admin = loginAdmin();
        String ownerA = registerRestaurant("oa@k.com", "+919500000001", "Tandoor Express");
        String ownerB = registerRestaurant("ob@k.com", "+919500000002", "Other Kitchen");
        String custA = registerCustomer("ca@example.com", "+919500000003");
        String custB = registerCustomer("cb@example.com", "+919500000004");

        String itemId = setupApprovedRestaurantAndItem(admin, ownerA, "Tandoor Express");
        setupApprovedRestaurantAndItem(admin, ownerB, "Other Kitchen");
        OrderFixture fixture = placeOrder(custA, itemId, "lc-idem-1");

        // Unpaid order cannot be accepted by restaurant
        mockMvc.perform(post("/api/restaurants/me/orders/" + fixture.orderId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_REQUIRED"));

        // Complete payment via signed webhook
        payOrderViaWebhook(fixture.orderId, fixture.total, "evt-lc-pay-1");

        // Cross-restaurant & cross-customer access denied
        mockMvc.perform(post("/api/restaurants/me/orders/" + fixture.orderId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/orders/" + fixture.orderId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB)))
                .andExpect(status().isNotFound());

        // Accept paid order -> ACCEPTED
        mockMvc.perform(post("/api/restaurants/me/orders/" + fixture.orderId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.data.acceptedAt").isNotEmpty());

        // Duplicate acceptance rejected
        mockMvc.perform(post("/api/restaurants/me/orders/" + fixture.orderId + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA)))
                .andExpect(status().isConflict());

        // Customer cannot cancel after restaurant accepted
        mockMvc.perform(post("/api/orders/" + fixture.orderId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Changed mind\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCELLATION_NOT_ALLOWED"));

        // Restaurant moves ACCEPTED -> PREPARING -> READY
        mockMvc.perform(patch("/api/restaurants/me/orders/" + fixture.orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PREPARING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PREPARING"))
                .andExpect(jsonPath("$.data.preparingStartedAt").isNotEmpty());

        mockMvc.perform(patch("/api/restaurants/me/orders/" + fixture.orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READY"))
                .andExpect(jsonPath("$.data.readyAt").isNotEmpty());

        // Restaurant cannot move READY -> PICKED_UP
        mockMvc.perform(patch("/api/restaurants/me/orders/" + fixture.orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PICKED_UP\"}"))
                .andExpect(status().isForbidden());

        // Rider transition hook completes READY -> PICKED_UP -> DELIVERED
        UUID oid = UUID.fromString(fixture.orderId);
        lifecycleService.transitionOrderAsRole(null, "RIDER", oid, OrderStatus.PICKED_UP, "Picked up by rider");
        assertThatThrownBy(() -> lifecycleService.transitionOrderAsRole(
                null, "RIDER", oid, OrderStatus.CANCELLED, "Cannot cancel"))
                .hasMessageContaining("after pickup");
        lifecycleService.transitionOrderAsRole(null, "RIDER", oid, OrderStatus.DELIVERED, "Delivered to customer");

        // Verify complete chronological history
        mockMvc.perform(get("/api/orders/" + fixture.orderId + "/history")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(6))
                .andExpect(jsonPath("$.data[0].newStatus").value("PLACED"))
                .andExpect(jsonPath("$.data[1].newStatus").value("ACCEPTED"))
                .andExpect(jsonPath("$.data[2].newStatus").value("PREPARING"))
                .andExpect(jsonPath("$.data[3].newStatus").value("READY"))
                .andExpect(jsonPath("$.data[4].newStatus").value("PICKED_UP"))
                .andExpect(jsonPath("$.data[5].newStatus").value("DELIVERED"));
    }

    @Test
    void paidRejectionAndCustomerCancellationFlagRefundWithoutMarkingRefunded() throws Exception {
        String admin = loginAdmin();
        String owner = registerRestaurant("rej@k.com", "+919500000011", "Spice Hub");
        String cust = registerCustomer("rc@example.com", "+919500000012");
        String itemId = setupApprovedRestaurantAndItem(admin, owner, "Spice Hub");

        // Case 1: Restaurant rejects paid order
        OrderFixture f1 = placeOrder(cust, itemId, "rej-idem-1");
        payOrderViaWebhook(f1.orderId, f1.total, "evt-rej-pay-1");

        // Empty reason rejected
        mockMvc.perform(post("/api/restaurants/me/orders/" + f1.orderId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/restaurants/me/orders/" + f1.orderId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Ingredient unavailable\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledByRole").value("RESTAURANT"))
                .andExpect(jsonPath("$.data.cancellationReason").value("Ingredient unavailable"))
                .andExpect(jsonPath("$.data.refundRequired").value(true))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCEEDED"));

        // Case 2: Customer cancels paid PLACED order
        OrderFixture f2 = placeOrder(cust, itemId, "can-idem-2");
        payOrderViaWebhook(f2.orderId, f2.total, "evt-can-pay-2");

        mockMvc.perform(post("/api/orders/" + f2.orderId + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Ordered by mistake\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledByRole").value("CUSTOMER"))
                .andExpect(jsonPath("$.data.refundRequired").value(true))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCEEDED"));
    }

    @Test
    void concurrentAcceptanceAllowsExactlyOneWinnerAndOneHistoryRecord() throws Exception {
        String admin = loginAdmin();
        String owner = registerRestaurant("conc@k.com", "+919500000021", "Race Kitchen");
        String cust = registerCustomer("cc@example.com", "+919500000022");
        String itemId = setupApprovedRestaurantAndItem(admin, owner, "Race Kitchen");
        OrderFixture f = placeOrder(cust, itemId, "conc-idem-1");
        payOrderViaWebhook(f.orderId, f.total, "evt-conc-pay-1");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> a = pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/restaurants/me/orders/" + f.orderId + "/accept")
                                .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> b = pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/restaurants/me/orders/" + f.orderId + "/accept")
                                .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                        .andReturn().getResponse().getStatus();
            });
            ready.await();
            start.countDown();

            List<Integer> statuses = List.of(a.get(), b.get());
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdown();
        }

        long acceptedEntries = historyRepository.findByOrderIdOrderByCreatedAtAsc(UUID.fromString(f.orderId))
                .stream()
                .filter(h -> h.getNewStatus() == OrderStatus.ACCEPTED)
                .count();
        assertThat(acceptedEntries).isEqualTo(1);
    }

    private void payOrderViaWebhook(String orderId, BigDecimal total, String eventId) throws Exception {
        String raw = "{\"id\":\"" + eventId + "\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":" + total.toPlainString() + "}}";
        String sig = signatureVerifier.signForLocalSimulation(raw, Instant.now().getEpochSecond());
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(raw))
                .andExpect(status().isOk());
    }

    private record OrderFixture(String orderId, BigDecimal total) {}

    private String setupApprovedRestaurantAndItem(String admin, String owner, String name) throws Exception {
        MvcResult rest = mockMvc.perform(post("/api/restaurants")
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
                                Map.entry("cuisineTypes", List.of("Indian")),
                                Map.entry("averagePreparationMinutes", 20),
                                Map.entry("minimumOrderAmount", 50.00)
                        ))))
                .andExpect(status().isCreated()).andReturn();
        String restId = readJson(rest).path("data").path("id").asText();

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
                                "categoryId", catId,
                                "itemName", "Paneer Butter Masala",
                                "price", 240.00,
                                "foodType", "VEG",
                                "preparationTimeMinutes", 15,
                                "isAvailable", true
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();
    }

    private OrderFixture placeOrder(String custToken, String itemId, String idemKey) throws Exception {
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuItemId", itemId,
                                "quantity", 1,
                                "replaceCart", true
                        ))))
                .andExpect(status().isOk());

        String addrId = readJson(mockMvc.perform(post("/api/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "addressLabel", "HOME",
                                "recipientName", "Customer",
                                "phoneNumber", "+919333333333",
                                "addressLine", "22 Park St",
                                "city", "Hyderabad",
                                "state", "Telangana",
                                "postalCode", "500033",
                                "country", "India",
                                "isDefault", true
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        JsonNode data = readJson(mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .header("Idempotency-Key", idemKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addrId))))
                .andExpect(status().isCreated()).andReturn()).path("data");

        return new OrderFixture(data.path("id").asText(), new BigDecimal(data.path("total").asText()));
    }

    private String registerCustomer(String email, String phone) throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Customer",
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String registerRestaurant(String email, String phone, String name) throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/register/restaurant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Owner",
                                "restaurantName", name,
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        return readJson(mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test",
                                "password", "AdminStrong!Password1"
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
