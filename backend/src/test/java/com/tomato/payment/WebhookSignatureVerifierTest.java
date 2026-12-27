package com.tomato.payment;

import com.tomato.common.exception.AppException;
import com.tomato.payment.security.WebhookSignatureVerifier;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookSignatureVerifierTest {

    private static final String SECRET = "whsec_aiopen_r2_test";

    @Test
    void acceptsValidFreshSignatureOverExactRawBody() {
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(SECRET, 300);
        String rawBody = "{\"id\":\"evt-1\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"abc\",\"amount\":100.00}}";
        long now = Instant.now().getEpochSecond();
        String sig = verifier.computeHmacSha256Hex(SECRET, now + "." + rawBody);

        assertThatCode(() -> verifier.verify("t=" + now + ",v1=" + sig, rawBody))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsInvalidSignatureAndModifiedWhitespace() {
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(SECRET, 300);
        String rawBody = "{\"id\":\"evt-1\",\"type\":\"payment.succeeded\"}";
        long now = Instant.now().getEpochSecond();
        String sig = verifier.computeHmacSha256Hex(SECRET, now + "." + rawBody);

        assertThatThrownBy(() -> verifier.verify("t=" + now + ",v1=deadbeef", rawBody))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("signature");

        // Changing even one space invalidates HMAC over exact raw body
        assertThatThrownBy(() -> verifier.verify("t=" + now + ",v1=" + sig, rawBody + " "))
                .isInstanceOf(AppException.class);
    }

    @Test
    void rejectsExpiredTimestamp() {
        WebhookSignatureVerifier verifier = new WebhookSignatureVerifier(SECRET, 300);
        String rawBody = "{\"id\":\"evt-old\"}";
        long oldTs = Instant.now().getEpochSecond() - 600;
        String sig = verifier.computeHmacSha256Hex(SECRET, oldTs + "." + rawBody);

        assertThatThrownBy(() -> verifier.verify("t=" + oldTs + ",v1=" + sig, rawBody))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("freshness");
    }
}
