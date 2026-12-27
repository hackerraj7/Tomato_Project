package com.tomato.auth.service;

import com.tomato.auth.domain.AccountStatus;
import com.tomato.auth.domain.PasswordResetToken;
import com.tomato.auth.domain.RefreshToken;
import com.tomato.auth.domain.User;
import com.tomato.auth.domain.UserRole;
import com.tomato.auth.dto.AuthResponseData;
import com.tomato.auth.dto.CustomerRegisterRequest;
import com.tomato.auth.dto.LoginRequest;
import com.tomato.auth.dto.ResetPasswordRequest;
import com.tomato.auth.dto.RestaurantRegisterRequest;
import com.tomato.auth.dto.RiderRegisterRequest;
import com.tomato.auth.dto.UserSummaryDto;
import com.tomato.auth.email.EmailService;
import com.tomato.auth.repository.PasswordResetTokenRepository;
import com.tomato.auth.repository.RefreshTokenRepository;
import com.tomato.auth.repository.UserRepository;
import com.tomato.auth.security.JwtService;
import com.tomato.auth.security.TokenHashService;
import com.tomato.auth.config.JwtProperties;
import com.tomato.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    public record AuthResult(AuthResponseData data, String rawRefreshToken) {
    }

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final TokenHashService tokenHashService;
    private final EmailService emailService;
    private final long resetTokenExpirationMinutes;

    public AuthService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtProperties jwtProperties,
            TokenHashService tokenHashService,
            EmailService emailService,
            @Value("${app.reset-token-expiration-minutes:30}") long resetTokenExpirationMinutes
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.tokenHashService = tokenHashService;
        this.emailService = emailService;
        this.resetTokenExpirationMinutes = resetTokenExpirationMinutes;
    }

    @Transactional
    public AuthResult registerCustomer(CustomerRegisterRequest request, String userAgent, String ipAddress) {
        return registerUser(
                request.fullName(),
                request.email(),
                request.phoneNumber(),
                request.password(),
                request.confirmPassword(),
                UserRole.CUSTOMER,
                null,
                userAgent,
                ipAddress
        );
    }

    @Transactional
    public AuthResult registerRestaurant(RestaurantRegisterRequest request, String userAgent, String ipAddress) {
        return registerUser(
                request.fullName(),
                request.email(),
                request.phoneNumber(),
                request.password(),
                request.confirmPassword(),
                UserRole.RESTAURANT,
                request.restaurantName().trim(),
                userAgent,
                ipAddress
        );
    }

    @Transactional
    public AuthResult registerRider(RiderRegisterRequest request, String userAgent, String ipAddress) {
        return registerUser(
                request.fullName(),
                request.email(),
                request.phoneNumber(),
                request.password(),
                request.confirmPassword(),
                UserRole.RIDER,
                null,
                userAgent,
                ipAddress
        );
    }

    private AuthResult registerUser(
            String fullName,
            String rawEmail,
            String rawPhone,
            String password,
            String confirmPassword,
            UserRole assignedRole,
            String restaurantName,
            String userAgent,
            String ipAddress
    ) {
        if (assignedRole == UserRole.ADMIN) {
            throw new AppException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Admin accounts cannot be created publicly.");
        }

        if (!password.equals(confirmPassword)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "PASSWORD_MISMATCH", "Passwords do not match.");
        }

        String email = normalizeEmail(rawEmail);
        String phone = normalizePhone(rawPhone);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new AppException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "An account with this email already exists.");
        }

        if (phone != null && userRepository.existsByPhoneNumber(phone)) {
            throw new AppException(HttpStatus.CONFLICT, "PHONE_ALREADY_EXISTS", "An account with this phone number already exists.");
        }

        String passwordHash = passwordEncoder.encode(password);
        User user = new User(
                UUID.randomUUID(),
                fullName.trim(),
                email,
                phone,
                passwordHash,
                assignedRole,
                AccountStatus.ACTIVE,
                restaurantName
        );
        user.setLastLoginAt(Instant.now());
        User saved = userRepository.save(user);

        emailService.sendVerificationNotice(saved.getEmail(), saved.getFullName());
        log.info("Registered new user id={} role={}", saved.getId(), saved.getRole());

        return issueSessionTokens(saved, UUID.randomUUID(), userAgent, ipAddress);
    }

    @Transactional
    public AuthResult login(LoginRequest request, String userAgent, String ipAddress) {
        String email = normalizeEmail(request.email());
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_CREDENTIALS",
                        "Invalid email or password."
                ));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS",
                    "Invalid email or password."
            );
        }

        assertAccountActive(user);

        user.setLastLoginAt(Instant.now());
        User saved = userRepository.save(user);
        log.info("User login succeeded id={} role={}", saved.getId(), saved.getRole());

        return issueSessionTokens(saved, UUID.randomUUID(), userAgent, ipAddress);
    }

    @Transactional(noRollbackFor = AppException.class)
    public AuthResult refreshSession(String rawRefreshToken, String userAgent, String ipAddress) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AppException(HttpStatus.UNAUTHORIZED, "MISSING_REFRESH_TOKEN", "Refresh token is required.");
        }

        String tokenHash = tokenHashService.sha256Hex(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new AppException(
                        HttpStatus.UNAUTHORIZED,
                        "INVALID_REFRESH_TOKEN",
                        "Session is invalid or expired. Please sign in again."
                ));

        Instant now = Instant.now();

        // Reuse detection: presenting a revoked refresh token indicates possible theft.
        // Revoke the entire token family immediately so legitimate & attacker sessions must re-authenticate.
        if (existing.isRevoked()) {
            refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            log.warn("Refresh token reuse detected; revoked familyId={} userId={}",
                    existing.getFamilyId(), existing.getUser().getId());
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "REFRESH_TOKEN_REUSED",
                    "Session revoked for security reasons. Please sign in again."
            );
        }

        if (existing.isExpired(now)) {
            existing.revoke(now, null);
            refreshTokenRepository.save(existing);
            throw new AppException(
                    HttpStatus.UNAUTHORIZED,
                    "REFRESH_TOKEN_EXPIRED",
                    "Your session has expired. Please sign in again."
            );
        }

        User user = existing.getUser();
        assertAccountActive(user);

        String newRawRefreshToken = tokenHashService.generateOpaqueToken();
        String newTokenHash = tokenHashService.sha256Hex(newRawRefreshToken);

        existing.revoke(now, newTokenHash);
        refreshTokenRepository.save(existing);

        RefreshToken replacement = new RefreshToken(
                user,
                newTokenHash,
                existing.getFamilyId(),
                now.plusSeconds(jwtProperties.refreshTokenExpiration()),
                userAgent,
                ipAddress
        );
        refreshTokenRepository.save(replacement);

        String accessToken = jwtService.generateAccessToken(user);
        AuthResponseData responseData = AuthResponseData.bearer(
                accessToken,
                jwtService.getAccessTokenExpirationSeconds(),
                UserSummaryDto.from(user)
        );
        return new AuthResult(responseData, newRawRefreshToken);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = tokenHashService.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now());
            log.info("Revoked refresh token familyId={} on logout", token.getFamilyId());
        });
    }

    @Transactional(readOnly = true)
    public UserSummaryDto getCurrentUserProfile(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AppException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "User not found."));
        assertAccountActive(user);
        return UserSummaryDto.from(user);
    }

    @Transactional
    public void requestPasswordReset(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        // Never leak whether the email exists — always proceed silently for unknown emails.
        userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
                return;
            }
            Instant now = Instant.now();
            passwordResetTokenRepository.invalidateOpenTokensForUser(user.getId(), now);

            String rawToken = tokenHashService.generateOpaqueToken();
            String tokenHash = tokenHashService.sha256Hex(rawToken);
            PasswordResetToken resetToken = new PasswordResetToken(
                    user,
                    tokenHash,
                    now.plusSeconds(resetTokenExpirationMinutes * 60L)
            );
            passwordResetTokenRepository.save(resetToken);
            emailService.sendPasswordResetEmail(user.getEmail(), rawToken, resetTokenExpirationMinutes);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new AppException(HttpStatus.BAD_REQUEST, "PASSWORD_MISMATCH", "Passwords do not match.");
        }

        String tokenHash = tokenHashService.sha256Hex(request.token().trim());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new AppException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_RESET_TOKEN",
                        "This password reset link is invalid or has expired."
                ));

        Instant now = Instant.now();
        if (resetToken.isUsed() || resetToken.isExpired(now)) {
            throw new AppException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_RESET_TOKEN",
                    "This password reset link is invalid or has expired."
            );
        }

        User user = resetToken.getUser();
        assertAccountActive(user);

        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.saveAndFlush(user);

        resetToken.markUsed(now);
        passwordResetTokenRepository.saveAndFlush(resetToken);

        // Revoke all active refresh tokens so stolen sessions cannot persist after password reset.
        refreshTokenRepository.revokeAllForUser(user.getId(), now);
        log.info("Password reset completed and active sessions revoked for userId={}", user.getId());
    }

    private AuthResult issueSessionTokens(User user, UUID familyId, String userAgent, String ipAddress) {
        Instant now = Instant.now();
        String rawRefreshToken = tokenHashService.generateOpaqueToken();
        String refreshTokenHash = tokenHashService.sha256Hex(rawRefreshToken);

        RefreshToken refreshToken = new RefreshToken(
                user,
                refreshTokenHash,
                familyId,
                now.plusSeconds(jwtProperties.refreshTokenExpiration()),
                userAgent,
                ipAddress
        );
        refreshTokenRepository.save(refreshToken);

        String accessToken = jwtService.generateAccessToken(user);
        AuthResponseData data = AuthResponseData.bearer(
                accessToken,
                jwtService.getAccessTokenExpirationSeconds(),
                UserSummaryDto.from(user)
        );
        return new AuthResult(data, rawRefreshToken);
    }

    private void assertAccountActive(User user) {
        if (user.getAccountStatus() == AccountStatus.SUSPENDED) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_SUSPENDED",
                    "Your account has been suspended. Please contact support."
            );
        }
        if (user.getAccountStatus() == AccountStatus.INACTIVE) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_INACTIVE",
                    "Your account is inactive."
            );
        }
        if (user.getAccountStatus() == AccountStatus.PENDING_VERIFICATION) {
            throw new AppException(
                    HttpStatus.FORBIDDEN,
                    "ACCOUNT_PENDING_VERIFICATION",
                    "Please verify your account before signing in."
            );
        }
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizePhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        return phone.trim();
    }
}
