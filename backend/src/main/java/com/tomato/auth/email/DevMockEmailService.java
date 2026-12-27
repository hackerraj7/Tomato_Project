package com.tomato.auth.email;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Development-friendly mock email service.
 * Clearly distinguishes dev behavior from production SMTP/transactional email delivery.
 * Replace with a real provider (e.g., SES, Resend, Postmark) for production deployments.
 */
@Service
public class DevMockEmailService implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(DevMockEmailService.class);

    private final String frontendUrl;

    public DevMockEmailService(@Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.frontendUrl = frontendUrl;
    }

    @Override
    public void sendPasswordResetEmail(String recipientEmail, String resetToken, long expiresInMinutes) {
        String resetLink = frontendUrl + "/reset-password?token=" + resetToken;
        // Development-only mock delivery. Do NOT log raw tokens in production email adapters.
        log.info(
                "[DEV MOCK EMAIL] Password reset requested (expires in {} min). Link: {}",
                expiresInMinutes,
                resetLink
        );
    }

    @Override
    public void sendVerificationNotice(String recipientEmail, String fullName) {
        log.info(
                "[DEV MOCK EMAIL] Welcome email queued for new account holder '{}' (email verification pending).",
                fullName
        );
    }
}
