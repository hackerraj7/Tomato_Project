package com.tomato.restaurant.controller;

import com.tomato.restaurant.storage.ImageStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/uploads")
@Tag(name = "Media", description = "Public serving of validated uploaded images")
public class MediaController {

    private final ImageStorageService storageService;

    public MediaController(ImageStorageService storageService) {
        this.storageService = storageService;
    }

    @GetMapping("/{filename}")
    @Operation(summary = "Fetch an uploaded restaurant or menu image")
    public ResponseEntity<Resource> serveImage(@PathVariable String filename) {
        Resource resource = storageService.loadAsResource(filename);
        String contentType = storageService.detectContentType(filename);

        return ResponseEntity.ok()
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .contentType(MediaType.parseMediaType(contentType))
                .body(resource);
    }
}
