package com.tomato.payment.provider;

import com.tomato.payment.domain.PaymentMethod;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Development mock payment provider.
 * Never marks orders paid directly — payment completion occurs strictly via signed webhooks.
 */
@Component
public class MockPaymentProvider implements PaymentProvider {

    public static final String PROVIDER_NAME = "MOCK";

    @Override
    public String getProviderName() {
        return PROVIDER_NAME;
    }

    @Override
    public ProviderIntent createPaymentIntent(
            UUID orderId,
            BigDecimal amount,
            String currency,
            PaymentMethod method
    ) {
        String paymentId = "mock_pi_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String clientSecret = "mock_cs_" + UUID.randomUUID().toString().replace("-", "");
        return new ProviderIntent(PROVIDER_NAME, paymentId, clientSecret);
    }
}
