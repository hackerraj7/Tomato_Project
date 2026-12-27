package com.tomato.payment.provider;

import com.tomato.payment.domain.PaymentMethod;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Payment provider abstraction allowing MockPaymentProvider in development
 * and real gateways (Stripe, Razorpay, etc.) in production.
 */
public interface PaymentProvider {

    record ProviderIntent(String providerName, String providerPaymentId, String clientSecret) {
    }

    String getProviderName();

    ProviderIntent createPaymentIntent(UUID orderId, BigDecimal amount, String currency, PaymentMethod method);
}
