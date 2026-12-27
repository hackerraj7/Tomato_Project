package com.tomato.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.admin.repository.AdminAuditLogRepository;
import com.tomato.admin.service.AdminAnalyticsService;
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
import com.tomato.order.repository.CartItemRepository;
import com.tomato.order.repository.OrderItemRepository;
import com.tomato.order.repository.OrderRepository;
import com.tomato.order.repository.OrderStatusHistoryRepository;
import com.tomato.order.repository.ShoppingCartRepository;
import com.tomato.payment.repository.PaymentRepository;
import com.tomato.payment.repository.PaymentWebhookEventRepository;
import com.tomato.restaurant.repository.RestaurantAuditLogRepository;
import com.tomato.restaurant.repository.RestaurantImageRepository;
import com.tomato.restaurant.repository.RestaurantOperatingHourRepository;
import com.tomato.restaurant.repository.RestaurantRepository;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAnalyticsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AdminAnalyticsService analyticsService;
    @Autowired private AdminAuditLogRepository auditLogRepository;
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
    void enforcesAdminOnlyAccessDateValidationAndAuditLogs() throws Exception {
        String admin = loginAdmin();
        String cust = register("acust@example.com", "+919100000001", "customer");
        String owner = register("aown@example.com", "+919100000002", "restaurant");

        // Non-admin blocked from admin endpoints
        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(cust)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/analytics/revenue")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isForbidden());

        // Empty dataset returns clean zeros
        mockMvc.perform(get("/api/admin/dashboard/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalOrders").value(0))
                .andExpect(jsonPath("$.data.totalCustomers").value(1))
                .andExpect(jsonPath("$.data.grossSuccessfulPaymentVolume").value(0));

        // Invalid date range rejected
        String today = LocalDate.now().toString();
        String tomorrow = LocalDate.now().plusDays(1).toString();
        mockMvc.perform(get("/api/admin/analytics/orders")
                        .param("startDate", tomorrow)
                        .param("endDate", today)
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DATE_RANGE"));

        // Restaurant approval creates an audit log record
        String restId = readJson(mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("restaurantName", "Audit Cafe"),
                                Map.entry("email", "audit@cafe.com"),
                                Map.entry("phoneNumber", "+919111111111"),
                                Map.entry("addressLine", "1 Rd"),
                                Map.entry("city", "Hyderabad"),
                                Map.entry("state", "Telangana"),
                                Map.entry("postalCode", "500001"),
                                Map.entry("country", "India"),
                                Map.entry("cuisineTypes", List.of("Cafe")),
                                Map.entry("averagePreparationMinutes", 15),
                                Map.entry("minimumOrderAmount", 50.00)
                        ))))
                .andExpect(status().isCreated()).andReturn()).path("data").path("id").asText();

        mockMvc.perform(patch("/api/admin/restaurants/" + restId + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approvalStatus\":\"APPROVED\",\"notes\":\"Verified docs\"}"))
                .andExpect(status().isOk());

        // Viewing support summaries also writes audit record
        mockMvc.perform(get("/api/admin/support/conversations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk());

        assertThat(auditLogRepository.count()).isGreaterThanOrEqualTo(2);

        mockMvc.perform(get("/api/admin/audit-logs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)));
    }

    private String register(String email, String phone, String type) throws Exception {
        Map<String, Object> body = "restaurant".equals(type)
                ? Map.of("fullName", "Owner", "restaurantName", "Audit Cafe", "email", email, "phoneNumber", phone, "password", "StrongPass!1", "confirmPassword", "StrongPass!1")
                : Map.of("fullName", "Customer", "email", email, "phoneNumber", phone, "password", "StrongPass!1", "confirmPassword", "StrongPass!1");
        return readJson(mockMvc.perform(post("/api/auth/register/" + type)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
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
