package com.tomato.admin.service;

import com.tomato.auth.domain.UserRole;
import com.tomato.common.exception.AppException;
import com.tomato.dispatch.domain.DispatchJobStatus;
import com.tomato.dispatch.domain.OfferStatus;
import com.tomato.order.domain.OrderStatus;
import com.tomato.payment.domain.PaymentRecordStatus;
import com.tomato.restaurant.domain.ApprovalStatus;
import com.tomato.rider.domain.RiderAvailabilityStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AdminAnalyticsService {

    public record DashboardSummaryDto(
            long totalOrders,
            long ordersToday,
            Map<String, Long> ordersByStatus,
            long completedOrders,
            long cancelledOrders,
            long totalCustomers,
            long activeRestaurants,
            long pendingRestaurantApprovals,
            long totalRiders,
            long onlineAvailableRiders,
            long activeDeliveries,
            long dispatchAssigned,
            long dispatchExhausted,
            Map<String, BigDecimal> paymentTotalsByStatus,
            BigDecimal grossSuccessfulPaymentVolume,
            BigDecimal refundedPaymentTotal,
            BigDecimal netRevenueAfterRefunds,
            Instant generatedAt,
            String timezone
    ) {
    }

    public record TimeBucketCount(String date, long count) {
    }

    public record TimeBucketAmount(String date, BigDecimal amount) {
    }

    public record RestaurantVolumeDto(
            UUID restaurantId,
            String restaurantName,
            long orderCount,
            long deliveredCount,
            long cancelledCount,
            BigDecimal totalOrderValue
    ) {
    }

    public record OrderAnalyticsDto(
            String startDate,
            String endDate,
            long totalOrders,
            long completedOrders,
            long cancelledOrders,
            BigDecimal averageOrderValue,
            Double averageProcessingMinutes,
            Map<String, Long> ordersByStatus,
            List<TimeBucketCount> ordersOverTime,
            List<RestaurantVolumeDto> volumeByRestaurant
    ) {
    }

    public record RevenueAnalyticsDto(
            String startDate,
            String endDate,
            BigDecimal successfulTotal,
            BigDecimal failedTotal,
            BigDecimal pendingTotal,
            BigDecimal refundedTotal,
            BigDecimal netRevenueAfterRefunds,
            BigDecimal averageSuccessfulOrderValue,
            double successRatePercent,
            double failureRatePercent,
            List<TimeBucketAmount> revenueOverTime,
            String note
    ) {
    }

    public record RiderPerformanceDto(
            UUID riderId,
            String name,
            String verificationStatus,
            String availabilityStatus,
            int activeOrderCount,
            int maxOrderCapacity,
            long totalAssignedOrders,
            long completedDeliveries
    ) {
    }

    public record DispatchAnalyticsDto(
            Map<String, Long> jobsByStatus,
            Map<String, Long> offersByStatus,
            long exhaustedOrders,
            long totalAttempts
    ) {
    }

    public record PaymentStatusSummaryDto(
            String status,
            long count,
            BigDecimal totalAmount
    ) {
    }

    private record CacheEntry(Object value, Instant expiresAt) {
    }

    @PersistenceContext
    private EntityManager em;

    private final long cacheTtlSeconds;
    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public AdminAnalyticsService(
            @Value("${app.admin.analytics-cache-ttl-seconds:30}") long cacheTtlSeconds
    ) {
        this.cacheTtlSeconds = Math.max(0, cacheTtlSeconds);
    }

    public void invalidateCache() {
        cache.clear();
    }

    @Transactional(readOnly = true)
    public DashboardSummaryDto getDashboardSummary() {
        return getCached("dashboard-summary", this::computeDashboardSummary);
    }

    private DashboardSummaryDto computeDashboardSummary() {
        Instant now = Instant.now();
        Instant startOfToday = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);

        long totalOrders = countQuery("SELECT COUNT(o) FROM Order o");
        long ordersToday = em.createQuery("SELECT COUNT(o) FROM Order o WHERE o.createdAt >= :start", Long.class)
                .setParameter("start", startOfToday)
                .getSingleResult();

        Map<String, Long> ordersByStatus = new LinkedHashMap<>();
        for (OrderStatus s : OrderStatus.values()) ordersByStatus.put(s.name(), 0L);
        List<Object[]> statusRows = em.createQuery(
                "SELECT o.status, COUNT(o) FROM Order o GROUP BY o.status", Object[].class
        ).getResultList();
        for (Object[] row : statusRows) {
            ordersByStatus.put(((OrderStatus) row[0]).name(), (Long) row[1]);
        }

        long completedOrders = ordersByStatus.getOrDefault(OrderStatus.DELIVERED.name(), 0L);
        long cancelledOrders = ordersByStatus.getOrDefault(OrderStatus.CANCELLED.name(), 0L)
                + ordersByStatus.getOrDefault(OrderStatus.REJECTED.name(), 0L);
        long activeDeliveries = ordersByStatus.getOrDefault(OrderStatus.PICKED_UP.name(), 0L)
                + ordersByStatus.getOrDefault(OrderStatus.OUT_FOR_DELIVERY.name(), 0L);

        long totalCustomers = em.createQuery("SELECT COUNT(u) FROM User u WHERE u.role = :role", Long.class)
                .setParameter("role", UserRole.CUSTOMER)
                .getSingleResult();

        long activeRestaurants = em.createQuery(
                "SELECT COUNT(r) FROM Restaurant r WHERE r.approvalStatus = :approved AND r.active = true", Long.class)
                .setParameter("approved", ApprovalStatus.APPROVED)
                .getSingleResult();

        long pendingApprovals = em.createQuery(
                "SELECT COUNT(r) FROM Restaurant r WHERE r.approvalStatus = :pending", Long.class)
                .setParameter("pending", ApprovalStatus.PENDING)
                .getSingleResult();

        long totalRiders = countQuery("SELECT COUNT(r) FROM Rider r");
        long onlineAvailableRiders = em.createQuery(
                "SELECT COUNT(r) FROM Rider r WHERE r.availabilityStatus = :avail AND r.lastSeenAt IS NOT NULL AND r.lastSeenAt >= :fresh",
                Long.class)
                .setParameter("avail", RiderAvailabilityStatus.AVAILABLE)
                .setParameter("fresh", now.minusSeconds(60))
                .getSingleResult();

        long dispatchAssigned = em.createQuery(
                "SELECT COUNT(j) FROM DispatchJob j WHERE j.status = :st", Long.class)
                .setParameter("st", DispatchJobStatus.ASSIGNED)
                .getSingleResult();
        long dispatchExhausted = em.createQuery(
                "SELECT COUNT(j) FROM DispatchJob j WHERE j.status = :st", Long.class)
                .setParameter("st", DispatchJobStatus.EXHAUSTED)
                .getSingleResult();

        Map<String, BigDecimal> paymentTotals = new LinkedHashMap<>();
        for (PaymentRecordStatus ps : PaymentRecordStatus.values()) paymentTotals.put(ps.name(), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        List<Object[]> payRows = em.createQuery(
                "SELECT p.status, COALESCE(SUM(p.amount), 0) FROM Payment p GROUP BY p.status", Object[].class
        ).getResultList();
        for (Object[] row : payRows) {
            paymentTotals.put(((PaymentRecordStatus) row[0]).name(), scale((BigDecimal) row[1]));
        }

        BigDecimal grossSucceeded = paymentTotals.getOrDefault(PaymentRecordStatus.SUCCEEDED.name(), BigDecimal.ZERO);
        BigDecimal refunded = paymentTotals.getOrDefault(PaymentRecordStatus.REFUNDED.name(), BigDecimal.ZERO);
        BigDecimal netRevenue = grossSucceeded.subtract(refunded).max(BigDecimal.ZERO);

        return new DashboardSummaryDto(
                totalOrders, ordersToday, ordersByStatus, completedOrders, cancelledOrders,
                totalCustomers, activeRestaurants, pendingApprovals, totalRiders, onlineAvailableRiders,
                activeDeliveries, dispatchAssigned, dispatchExhausted,
                paymentTotals, scale(grossSucceeded), scale(refunded), scale(netRevenue),
                now, "UTC"
        );
    }

    @Transactional(readOnly = true)
    public OrderAnalyticsDto getOrderAnalytics(LocalDate startDate, LocalDate endDate, OrderStatus status, UUID restaurantId) {
        DateRange range = validateRange(startDate, endDate);
        StringBuilder where = new StringBuilder(" WHERE o.createdAt >= :start AND o.createdAt < :end");
        if (status != null) where.append(" AND o.status = :status");
        if (restaurantId != null) where.append(" AND o.restaurantId = :restaurantId");

        var countQ = em.createQuery("SELECT COUNT(o), COALESCE(AVG(o.total), 0) FROM Order o" + where, Object[].class)
                .setParameter("start", range.startInstant)
                .setParameter("end", range.endExclusiveInstant);
        if (status != null) countQ.setParameter("status", status);
        if (restaurantId != null) countQ.setParameter("restaurantId", restaurantId);
        Object[] agg = countQ.getSingleResult();
        long total = (Long) agg[0];
        BigDecimal avgOrderValue = agg[1] != null ? scale(new BigDecimal(agg[1].toString())) : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        Map<String, Long> byStatus = new LinkedHashMap<>();
        var statusQ = em.createQuery("SELECT o.status, COUNT(o) FROM Order o" + where + " GROUP BY o.status", Object[].class)
                .setParameter("start", range.startInstant)
                .setParameter("end", range.endExclusiveInstant);
        if (status != null) statusQ.setParameter("status", status);
        if (restaurantId != null) statusQ.setParameter("restaurantId", restaurantId);
        for (Object[] row : statusQ.getResultList()) {
            byStatus.put(((OrderStatus) row[0]).name(), (Long) row[1]);
        }

        long completed = byStatus.getOrDefault(OrderStatus.DELIVERED.name(), 0L);
        long cancelled = byStatus.getOrDefault(OrderStatus.CANCELLED.name(), 0L)
                + byStatus.getOrDefault(OrderStatus.REJECTED.name(), 0L);

        // Daily time series computed via DB timestamps without loading all entities
        var dayQ = em.createQuery("SELECT o.createdAt FROM Order o" + where + " ORDER BY o.createdAt ASC", Instant.class)
                .setParameter("start", range.startInstant)
                .setParameter("end", range.endExclusiveInstant);
        if (status != null) dayQ.setParameter("status", status);
        if (restaurantId != null) dayQ.setParameter("restaurantId", restaurantId);
        Map<String, Long> dailyBuckets = new LinkedHashMap<>();
        for (Instant ts : dayQ.getResultList()) {
            String key = ts.atZone(ZoneOffset.UTC).toLocalDate().toString();
            dailyBuckets.merge(key, 1L, Long::sum);
        }
        List<TimeBucketCount> overTime = dailyBuckets.entrySet().stream()
                .map(e -> new TimeBucketCount(e.getKey(), e.getValue()))
                .toList();

        // Average processing duration (createdAt -> deliveredAt) for completed orders only
        Double avgProcMin = null;
        if (status == null || status == OrderStatus.DELIVERED) {
            var dq = em.createQuery(
                    "SELECT o.createdAt, o.deliveredAt FROM Order o" + where + " AND o.deliveredAt IS NOT NULL",
                    Object[].class)
                    .setParameter("start", range.startInstant)
                    .setParameter("end", range.endExclusiveInstant);
            if (status != null) dq.setParameter("status", status);
            if (restaurantId != null) dq.setParameter("restaurantId", restaurantId);
            List<Object[]> rows = dq.getResultList();
            if (!rows.isEmpty()) {
                double sum = 0;
                for (Object[] r : rows) {
                    sum += ChronoUnit.SECONDS.between((Instant) r[0], (Instant) r[1]) / 60.0;
                }
                avgProcMin = Math.round((sum / rows.size()) * 10.0) / 10.0;
            }
        }

        List<RestaurantVolumeDto> byRest = getRestaurantAnalyticsInternal(range.startInstant, range.endExclusiveInstant);

        return new OrderAnalyticsDto(
                range.start.toString(), range.end.toString(),
                total, completed, cancelled, avgOrderValue, avgProcMin,
                byStatus, overTime, byRest
        );
    }

    @Transactional(readOnly = true)
    public RevenueAnalyticsDto getRevenueAnalytics(LocalDate startDate, LocalDate endDate) {
        DateRange range = validateRange(startDate, endDate);
        List<PaymentStatusSummaryDto> byStatus = getPaymentAnalytics(range.start, range.end);

        BigDecimal succeeded = BigDecimal.ZERO;
        BigDecimal failed = BigDecimal.ZERO;
        BigDecimal pending = BigDecimal.ZERO;
        BigDecimal refunded = BigDecimal.ZERO;
        long succeededCount = 0;
        long failedCount = 0;
        long totalCount = 0;

        for (PaymentStatusSummaryDto s : byStatus) {
            totalCount += s.count();
            switch (PaymentRecordStatus.valueOf(s.status())) {
                case SUCCEEDED -> {
                    succeeded = s.totalAmount();
                    succeededCount = s.count();
                }
                case FAILED -> {
                    failed = s.totalAmount();
                    failedCount = s.count();
                }
                case PENDING -> pending = s.totalAmount();
                case REFUNDED -> refunded = s.totalAmount();
            }
        }

        BigDecimal net = succeeded.subtract(refunded).max(BigDecimal.ZERO);
        BigDecimal avgSuccess = succeededCount > 0
                ? succeeded.divide(BigDecimal.valueOf(succeededCount), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        double successRate = totalCount > 0 ? Math.round((succeededCount * 1000.0) / totalCount) / 10.0 : 0.0;
        double failureRate = totalCount > 0 ? Math.round((failedCount * 1000.0) / totalCount) / 10.0 : 0.0;

        List<Object[]> paidRows = em.createQuery(
                "SELECT p.createdAt, p.amount FROM Payment p WHERE p.status = :st AND p.createdAt >= :start AND p.createdAt < :end ORDER BY p.createdAt ASC",
                Object[].class)
                .setParameter("st", PaymentRecordStatus.SUCCEEDED)
                .setParameter("start", range.startInstant)
                .setParameter("end", range.endExclusiveInstant)
                .getResultList();
        Map<String, BigDecimal> daily = new LinkedHashMap<>();
        for (Object[] r : paidRows) {
            String day = ((Instant) r[0]).atZone(ZoneOffset.UTC).toLocalDate().toString();
            daily.merge(day, (BigDecimal) r[1], BigDecimal::add);
        }
        List<TimeBucketAmount> overTime = daily.entrySet().stream()
                .map(e -> new TimeBucketAmount(e.getKey(), scale(e.getValue())))
                .toList();

        return new RevenueAnalyticsDto(
                range.start.toString(), range.end.toString(),
                scale(succeeded), scale(failed), scale(pending), scale(refunded), scale(net),
                avgSuccess, successRate, failureRate, overTime,
                "Only SUCCEEDED payments are counted as gross payment volume. PENDING and FAILED payments are excluded. Platform commissions are not recorded."
        );
    }

    @Transactional(readOnly = true)
    public List<RestaurantVolumeDto> getRestaurantAnalytics(LocalDate startDate, LocalDate endDate) {
        DateRange range = validateRange(startDate, endDate);
        return getRestaurantAnalyticsInternal(range.startInstant, range.endExclusiveInstant);
    }

    private List<RestaurantVolumeDto> getRestaurantAnalyticsInternal(Instant start, Instant end) {
        List<Object[]> rows = em.createQuery("""
                SELECT r.id, r.restaurantName,
                       COUNT(o),
                       SUM(CASE WHEN o.status = :del THEN 1 ELSE 0 END),
                       SUM(CASE WHEN o.status IN (:can, :rej) THEN 1 ELSE 0 END),
                       COALESCE(SUM(o.total), 0)
                FROM Restaurant r
                LEFT JOIN Order o ON o.restaurantId = r.id AND o.createdAt >= :start AND o.createdAt < :end
                GROUP BY r.id, r.restaurantName
                ORDER BY COUNT(o) DESC
                """, Object[].class)
                .setParameter("del", OrderStatus.DELIVERED)
                .setParameter("can", OrderStatus.CANCELLED)
                .setParameter("rej", OrderStatus.REJECTED)
                .setParameter("start", start)
                .setParameter("end", end)
                .setMaxResults(50)
                .getResultList();

        List<RestaurantVolumeDto> result = new ArrayList<>();
        for (Object[] r : rows) {
            result.add(new RestaurantVolumeDto(
                    (UUID) r[0],
                    (String) r[1],
                    ((Number) r[2]).longValue(),
                    r[3] != null ? ((Number) r[3]).longValue() : 0L,
                    r[4] != null ? ((Number) r[4]).longValue() : 0L,
                    scale(r[5] != null ? new BigDecimal(r[5].toString()) : BigDecimal.ZERO)
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<RiderPerformanceDto> getRiderAnalytics() {
        List<Object[]> rows = em.createQuery("""
                SELECT r.id, u.fullName, r.verificationStatus, r.availabilityStatus,
                       r.activeOrderCount, r.maxOrderCapacity,
                       COUNT(o),
                       SUM(CASE WHEN o.status = :del THEN 1 ELSE 0 END)
                FROM Rider r
                JOIN User u ON u.id = r.userId
                LEFT JOIN Order o ON o.assignedRiderId = r.id
                GROUP BY r.id, u.fullName, r.verificationStatus, r.availabilityStatus, r.activeOrderCount, r.maxOrderCapacity
                ORDER BY COUNT(o) DESC
                """, Object[].class)
                .setParameter("del", OrderStatus.DELIVERED)
                .setMaxResults(100)
                .getResultList();

        List<RiderPerformanceDto> result = new ArrayList<>();
        for (Object[] r : rows) {
            result.add(new RiderPerformanceDto(
                    (UUID) r[0],
                    (String) r[1],
                    r[2].toString(),
                    r[3].toString(),
                    ((Number) r[4]).intValue(),
                    ((Number) r[5]).intValue(),
                    ((Number) r[6]).longValue(),
                    r[7] != null ? ((Number) r[7]).longValue() : 0L
            ));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public DispatchAnalyticsDto getDispatchAnalytics() {
        Map<String, Long> jobsByStatus = new LinkedHashMap<>();
        for (DispatchJobStatus s : DispatchJobStatus.values()) jobsByStatus.put(s.name(), 0L);
        for (Object[] r : em.createQuery("SELECT j.status, COUNT(j) FROM DispatchJob j GROUP BY j.status", Object[].class).getResultList()) {
            jobsByStatus.put(((DispatchJobStatus) r[0]).name(), (Long) r[1]);
        }

        Map<String, Long> offersByStatus = new LinkedHashMap<>();
        for (OfferStatus s : OfferStatus.values()) offersByStatus.put(s.name(), 0L);
        for (Object[] r : em.createQuery("SELECT o.status, COUNT(o) FROM RiderOffer o GROUP BY o.status", Object[].class).getResultList()) {
            offersByStatus.put(((OfferStatus) r[0]).name(), (Long) r[1]);
        }

        long attempts = countQuery("SELECT COUNT(a) FROM DispatchAttempt a");
        return new DispatchAnalyticsDto(
                jobsByStatus,
                offersByStatus,
                jobsByStatus.getOrDefault(DispatchJobStatus.EXHAUSTED.name(), 0L),
                attempts
        );
    }

    @Transactional(readOnly = true)
    public List<PaymentStatusSummaryDto> getPaymentAnalytics(LocalDate startDate, LocalDate endDate) {
        DateRange range = validateRange(startDate, endDate);
        Map<PaymentRecordStatus, PaymentStatusSummaryDto> map = new LinkedHashMap<>();
        for (PaymentRecordStatus s : PaymentRecordStatus.values()) {
            map.put(s, new PaymentStatusSummaryDto(s.name(), 0L, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)));
        }

        List<Object[]> rows = em.createQuery(
                "SELECT p.status, COUNT(p), COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.createdAt >= :start AND p.createdAt < :end GROUP BY p.status",
                Object[].class)
                .setParameter("start", range.startInstant)
                .setParameter("end", range.endExclusiveInstant)
                .getResultList();
        for (Object[] r : rows) {
            PaymentRecordStatus st = (PaymentRecordStatus) r[0];
            map.put(st, new PaymentStatusSummaryDto(st.name(), (Long) r[1], scale((BigDecimal) r[2])));
        }
        return List.copyOf(map.values());
    }

    private record DateRange(LocalDate start, LocalDate end, Instant startInstant, Instant endExclusiveInstant) {
    }

    private DateRange validateRange(LocalDate startDate, LocalDate endDate) {
        LocalDate end = endDate != null ? endDate : LocalDate.now(ZoneOffset.UTC);
        LocalDate start = startDate != null ? startDate : end.minusDays(29);
        if (start.isAfter(end)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "Start date must be on or before end date.");
        }
        if (ChronoUnit.DAYS.between(start, end) > 366) {
            throw new AppException(HttpStatus.BAD_REQUEST, "DATE_RANGE_TOO_LARGE", "Date range cannot exceed 366 days.");
        }
        return new DateRange(
                start,
                end,
                start.atStartOfDay().toInstant(ZoneOffset.UTC),
                end.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
        );
    }

    private long countQuery(String jpql) {
        return em.createQuery(jpql, Long.class).getSingleResult();
    }

    private BigDecimal scale(BigDecimal val) {
        return val.setScale(2, RoundingMode.HALF_UP);
    }

    @SuppressWarnings("unchecked")
    private <T> T getCached(String key, java.util.function.Supplier<T> loader) {
        if (cacheTtlSeconds <= 0) return loader.get();
        Instant now = Instant.now();
        CacheEntry entry = cache.get(key);
        if (entry != null && entry.expiresAt.isAfter(now)) {
            return (T) entry.value;
        }
        T computed = loader.get();
        cache.put(key, new CacheEntry(computed, now.plusSeconds(cacheTtlSeconds)));
        return computed;
    }
}
