package com.tomato.order.service;

import com.tomato.menu.domain.MenuItem;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Authoritative server-side monetary calculation service.
 * Never trusts client-supplied unit prices, subtotals, taxes, delivery fees, or totals.
 */
@Service
public class OrderPricingService {

    public static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("499.00");
    public static final BigDecimal STANDARD_DELIVERY_FEE = new BigDecimal("40.00");
    public static final BigDecimal TAX_RATE = new BigDecimal("0.05");

    public record PriceBreakdown(
            BigDecimal subtotal,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal discountAmount,
            BigDecimal total
    ) {
    }

    public BigDecimal effectiveUnitPrice(MenuItem item) {
        if (item.getDiscountedPrice() != null
                && item.getDiscountedPrice().compareTo(item.getPrice()) < 0) {
            return scale(item.getDiscountedPrice());
        }
        return scale(item.getPrice());
    }

    public PriceBreakdown calculate(BigDecimal subtotal) {
        BigDecimal safeSubtotal = scale(subtotal);
        if (safeSubtotal.compareTo(BigDecimal.ZERO) <= 0) {
            BigDecimal zero = scale(BigDecimal.ZERO);
            return new PriceBreakdown(zero, zero, zero, zero, zero);
        }

        BigDecimal deliveryFee = safeSubtotal.compareTo(FREE_DELIVERY_THRESHOLD) >= 0
                ? scale(BigDecimal.ZERO)
                : scale(STANDARD_DELIVERY_FEE);
        BigDecimal taxAmount = scale(safeSubtotal.multiply(TAX_RATE));
        BigDecimal discountAmount = scale(BigDecimal.ZERO);
        BigDecimal total = scale(safeSubtotal.add(deliveryFee).add(taxAmount).subtract(discountAmount));

        return new PriceBreakdown(safeSubtotal, deliveryFee, taxAmount, discountAmount, total);
    }

    public BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
