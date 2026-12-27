package com.tomato.restaurant.storage;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

/**
 * Storage abstraction allowing local disk storage in development
 * and S3-compatible object storage in production.
 */
public interface ImageStorageService {

    record StoredImage(String filename, String publicUrl, String contentType, long sizeBytes) {
    }

    StoredImage store(MultipartFile file);

    Resource loadAsResource(String filename);

    String detectContentType(String filename);
}
