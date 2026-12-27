package com.tomato.eval;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.admin.repository.AdminAuditLogRepository;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.eval.enabled=true")
class EvalAndContractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebhookSignatureVerifier signatureVerifier;
    @Autowired private DispatchService dispatchService;
    @Autowired private NoOpDispatchStreamPublisher streamPublisher;
    @Autowired private NoOpRiderLocationCache locationCache;
    @Autowired private RateLimitService rateLimitService;
    @Autowired private SupportMessageRepository supportMessageRepository;
    @Autowired private SupportConversationRepository supportConversationRepository;
    @Autowired private AdminAuditLogRepository auditLogRepository;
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
    void evalActorsUnifiedStatusEndpointAndSupportAskWorkEndToEnd() throws Exception {
        // 1. Provision actors via exact automated evaluation contract
        JsonNode actors = readJson(mockMvc.perform(post("/api/eval/actors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"riders": 2, "restaurants": 1, "customers": 2, "near": {"lat": 17.385, "lng": 78.4867}, "rider_capacity": 2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.riders.length()").value(2))
                .andExpect(jsonPath("$.riders[0].capacity").value(2))
                .andExpect(jsonPath("$.restaurants.length()").value(1))
                .andExpect(jsonPath("$.customers.length()").value(2))
                .andReturn());

        String riderId = actors.path("riders").get(0).path("id").asText();
        String riderToken = actors.path("riders").get(0).path("token").asText();
        String restId = actors.path("restaurants").get(0).path("id").asText();
        String restToken = actors.path("restaurants").get(0).path("token").asText();
        String custToken = actors.path("customers").get(0).path("token").asText();
        String otherCustToken = actors.path("customers").get(1).path("token").asText();

        // 2. Discover pre-seeded menu item & default customer address
        JsonNode menu = readJson(mockMvc.perform(get("/api/restaurants/" + restId + "/menu"))
                .andExpect(status().isOk()).andReturn());
        String itemId = menu.path("data").path("categories").get(0).path("items").get(0).path("id").asText();
        JsonNode addrs = readJson(mockMvc.perform(get("/api/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken)))
                .andExpect(status().isOk()).andReturn());
        String addrId = addrs.path("data").get(0).path("id").asText();

        // 3. Place order & complete signed payment webhook
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("menuItemId", itemId, "quantity", 1, "replaceCart", true))))
                .andExpect(status().isOk());

        JsonNode order = readJson(mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .header("Idempotency-Key", "eval-idem-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addrId))))
                .andExpect(status().isCreated()).andReturn()).path("data");
        String orderId = order.path("id").asText();
        BigDecimal total = new BigDecimal(order.path("total").asText());

        mockMvc.perform(post("/api/payments/orders/" + orderId + "/intent")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentMethod\":\"UPI\"}"))
                .andExpect(status().isCreated());

        String whBody = "{\"id\":\"evt_eval_1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\""
                + orderId + "\",\"amount\":" + total.toPlainString() + "}}";
        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Signature", signatureVerifier.signForLocalSimulation(whBody, Instant.now().getEpochSecond()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(whBody))
                .andExpect(status().isOk());

        // 4. Unified POST /api/orders/{id}/status enforces role & legal state transitions
        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(restToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(restToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACCEPTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACCEPTED"));

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(restToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READY"));

        // 5. Async dispatch assigns rider, rider accepts, then transitions via unified /api/orders/{id}/status
        assertThat(dispatchService.processPendingOutbox()).isEqualTo(1);
        RiderOffer offer = offerRepository.findByOrderIdAndStatus(UUID.fromString(orderId), OfferStatus.PENDING).orElseThrow();
        mockMvc.perform(post("/api/riders/" + offer.getRiderId() + "/offers/" + offer.getId() + "/accept")
                        .header(HttpHeaders.AUTHORIZATION, bearer(findRiderToken(actors, offer.getRiderId().toString(), riderId, riderToken))))
                .andExpect(status().isOk());

        String assignedToken = findRiderToken(actors, offer.getRiderId().toString(), riderId, riderToken);
        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(assignedToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PICKED_UP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PICKED_UP"));

        mockMvc.perform(post("/api/orders/" + orderId + "/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(assignedToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        // 6. POST /api/support/ask answers from real DB and enforces ownership
        mockMvc.perform(post("/api/support/ask")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherCustToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Where is my order?", "orderId", orderId))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/support/ask")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("message", "Where is my order?", "orderId", orderId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.message").value(containsString("DELIVERED")));
    }

    private String findRiderToken(JsonNode actors, String targetId, String fallbackId, String fallbackToken) {
        for (JsonNode r : actors.path("riders")) {
            if (targetId.equals(r.path("id").asText())) {
                return r.path("token").asText();
            }
        }
        return targetId.equals(fallbackId) ? fallbackToken : "";
    }

    private JsonNode readJson(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
