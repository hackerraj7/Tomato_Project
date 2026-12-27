package com.tomato.auth.email;

public interface EmailService {

    void sendPasswordResetEmail(String recipientEmail, String resetToken, long expiresInMinutes);

    void sendVerificationNotice(String recipientEmail, String fullName);
}
