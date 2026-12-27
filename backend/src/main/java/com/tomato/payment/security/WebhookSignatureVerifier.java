package com.tomato.payment.security;

import com.tomato.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Verifies X-Signature webhook headers formatted as: t=<epochSeconds>,v1=<hexHmacSha256>
 * Signature payload: HMAC-SHA256(secret, "<timestamp>.<rawRequestBody>")
 */
@Service
public class WebhookSignatureVerifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookSignatureVerifier.class);
    private static final String HMAC_ALGO = "HmacSHA256";

    private final String webhookSecret;
    private final long toleranceSeconds;

    public WebhookSignatureVerifier(
            @Value("${app.payment.webhook-secret:}") String webhookSecret,
            @Value("${app.payment.webhook-tolerance-seconds:300}") long toleranceSeconds
    ) {
        this.webhookSecret = webhookSecret;
        this.toleranceSeconds = toleranceSeconds > 0 ? toleranceSeconds : 300;
    }

    public boolean isConfigured() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    public void verify(String signatureHeader, String rawBody) {
        if (!isConfigured()) {
            log.error("PAYMENT_WEBHOOK_SECRET is not configured; rejecting webhook request.");
            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "WEBHOOK_SECRET_NOT_CONFIGURED",
                    "Webhook verification secret is not configured."
            );
        }

        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new AppException(HttpStatus.UNAUTHORIZED, "MISSING_SIGNATURE", "Missing X-Signature header.");
        }

        ParsedHeader parsed = parseHeader(signatureHeader);
        long nowSeconds = Instant.now().getEpochSecond();
        if (Math.abs(nowSeconds - parsed.timestamp()) > toleranceSeconds) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "EXPIRED_WEBHOOK_TIMESTAMP",
                    "Webhook timestamp is outside the allowed freshness window."
            );
        }

        String signedPayload = parsed.timestamp() + "." + (rawBody != null ? rawBody : "");
        String expectedHex = computeHmacSha256Hex(webhookSecret, signedPayload);

        byte[] expectedBytes = expectedHex.getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = parsed.signature().toLowerCase().getBytes(StandardCharsets.UTF_8);

        if (!MessageDigest.isEqual(expectedBytes, actualBytes)) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_WEBHOOK_SIGNATURE",
                    "Webhook signature verification failed."
            );
        }
    }

    public String signForLocalSimulation(String rawBody, long epochSeconds) {
        if (!isConfigured()) {
            throw new AppException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "WEBHOOK_SECRET_NOT_CONFIGURED",
                    "Set PAYMENT_WEBHOOK_SECRET (e.g. whsec_aiopen_r2_test) to run mock webhook simulation."
            );
        }
        String signature = computeHmacSha256Hex(webhookSecret, epochSeconds + "." + rawBody);
        return "t=" + epochSeconds + ",v1=" + signature;
    }

    public String computeHmacSha256Hex(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGO));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute HMAC-SHA256 signature", ex);
        }
    }

    private ParsedHeader parseHeader(String header) {
        Long timestamp = null;
        String v1 = null;

        for (String part : header.split(",")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) continue;
            String key = trimmed.substring(0, eq).trim();
            String val = trimmed.substring(eq + 1).trim();
            if ("t".equals(key)) {
                try {
                    timestamp = Long.parseLong(val);
                } catch (NumberFormatException ex) {
                    throw new AppException(HttpStatus.UNAUTHORIZED, "INVALID_SIGNATURE_FORMAT", "Invalid webhook timestamp.");
                }
            } else if ("v1".equals(key)) {
                v1 = val;
            }
        }

        if (timestamp == null || v1 == null || v1.isBlank()) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_SIGNATURE_FORMAT",
                    "X-Signature header must follow the format t=<timestamp>,v1=<hex>."
            );
        }
        return new ParsedHeader(timestamp, v1);
    }

    private record ParsedHeader(long timestamp, String signature) {
    }
}
