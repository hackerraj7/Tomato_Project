package com.tomato.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.customer.repository.CustomerAddressRepository;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
import com.tomato.order.repository.CartItemRepository;
import com.tomato.order.repository.OrderItemRepository;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.repository.ShoppingCartRepository;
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
class PaymentIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebhookSignatureVerifier signatureVerifier;
    @Autowired private RateLimitService rateLimitService;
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
    void fullPaymentWebhookLifecycleVerificationIdempotencyAndSecurity() throws Exception {
        String custA = registerCustomer("pa@example.com", "+919400000001");
        String custB = registerCustomer("pb@example.com", "+919400000002");
        OrderFixture fixture = createPlacedOrder(custA);

        // Unauthorized customer B cannot initiate or inspect customer A's payment
        mockMvc.perform(post("/api/payments/orders/" + fixture.orderId + "/intent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/payments/orders/" + fixture.orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB)))
                .andExpect(status().isNotFound());

        // Customer A initiates payment intent
        mockMvc.perform(post("/api/payments/orders/" + fixture.orderId + "/intent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .header("Idempotency-Key", "pay-idem-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.amount").value(fixture.total.doubleValue()));

        // Invalid signature rejected
        String badBody = "{\"id\":\"evt-bad\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + fixture.orderId + "\",\"amount\":" + fixture.total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", "t=" + Instant.now().getEpochSecond() + ",v1=badhash")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_WEBHOOK_SIGNATURE"));

        // Expired timestamp rejected
        long expiredTs = Instant.now().getEpochSecond() - 600;
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signatureVerifier.signForLocalSimulation(badBody, expiredTs))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(badBody))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("EXPIRED_WEBHOOK_TIMESTAMP"));

        // Wrong payment amount rejected
        String wrongAmountBody = "{\"id\":\"evt-amt\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + fixture.orderId + "\",\"amount\":1.00}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signNow(wrongAmountBody))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongAmountBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PAYMENT_AMOUNT_MISMATCH"));

        // Failed payment webhook marks FAILED and allows safe retry
        String failBody = "{\"id\":\"evt-fail-1\",\"type\":\"payment.failed\",\"data\":{\"order_id\":\""
                + fixture.orderId + "\",\"amount\":" + fixture.total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signNow(failBody))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(failBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"));

        mockMvc.perform(get("/api/payments/orders/" + fixture.orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderPaymentStatus").value("FAILED"))
                .andExpect(jsonPath("$.data.eligibleForRestaurantAcceptance").value(false));

        // Retry intent creates a new PENDING attempt
        mockMvc.perform(post("/api/payments/orders/" + fixture.orderId + "/intent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"CARD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        // Valid payment.succeeded webhook updates payment & order payment_status to SUCCEEDED while order status stays PLACED
        String successBody = "{\"id\":\"evt-ok-1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + fixture.orderId + "\",\"amount\":" + fixture.total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signNow(successBody))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"));

        // Duplicate webhook event is ignored idempotently
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signNow(successBody))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(successBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duplicate").value(true));

        // Late failure webhook does NOT downgrade SUCCEEDED order
        String lateFailBody = "{\"id\":\"evt-late-fail\",\"type\":\"payment.failed\",\"data\":{\"order_id\":\""
                + fixture.orderId + "\",\"amount\":" + fixture.total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signNow(lateFailBody))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lateFailBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IGNORED_ALREADY_SUCCEEDED"));

        // Order remains PLACED with paymentStatus SUCCEEDED and eligible for Phase 6
        mockMvc.perform(get("/api/orders/" + fixture.orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PLACED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCEEDED"));

        assertThat(paymentRepository.findByOrderIdOrderByCreatedAtDesc(
                java.util.UUID.fromString(fixture.orderId))).hasSize(2);
    }

    @Test
    void concurrentDuplicateWebhooksAreProcessedOnce() throws Exception {
        String cust = registerCustomer("conc@example.com", "+919400000010");
        OrderFixture fixture = createPlacedOrder(cust);

        mockMvc.perform(post("/api/payments/orders/" + fixture.orderId + "/intent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isCreated());

        String rawBody = "{\"id\":\"evt-concurrent-1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + fixture.orderId + "\",\"amount\":" + fixture.total.toPlainString() + "}}";
        String sig = signNow(rawBody);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/payments/webhook")
                                .header("X-Signature", sig)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(rawBody))
                        .andReturn().getResponse().getStatus();
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/payments/webhook")
                                .header("X-Signature", sig)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(rawBody))
                        .andReturn().getResponse().getStatus();
            });
            ready.await();
            start.countDown();
            assertThat(f1.get()).isEqualTo(200);
            assertThat(f2.get()).isEqualTo(200);
        } finally {
            pool.shutdown();
        }

        assertThat(webhookEventRepository.existsByEventId("evt-concurrent-1")).isTrue();
        assertThat(webhookEventRepository.count()).isEqualTo(1);
        mockMvc.perform(get("/api/orders/" + fixture.orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PLACED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCEEDED"));
    }

    private String signNow(String rawBody) {
        return signatureVerifier.signForLocalSimulation(rawBody, Instant.now().getEpochSecond());
    }

    private record OrderFixture(String orderId, BigDecimal total) {}

    private OrderFixture createPlacedOrder(String custToken) throws Exception {
        String admin = loginAdmin();
        String owner = registerRestaurant("po@k.com", "+919400000099", "Curry House");
        MvcResult rest = mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("restaurantName", "Curry House"),
                                Map.entry("email", "info@curry.com"),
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
                .andExpect(status().isCreated())
                .andReturn();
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

        String itemId = readJson(mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catId,
                                "itemName", "Dal Makhani",
                                "price", 200.00,
                                "foodType", "VEG",
                                "preparationTimeMinutes", 15,
                                "isAvailable", true
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuItemId", itemId,
                                "quantity", 1,
                                "replaceCart", false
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

        MvcResult ord = mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .header("Idempotency-Key", "ord-pay-key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addrId))))
                .andExpect(status().isCreated()).andReturn();

        JsonNode data = readJson(ord).path("data");
        return new OrderFixture(data.path("id").asText(), new BigDecimal(data.path("total").asText()));
    }

    private String registerCustomer(String email, String phone) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Customer",
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn();
        return readJson(r).path("data").path("accessToken").asText();
    }

    private String registerRestaurant(String email, String phone, String name) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/register/restaurant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "fullName", "Owner",
                                "restaurantName", name,
                                "email", email,
                                "phoneNumber", phone,
                                "password", "StrongPass!1",
                                "confirmPassword", "StrongPass!1"
                        ))))
                .andExpect(status().isCreated()).andReturn();
        return readJson(r).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test",
                                "password", "AdminStrong!Password1"
                        ))))
                .andExpect(status().isOk()).andReturn();
        return readJson(r).path("data").path("accessToken").asText();
    }

    private JsonNode readJson(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
