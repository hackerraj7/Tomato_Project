package com.tomato.restaurant.storage;

import com.tomato.common.exception.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Durable PostgreSQL-backed image storage implementation.
 * Ensures uploaded restaurant and menu images persist permanently across
 * ephemeral container restarts, scale-to-zero events, and redeployments.
 * Validates actual file magic bytes (PNG, JPEG, WebP, GIF) — never trusts extensions alone.
 */
@Service
@Primary
public class PostgresImageStorageService implements ImageStorageService {

    private static final Logger log = LoggerFactory.getLogger(PostgresImageStorageService.class);
    private static final Pattern SAFE_FILENAME = Pattern.compile("^[a-f0-9\\-]{36}\\.(png|jpg|webp|gif)$");

    private final JdbcTemplate jdbcTemplate;
    private final LocalImageStorageService legacyFallback;
    private final long maxImageBytes;

    public PostgresImageStorageService(
            JdbcTemplate jdbcTemplate,
            LocalImageStorageService legacyFallback,
            @Value("${app.storage.max-image-bytes:5242880}") long maxImageBytes
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.legacyFallback = legacyFallback;
        this.maxImageBytes = maxImageBytes;
    }

    @Override
    public StoredImage store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "Please select an image file to upload.");
        }
        if (file.getSize() > maxImageBytes) {
            throw new AppException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "Image file must be 5 MB or smaller."
            );
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_READ_ERROR", "Unable to read uploaded file.");
        }

        if (bytes.length == 0) {
            throw new AppException(HttpStatus.BAD_REQUEST, "EMPTY_FILE", "Please select an image file to upload.");
        }
        if (bytes.length > maxImageBytes) {
            throw new AppException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "Image file must be 5 MB or smaller."
            );
        }

        DetectedImage detected = detectFromMagicBytes(bytes, bytes.length);
        String filename = UUID.randomUUID() + "." + detected.extension();

        jdbcTemplate.update(
                "INSERT INTO uploaded_images (filename, content_type, size_bytes, data, created_at) VALUES (?, ?, ?, ?, ?)",
                filename,
                detected.contentType(),
                (long) bytes.length,
                bytes,
                Timestamp.from(Instant.now())
        );

        log.debug("Persisted uploaded image {} ({} bytes, {}) in PostgreSQL", filename, bytes.length, detected.contentType());
        return new StoredImage(filename, "/api/uploads/" + filename, detected.contentType(), bytes.length);
    }

    @Override
    public Resource loadAsResource(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            throw new AppException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found.");
        }

        try {
            byte[] data = jdbcTemplate.queryForObject(
                    "SELECT data FROM uploaded_images WHERE filename = ?",
                    byte[].class,
                    filename
            );
            if (data != null && data.length > 0) {
                return new ByteArrayResource(data);
            }
        } catch (EmptyResultDataAccessException ignored) {
            // Fall through to legacy local filesystem lookup for any pre-migration dev files.
        }

        return legacyFallback.loadAsResource(filename);
    }

    @Override
    public String detectContentType(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            return "application/octet-stream";
        }
        try {
            String ct = jdbcTemplate.queryForObject(
                    "SELECT content_type FROM uploaded_images WHERE filename = ?",
                    String.class,
                    filename
            );
            if (ct != null && !ct.isBlank()) {
                return ct;
            }
        } catch (EmptyResultDataAccessException ignored) {
            // Fall through to extension-based fallback for legacy local files.
        }
        return legacyFallback.detectContentType(filename);
    }

    private DetectedImage detectFromMagicBytes(byte[] h, int len) {
        if (len >= 8
                && (h[0] & 0xFF) == 0x89 && h[1] == 0x50 && h[2] == 0x4E && h[3] == 0x47
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) {
            return new DetectedImage("png", "image/png");
        }
        if (len >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) {
            return new DetectedImage("jpg", "image/jpeg");
        }
        if (len >= 12
                && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            return new DetectedImage("webp", "image/webp");
        }
        if (len >= 6
                && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8'
                && (h[4] == '7' || h[4] == '9') && h[5] == 'a') {
            return new DetectedImage("gif", "image/gif");
        }
        throw new AppException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_IMAGE_TYPE",
                "Only valid PNG, JPEG, WebP, or GIF image files are allowed."
        );
    }

    private record DetectedImage(String extension, String contentType) {
    }
}
