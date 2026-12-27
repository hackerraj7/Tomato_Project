package com.tomato.order;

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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase4IntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RateLimitService rateLimitService;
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
    void fullOrderingLifecycleAddressCartIdempotencySnapshotsAndIsolation() throws Exception {
        String admin = loginAdmin();
        String owner1 = registerRestaurant("o1@k.com", "+919200000001", "Biryani House");
        String owner2 = registerRestaurant("o2@k.com", "+919200000002", "Pizza Hub");
        String custA = registerCustomer("ca@example.com", "+919300000001");
        String custB = registerCustomer("cb@example.com", "+919300000002");

        // Setup & approve two open restaurants
        String rest1 = setupApprovedOpenRestaurant(owner1, admin, "Biryani House");
        String cat1 = createCategory(owner1, "Biryani");
        String item1 = createItem(owner1, cat1, "Paneer Biryani", 250.00, 200.00, true);
        String unavailableItem = createItem(owner1, cat1, "Sold Out Special", 300.00, null, false);

        setupApprovedOpenRestaurant(owner2, admin, "Pizza Hub");
        String cat2 = createCategory(owner2, "Pizzas");
        String item2 = createItem(owner2, cat2, "Margherita", 299.00, null, true);

        // Customer A manages addresses & default switching
        String addr1 = createAddress(custA, "HOME", "12 Jubilee Hills", true);
        String addr2 = createAddress(custA, "WORK", "99 Hitec City", false);

        mockMvc.perform(patch("/api/customers/me/addresses/" + addr2 + "/default")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(true));

        // Customer B cannot access Customer A's address
        mockMvc.perform(get("/api/customers/me/addresses/" + addr1)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB)))
                .andExpect(status().isNotFound());

        // Unavailable item rejected
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuItemId", unavailableItem,
                                "quantity", 1,
                                "replaceCart", false
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ITEM_UNAVAILABLE"));

        // Add item1 (effective unit price = 200.00 * 2 = 400.00)
        MvcResult cartRes = mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuItemId", item1,
                                "quantity", 2,
                                "replaceCart", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subtotal").value(400.00))
                .andExpect(jsonPath("$.data.deliveryFee").value(40.00))
                .andExpect(jsonPath("$.data.taxAmount").value(20.00))
                .andExpect(jsonPath("$.data.estimatedTotal").value(460.00))
                .andReturn();
        String cartItemId = readJson(cartRes).path("data").path("items").get(0).path("id").asText();

        // Single-restaurant cart conflict
        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuItemId", item2,
                                "quantity", 1,
                                "replaceCart", false
                        ))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CART_RESTAURANT_CONFLICT"));

        // Update quantity -> 3 * 200 = 600 (free delivery >= 499! tax = 30, total = 630)
        mockMvc.perform(patch("/api/cart/items/" + cartItemId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("quantity", 3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subtotal").value(600.00))
                .andExpect(jsonPath("$.data.deliveryFee").value(0.00))
                .andExpect(jsonPath("$.data.taxAmount").value(30.00))
                .andExpect(jsonPath("$.data.estimatedTotal").value(630.00));

        // Missing Idempotency-Key rejected
        mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addr2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_IDEMPOTENCY_KEY"));

        // Create order with server-side pricing (ignoring any forged client total)
        MvcResult orderRes = mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "deliveryAddressId", addr2,
                                "specialInstructions", "No cutlery",
                                "total", 1.00
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PLACED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.total").value(630.00))
                .andReturn();
        String orderId = readJson(orderRes).path("data").path("id").asText();

        // Idempotent replay returns SAME order without duplicating
        MvcResult replayRes = mockMvc.perform(post("/api/orders")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA))
                        .header("Idempotency-Key", "idem-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("deliveryAddressId", addr2))))
                .andExpect(status().isCreated())
                .andReturn();
        assertThat(readJson(replayRes).path("data").path("id").asText()).isEqualTo(orderId);
        assertThat(orderRepository.count()).isEqualTo(1);

        // Cart is cleared after order placement
        mockMvc.perform(get("/api/cart").header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));

        // Mutating menu item price later MUST NOT change existing order snapshot
        mockMvc.perform(put("/api/restaurants/me/menu-items/" + item1)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", cat1,
                                "itemName", "Renamed Biryani",
                                "price", 999.00,
                                "foodType", "VEG",
                                "preparationTimeMinutes", 20,
                                "isAvailable", true
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].itemName").value("Paneer Biryani"))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value(200.00));

        // Customer B cannot read Customer A's order
        mockMvc.perform(get("/api/orders/" + orderId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB)))
                .andExpect(status().isNotFound());

        // Order history pagination works
        mockMvc.perform(get("/api/orders?page=0&size=5")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        // Verify public restaurant open-only filter works
        mockMvc.perform(get("/api/restaurants?openOnly=true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // Close restaurant 1 -> ordering fails
        mockMvc.perform(patch("/api/restaurants/me/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", false))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/cart/items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "menuItemId", item1,
                                "quantity", 1,
                                "replaceCart", false
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RESTAURANT_CLOSED"));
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
                .andExpect(status().isCreated())
                .andReturn();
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
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(r).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        MvcResult r = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test",
                                "password", "AdminStrong!Password1"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(r).path("data").path("accessToken").asText();
    }

    private String setupApprovedOpenRestaurant(String ownerToken, String adminToken, String name) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.ofEntries(
                                Map.entry("restaurantName", name),
                                Map.entry("email", "info@rest.com"),
                                Map.entry("phoneNumber", "+919111111111"),
                                Map.entry("addressLine", "10 Main St"),
                                Map.entry("city", "Hyderabad"),
                                Map.entry("state", "Telangana"),
                                Map.entry("postalCode", "500001"),
                                Map.entry("country", "India"),
                                Map.entry("cuisineTypes", List.of("Indian")),
                                Map.entry("averagePreparationMinutes", 20),
                                Map.entry("minimumOrderAmount", 100.00)
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String id = readJson(created).path("data").path("id").asText();

        mockMvc.perform(patch("/api/admin/restaurants/" + id + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approvalStatus", "APPROVED"))))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/restaurants/me/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", true))))
                .andExpect(status().isOk());
        return id;
    }

    private String createCategory(String ownerToken, String name) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/restaurants/me/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("categoryName", name, "isActive", true))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(r).path("data").path("id").asText();
    }

    private String createItem(String ownerToken, String catId, String name, double price, Double discount, boolean available) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("categoryId", catId);
        body.put("itemName", name);
        body.put("price", BigDecimal.valueOf(price));
        if (discount != null) body.put("discountedPrice", BigDecimal.valueOf(discount));
        body.put("foodType", "VEG");
        body.put("preparationTimeMinutes", 15);
        body.put("isAvailable", available);
        body.put("isActive", true);

        MvcResult r = mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(r).path("data").path("id").asText();
    }

    private String createAddress(String custToken, String label, String line, boolean isDefault) throws Exception {
        MvcResult r = mockMvc.perform(post("/api/customers/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(custToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "addressLabel", label,
                                "recipientName", "Customer",
                                "phoneNumber", "+919333333333",
                                "addressLine", line,
                                "city", "Hyderabad",
                                "state", "Telangana",
                                "postalCode", "500081",
                                "country", "India",
                                "isDefault", isDefault
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(r).path("data").path("id").asText();
    }

    private JsonNode readJson(MvcResult r) throws Exception {
        return objectMapper.readTree(r.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
