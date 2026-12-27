package com.tomato.admin.controller;

import com.tomato.admin.service.AdminAnalyticsService;
import com.tomato.admin.service.AdminAnalyticsService.DashboardSummaryDto;
import com.tomato.admin.service.AdminAnalyticsService.DispatchAnalyticsDto;
import com.tomato.admin.service.AdminAnalyticsService.OrderAnalyticsDto;
import com.tomato.admin.service.AdminAnalyticsService.PaymentStatusSummaryDto;
import com.tomato.admin.service.AdminAnalyticsService.RestaurantVolumeDto;
import com.tomato.admin.service.AdminAnalyticsService.RevenueAnalyticsDto;
import com.tomato.admin.service.AdminAnalyticsService.RiderPerformanceDto;
import com.tomato.common.api.ApiResponse;
import com.tomato.order.domain.OrderStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin Analytics", description = "Database-aggregated platform KPIs, order, revenue, restaurant, rider, dispatch, and payment analytics")
public class AdminAnalyticsController {

    private final AdminAnalyticsService analyticsService;

    public AdminAnalyticsController(AdminAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/dashboard/summary")
    @Operation(summary = "Get real-time platform KPI summary (cached briefly in UTC)")
    public ResponseEntity<ApiResponse<DashboardSummaryDto>> getDashboardSummary() {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getDashboardSummary()));
    }

    @GetMapping("/analytics/orders")
    @Operation(summary = "Get order volume trends, status breakdown, AOV, and processing duration")
    public ResponseEntity<ApiResponse<OrderAnalyticsDto>> getOrderAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) UUID restaurantId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getOrderAnalytics(startDate, endDate, status, restaurantId)));
    }

    @GetMapping("/analytics/revenue")
    @Operation(summary = "Get payment-verified gross volume, refunds, net revenue, and success/failure rates")
    public ResponseEntity<ApiResponse<RevenueAnalyticsDto>> getRevenueAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getRevenueAnalytics(startDate, endDate)));
    }

    @GetMapping("/analytics/restaurants")
    @Operation(summary = "Get restaurant order volume and completion breakdown")
    public ResponseEntity<ApiResponse<List<RestaurantVolumeDto>>> getRestaurantAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getRestaurantAnalytics(startDate, endDate)));
    }

    @GetMapping("/analytics/riders")
    @Operation(summary = "Get rider fleet delivery performance (excludes precise GPS coordinates)")
    public ResponseEntity<ApiResponse<List<RiderPerformanceDto>>> getRiderAnalytics() {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getRiderAnalytics()));
    }

    @GetMapping("/analytics/dispatch")
    @Operation(summary = "Get dispatch job and offer outcome analytics")
    public ResponseEntity<ApiResponse<DispatchAnalyticsDto>> getDispatchAnalytics() {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getDispatchAnalytics()));
    }

    @GetMapping("/analytics/payments")
    @Operation(summary = "Get payment counts and amounts grouped by status")
    public ResponseEntity<ApiResponse<List<PaymentStatusSummaryDto>>> getPaymentAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analyticsService.getPaymentAnalytics(startDate, endDate)));
    }
}
