package com.tomato.admin.controller;

import com.tomato.admin.service.AdminAnalyticsService;
import com.tomato.admin.service.AdminAuditService;
import com.tomato.admin.service.AdminAuditService.AuditLogDto;
import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.AuthenticatedUser;
import com.tomato.common.api.ApiResponse;
import com.tomato.common.api.PageResponse;
import com.tomato.common.exception.AppException;
import com.tomato.common.exception.ResourceNotFoundException;
import com.tomato.dispatch.domain.DispatchJob;
import com.tomato.dispatch.repository.DispatchJobRepository;
import com.tomato.order.domain.Order;
import com.tomato.order.domain.OrderStatus;
import com.tomato.order.domain.PaymentStatus;
import com.tomato.order.repository.OrderRepository;
import com.tomato.payment.domain.Payment;
import com.tomato.payment.domain.PaymentRecordStatus;
import com.tomato.payment.repository.PaymentRepository;
import com.tomato.restaurant.domain.Restaurant;
import com.tomato.restaurant.repository.RestaurantRepository;
import com.tomato.rider.domain.Rider;
import com.tomato.rider.repository.RiderRepository;
import com.tomato.support.domain.SupportIntent;
import com.tomato.support.repository.SupportConversationRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Operations", description = "Customer directory, full order/rider monitoring, refunds, support summaries, and audit logs")
public class AdminOperationsController {

    public record AdminCustomerSummaryDto(
            UUID id,
            String fullName,
            String email,
            String phoneNumber,
            String accountStatus,
            long orderCount,
            Instant createdAt
    ) {
    }

    public record AdminOrderMonitorDto(
            UUID id,
            String orderNumber,
            UUID customerId,
            String customerName,
            String customerEmail,
            UUID restaurantId,
            String restaurantName,
            UUID assignedRiderId,
            String assignedRiderName,
            String assignedRiderVehicle,
            OrderStatus status,
            PaymentStatus paymentStatus,
            boolean refundRequired,
            String refundStatus,
            String cancellationReason,
            BigDecimal total,
            String dispatchStatus,
            int dispatchAttempts,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record IssueRefundRequest(String reason) {
    }

    public record RefundResultDto(
            UUID orderId,
            String orderNumber,
            BigDecimal refundedAmount,
            PaymentStatus paymentStatus,
            String refundStatus,
            Instant processedAt
    ) {
    }

    public record AdminSupportSummaryDto(
            UUID id,
            UUID customerId,
            UUID orderId,
            String title,
            SupportIntent lastIntent,
            boolean requiresHumanSupport,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    @PersistenceContext
    private EntityManager em;

    private final AdminAuditService auditService;
    private final AdminAnalyticsService analyticsService;
    private final RestaurantRepository restaurantRepository;
    private final DispatchJobRepository dispatchJobRepository;
    private final SupportConversationRepository supportRepository;
    private final UserRepository userRepository;
    private final RiderRepository riderRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;

    public AdminOperationsController(
            AdminAuditService auditService,
            AdminAnalyticsService analyticsService,
            RestaurantRepository restaurantRepository,
            DispatchJobRepository dispatchJobRepository,
            SupportConversationRepository supportRepository,
            UserRepository userRepository,
            RiderRepository riderRepository,
            OrderRepository orderRepository,
            PaymentRepository paymentRepository
    ) {
        this.auditService = auditService;
        this.analyticsService = analyticsService;
        this.restaurantRepository = restaurantRepository;
        this.dispatchJobRepository = dispatchJobRepository;
        this.supportRepository = supportRepository;
        this.userRepository = userRepository;
        this.riderRepository = riderRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
    }

    @GetMapping("/customers")
    @Transactional(readOnly = true)
    @Operation(summary = "List customers with search and order count summary (excludes secrets/hashes)")
    public ResponseEntity<ApiResponse<PageResponse<AdminCustomerSummaryDto>>> listCustomers(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        String pattern = (search != null && !search.isBlank()) ? "%" + search.trim().toLowerCase() + "%" : null;

        String where = " WHERE u.role = :role"
                + (pattern != null ? " AND (LOWER(u.fullName) LIKE :q OR LOWER(u.email) LIKE :q)" : "");

        var countQ = em.createQuery("SELECT COUNT(u) FROM User u" + where, Long.class)
                .setParameter("role", UserRole.CUSTOMER);
        if (pattern != null) countQ.setParameter("q", pattern);
        long total = countQ.getSingleResult();

        var dataQ = em.createQuery("""
                SELECT u.id, u.fullName, u.email, u.phoneNumber, u.accountStatus,
                       COUNT(o), u.createdAt
                FROM User u
                LEFT JOIN Order o ON o.customerId = u.id
                """ + where + " GROUP BY u.id, u.fullName, u.email, u.phoneNumber, u.accountStatus, u.createdAt ORDER BY u.createdAt DESC",
                Object[].class)
                .setParameter("role", UserRole.CUSTOMER)
                .setFirstResult(safePage * safeSize)
                .setMaxResults(safeSize);
        if (pattern != null) dataQ.setParameter("q", pattern);

        List<AdminCustomerSummaryDto> items = dataQ.getResultList().stream()
                .map(r -> new AdminCustomerSummaryDto(
                        (UUID) r[0], (String) r[1], (String) r[2], (String) r[3],
                        r[4].toString(), ((Number) r[5]).longValue(), (Instant) r[6]
                ))
                .toList();

        int totalPages = (int) Math.ceil((double) total / safeSize);
        return ResponseEntity.ok(ApiResponse.ok(new PageResponse<>(
                items, safePage, safeSize, total, totalPages, safePage == 0, safePage + 1 >= totalPages
        )));
    }

    @GetMapping("/orders")
    @Transactional(readOnly = true)
    @Operation(summary = "Monitor all platform orders with customer, restaurant, assigned rider, dispatch state, and refund status")
    public ResponseEntity<ApiResponse<PageResponse<AdminOrderMonitorDto>>> listOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        String pattern = (search != null && !search.isBlank()) ? "%" + search.trim().toLowerCase() + "%" : null;

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        if (status != null) where.append(" AND o.status = :status");
        if (pattern != null) where.append(" AND LOWER(o.orderNumber) LIKE :q");

        var countQ = em.createQuery("SELECT COUNT(o) FROM Order o" + where, Long.class);
        if (status != null) countQ.setParameter("status", status);
        if (pattern != null) countQ.setParameter("q", pattern);
        long total = countQ.getSingleResult();

        var dataQ = em.createQuery("SELECT o FROM Order o" + where + " ORDER BY o.createdAt DESC", Order.class)
                .setFirstResult(safePage * safeSize)
                .setMaxResults(safeSize);
        if (status != null) dataQ.setParameter("status", status);
        if (pattern != null) dataQ.setParameter("q", pattern);

        List<AdminOrderMonitorDto> items = dataQ.getResultList().stream().map(o -> {
            String restName = restaurantRepository.findById(o.getRestaurantId())
                    .map(Restaurant::getRestaurantName).orElse("Restaurant");

            User customer = userRepository.findById(o.getCustomerId()).orElse(null);
            String customerName = customer != null ? customer.getFullName() : "Customer";
            String customerEmail = customer != null ? customer.getEmail() : "";

            String riderName = null;
            String riderVehicle = null;
            if (o.getAssignedRiderId() != null) {
                Rider rider = riderRepository.findById(o.getAssignedRiderId()).orElse(null);
                if (rider != null) {
                    riderVehicle = rider.getVehicleType().name() + " · " + rider.getVehicleRegistrationNumber();
                    riderName = userRepository.findById(rider.getUserId())
                            .map(User::getFullName)
                            .orElse("Assigned Rider");
                }
            }

            boolean isCancelled = o.getStatus() == OrderStatus.CANCELLED || o.getStatus() == OrderStatus.REJECTED;
            String refundStatus;
            if (o.getPaymentStatus() == PaymentStatus.REFUNDED) {
                refundStatus = "REFUNDED";
            } else if (isCancelled && (o.isRefundRequired()
                    || o.getPaymentStatus() == PaymentStatus.SUCCEEDED
                    || o.getPaymentStatus() == PaymentStatus.PAID)) {
                refundStatus = "NOT_PROVIDED";
            } else {
                refundStatus = "NOT_REQUIRED";
            }

            DispatchJob job = dispatchJobRepository.findByOrderId(o.getId()).orElse(null);
            return new AdminOrderMonitorDto(
                    o.getId(), o.getOrderNumber(),
                    o.getCustomerId(), customerName, customerEmail,
                    o.getRestaurantId(), restName,
                    o.getAssignedRiderId(), riderName, riderVehicle,
                    o.getStatus(), o.getPaymentStatus(),
                    o.isRefundRequired(), refundStatus, o.getCancellationReason(),
                    o.getTotal(),
                    job != null ? job.getStatus().name() : "NONE",
                    job != null ? job.getAttemptCount() : 0,
                    o.getCreatedAt(), o.getUpdatedAt()
            );
        }).toList();

        int totalPages = (int) Math.ceil((double) total / safeSize);
        return ResponseEntity.ok(ApiResponse.ok(new PageResponse<>(
                items, safePage, safeSize, total, totalPages, safePage == 0, safePage + 1 >= totalPages
        )));
    }

    @PostMapping("/orders/{orderId}/refund")
    @Transactional
    @Operation(summary = "Issue and confirm a refund for a cancelled paid order (idempotent, audited)")
    public ResponseEntity<ApiResponse<RefundResultDto>> issueRefund(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID orderId,
            @RequestBody(required = false) IssueRefundRequest request
    ) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order", orderId));

        if (order.getStatus() != OrderStatus.CANCELLED && order.getStatus() != OrderStatus.REJECTED) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_NOT_CANCELLED",
                    "Refunds can only be issued for CANCELLED or REJECTED orders."
            );
        }

        if (order.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ALREADY_REFUNDED",
                    "A refund has already been provided for this order."
            );
        }

        boolean wasPaid = order.getPaymentStatus() == PaymentStatus.SUCCEEDED
                || order.getPaymentStatus() == PaymentStatus.PAID
                || order.isRefundRequired();
        if (!wasPaid) {
            throw new AppException(
                    HttpStatus.CONFLICT,
                    "ORDER_NOT_PAID",
                    "No successful payment was captured for this order, so no refund is required."
            );
        }

        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId);
        Payment succeededPayment = payments.stream()
                .filter(p -> p.getStatus() == PaymentRecordStatus.SUCCEEDED)
                .findFirst()
                .orElse(null);

        BigDecimal refundedAmount = succeededPayment != null ? succeededPayment.getAmount() : order.getTotal();
        if (succeededPayment != null) {
            succeededPayment.markRefunded();
            paymentRepository.saveAndFlush(succeededPayment);
        }

        order.markRefunded();
        orderRepository.saveAndFlush(order);

        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : "Refund issued by admin for cancelled order " + order.getOrderNumber();
        auditService.record(admin.getId(), "ORDER_REFUND_ISSUED", "ORDER", orderId, reason + " (₹" + refundedAmount + ")");
        analyticsService.invalidateCache();

        RefundResultDto result = new RefundResultDto(
                order.getId(),
                order.getOrderNumber(),
                refundedAmount,
                PaymentStatus.REFUNDED,
                "REFUNDED",
                Instant.now()
        );
        return ResponseEntity.ok(ApiResponse.ok(result, "Refund confirmed and issued (₹" + refundedAmount + ")"));
    }

    @GetMapping("/support/conversations")
    @Transactional
    @Operation(summary = "List support conversation summaries & escalations (excludes private message bodies)")
    public ResponseEntity<ApiResponse<PageResponse<AdminSupportSummaryDto>>> listSupportSummaries(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        var pg = supportRepository.findAll(
                PageRequest.of(Math.max(0, page), Math.min(50, Math.max(1, size)), Sort.by(Sort.Direction.DESC, "updatedAt"))
        );
        auditService.record(admin.getId(), "SUPPORT_SUMMARIES_VIEWED", "SUPPORT_CONVERSATION", null, "Viewed summary list");
        return ResponseEntity.ok(ApiResponse.ok(PageResponse.from(pg.map(c -> new AdminSupportSummaryDto(
                c.getId(), c.getCustomerId(), c.getOrderId(), c.getTitle(),
                c.getLastIntent(), c.isRequiresHumanSupport(), c.getCreatedAt(), c.getUpdatedAt()
        )))));
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "Retrieve immutable administrative audit logs")
    public ResponseEntity<ApiResponse<PageResponse<AuditLogDto>>> listAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(auditService.listLogs(page, size)));
    }
}
