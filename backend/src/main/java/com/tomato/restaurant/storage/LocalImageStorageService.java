package com.tomato.restaurant.storage;

import com.tomato.common.exception.AppException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Local persistent filesystem image storage implementation.
 * Validates actual file magic bytes (PNG, JPEG, WebP, GIF) — never trusts extensions alone.
 */
@Service
public class LocalImageStorageService implements ImageStorageService {

    private static final Pattern SAFE_FILENAME = Pattern.compile("^[a-f0-9\\-]{36}\\.(png|jpg|webp|gif)$");

    private final Path uploadRoot;
    private final long maxImageBytes;

    public LocalImageStorageService(
            @Value("${app.storage.upload-dir:./uploads}") String uploadDir,
            @Value("${app.storage.max-image-bytes:5242880}") long maxImageBytes
    ) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.maxImageBytes = maxImageBytes;
        try {
            Files.createDirectories(this.uploadRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload directory: " + this.uploadRoot, ex);
        }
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

        byte[] header = new byte[12];
        int bytesRead;
        try (InputStream in = file.getInputStream()) {
            bytesRead = in.read(header);
        } catch (IOException ex) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_READ_ERROR", "Unable to read uploaded file.");
        }

        DetectedImage detected = detectFromMagicBytes(header, bytesRead);
        String filename = UUID.randomUUID() + "." + detected.extension();
        Path target = uploadRoot.resolve(filename).normalize();

        if (!target.startsWith(uploadRoot)) {
            throw new AppException(HttpStatus.BAD_REQUEST, "INVALID_FILENAME", "Invalid storage path.");
        }

        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new AppException(HttpStatus.INTERNAL_SERVER_ERROR, "UPLOAD_SAVE_ERROR", "Failed to save image file.");
        }

        return new StoredImage(filename, "/api/uploads/" + filename, detected.contentType(), file.getSize());
    }

    @Override
    public Resource loadAsResource(String filename) {
        if (filename == null || !SAFE_FILENAME.matcher(filename).matches()) {
            throw new AppException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found.");
        }
        Path filePath = uploadRoot.resolve(filename).normalize();
        if (!filePath.startsWith(uploadRoot) || !Files.exists(filePath)) {
            throw new AppException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found.");
        }
        try {
            return new UrlResource(filePath.toUri());
        } catch (MalformedURLException ex) {
            throw new AppException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found.");
        }
    }

    @Override
    public String detectContentType(String filename) {
        if (filename.endsWith(".png")) return "image/png";
        if (filename.endsWith(".jpg")) return "image/jpeg";
        if (filename.endsWith(".webp")) return "image/webp";
        if (filename.endsWith(".gif")) return "image/gif";
        return "application/octet-stream";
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
