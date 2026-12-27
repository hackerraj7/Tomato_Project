package com.tomato.restaurant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.RateLimitService;
import com.tomato.menu.repository.MenuCategoryRepository;
import com.tomato.menu.repository.MenuItemRepository;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RestaurantAndMenuIntegrationTest {

    // Minimal valid 1x1 PNG magic bytes + header
    private static final byte[] VALID_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RateLimitService rateLimitService;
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
    void cleanDb() {
        rateLimitService.clearAll();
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
    void restaurantOnboardingDuplicatePreventionAndProfileUpdate() throws Exception {
        String token = registerRestaurantOwner("owner1@kitchen.com", "+919100000001", "Spice Hub");

        MvcResult created = createRestaurant(token, "Spice Hub", "Hyderabad");
        String restaurantId = readJson(created).path("data").path("id").asText();
        assertThat(readJson(created).path("data").path("approvalStatus").asText()).isEqualTo("PENDING");

        // Duplicate restaurant rejected
        mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantPayload("Spice Hub 2", "Hyderabad")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESTAURANT_ALREADY_EXISTS"));

        // Update profile
        mockMvc.perform(put("/api/restaurants/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantPayload("Spice Hub Bistro", "Bengaluru")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.restaurantName").value("Spice Hub Bistro"))
                .andExpect(jsonPath("$.data.city").value("Bengaluru"));

        // Toggle open/closed
        mockMvc.perform(patch("/api/restaurants/me/status")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("value", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isOpen").value(true));

        // Pending restaurant is NOT visible publicly
        mockMvc.perform(get("/api/restaurants/" + restaurantId))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/restaurants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void operatingHoursSupportOvernightAndRejectDuplicates() throws Exception {
        String token = registerRestaurantOwner("hours@kitchen.com", "+919100000002", "Night Bites");
        createRestaurant(token, "Night Bites", "Mumbai");

        String overnightPayload = objectMapper.writeValueAsString(Map.of(
                "hours", List.of(
                        Map.of("dayOfWeek", "FRIDAY", "openingTime", "20:00", "closingTime", "03:00", "isClosed", false),
                        Map.of("dayOfWeek", "SATURDAY", "isClosed", true)
                )
        ));

        mockMvc.perform(put("/api/restaurants/me/hours")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(overnightPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[4].isOvernight").value(true))
                .andExpect(jsonPath("$.data[5].isClosed").value(true));

        // Duplicate day rejected
        String dupPayload = objectMapper.writeValueAsString(Map.of(
                "hours", List.of(
                        Map.of("dayOfWeek", "MONDAY", "openingTime", "09:00", "closingTime", "21:00", "isClosed", false),
                        Map.of("dayOfWeek", "MONDAY", "openingTime", "10:00", "closingTime", "22:00", "isClosed", false)
                )
        ));
        mockMvc.perform(put("/api/restaurants/me/hours")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DUPLICATE_DAY"));
    }

    @Test
    void imageUploadValidatesMagicBytesAndServesFiles() throws Exception {
        String token = registerRestaurantOwner("img@kitchen.com", "+919100000003", "Photo Kitchen");
        createRestaurant(token, "Photo Kitchen", "Pune");

        // Spoofed extension with text bytes rejected
        MockMultipartFile fakePng = new MockMultipartFile(
                "file", "evil.png", "image/png", "not actually an image".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/restaurants/me/images")
                        .file(fakePng)
                        .param("type", "LOGO")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_IMAGE_TYPE"));

        // Valid PNG magic bytes accepted & served publicly
        MockMultipartFile realPng = new MockMultipartFile("file", "logo.png", "image/png", VALID_PNG);
        MvcResult uploaded = mockMvc.perform(multipart("/api/restaurants/me/images")
                        .file(realPng)
                        .param("type", "LOGO")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.imageUrl").isNotEmpty())
                .andReturn();

        String imageUrl = readJson(uploaded).path("data").path("imageUrl").asText();
        mockMvc.perform(get(imageUrl)).andExpect(status().isOk());
    }

    @Test
    void menuValidationCrossRestaurantIsolationAndAdminApprovalWorkflow() throws Exception {
        String ownerA = registerRestaurantOwner("ownerA@kitchen.com", "+919100000010", "Kitchen A");
        String ownerB = registerRestaurantOwner("ownerB@kitchen.com", "+919100000011", "Kitchen B");
        String adminToken = loginAdmin();

        String restAId = readJson(createRestaurant(ownerA, "Kitchen A", "Hyderabad")).path("data").path("id").asText();
        createRestaurant(ownerB, "Kitchen B", "Chennai");

        // Create category in Kitchen A
        MvcResult catRes = mockMvc.perform(post("/api/restaurants/me/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryName", "Biryani",
                                "description", "Slow-cooked rice dishes",
                                "displayOrder", 0,
                                "isActive", true
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String catAId = readJson(catRes).path("data").path("id").asText();

        // Duplicate category rejected
        mockMvc.perform(post("/api/restaurants/me/categories")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("categoryName", "biryani"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_ALREADY_EXISTS"));

        // Invalid discount (> price) rejected
        mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catAId,
                                "itemName", "Paneer Biryani",
                                "price", 220.00,
                                "discountedPrice", 250.00,
                                "foodType", "VEG",
                                "preparationTimeMinutes", 20
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DISCOUNT"));

        // Cross-restaurant category usage by Owner B rejected
        mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catAId,
                                "itemName", "Hijack Item",
                                "price", 100.00,
                                "foodType", "VEG",
                                "preparationTimeMinutes", 15
                        ))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CATEGORY"));

        // Create valid item in Kitchen A
        MvcResult itemRes = mockMvc.perform(post("/api/restaurants/me/menu-items")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "categoryId", catAId,
                                "itemName", "Paneer Biryani",
                                "description", "Aromatic basmati rice with paneer",
                                "price", 220.00,
                                "discountedPrice", 199.00,
                                "foodType", "VEG",
                                "preparationTimeMinutes", 20,
                                "isAvailable", true,
                                "isFeatured", true
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.itemName").value("Paneer Biryani"))
                .andReturn();
        String itemAId = readJson(itemRes).path("data").path("id").asText();

        // Owner B cannot access or delete Kitchen A's item
        mockMvc.perform(get("/api/restaurants/me/menu-items/" + itemAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/restaurants/me/menu-items/" + itemAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerB)))
                .andExpect(status().isNotFound());

        // Cannot delete non-empty category
        mockMvc.perform(delete("/api/restaurants/me/categories/" + catAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_EMPTY"));

        // Owner A cannot self-approve via admin endpoint
        mockMvc.perform(patch("/api/admin/restaurants/" + restAId + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("approvalStatus", "APPROVED"))))
                .andExpect(status().isForbidden());

        // Admin approves Kitchen A -> visible publicly with menu
        mockMvc.perform(patch("/api/admin/restaurants/" + restAId + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "approvalStatus", "APPROVED",
                                "notes", "Menu & address verified"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"));

        mockMvc.perform(get("/api/restaurants/" + restAId + "/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.categories[0].categoryName").value("Biryani"))
                .andExpect(jsonPath("$.data.categories[0].items[0].itemName").value("Paneer Biryani"));

        // Admin suspends Kitchen A -> hidden publicly again & audit log recorded
        mockMvc.perform(patch("/api/admin/restaurants/" + restAId + "/approval")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "approvalStatus", "SUSPENDED",
                                "notes", "Temporary compliance hold"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isOpen").value(false));

        mockMvc.perform(get("/api/restaurants/" + restAId + "/menu"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/admin/restaurants/" + restAId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auditLogs.length()").value(2));
    }

    private String registerRestaurantOwner(String email, String phone, String restaurantName) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "fullName", "Owner Name",
                "restaurantName", restaurantName,
                "email", email,
                "phoneNumber", phone,
                "password", "StrongPass!1",
                "confirmPassword", "StrongPass!1"
        ));
        MvcResult res = mockMvc.perform(post("/api/auth/register/restaurant")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return readJson(res).path("data").path("accessToken").asText();
    }

    private String loginAdmin() throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "admin@tomatolive.test",
                                "password", "AdminStrong!Password1"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return readJson(res).path("data").path("accessToken").asText();
    }

    private MvcResult createRestaurant(String token, String name, String city) throws Exception {
        return mockMvc.perform(post("/api/restaurants")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(restaurantPayload(name, city)))
                .andExpect(status().isCreated())
                .andReturn();
    }

    private String restaurantPayload(String name, String city) throws Exception {
        return objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("restaurantName", name),
                Map.entry("description", "Fresh kitchen meals"),
                Map.entry("email", "contact@kitchen.com"),
                Map.entry("phoneNumber", "+919123456789"),
                Map.entry("addressLine", "42 MG Road"),
                Map.entry("city", city),
                Map.entry("state", "Telangana"),
                Map.entry("postalCode", "500001"),
                Map.entry("country", "India"),
                Map.entry("cuisineTypes", List.of("North Indian", "Biryani")),
                Map.entry("averagePreparationMinutes", 25),
                Map.entry("minimumOrderAmount", 149.00)
        ));
    }

    private JsonNode readJson(MvcResult res) throws Exception {
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
