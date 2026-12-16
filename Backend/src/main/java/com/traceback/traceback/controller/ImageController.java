
package com.traceback.traceback.controller;

import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.service.ImageService;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/images")
public class ImageController {

    private final ImageService imageService;
    private final UserRepository userRepository;

    public ImageController(
            ImageService imageService,
            UserRepository userRepository
    ) {
        this.imageService = imageService;
        this.userRepository = userRepository;
    }

    // Retrieve an image only when the authenticated user is authorized
    @GetMapping("/{imageId}")
    public ResponseEntity<byte[]> getImage(
            @PathVariable String imageId,
            Authentication authentication
    ) {

        User user = userRepository.findByEmail(authentication.getName())
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        byte[] image = imageService.getImageBytes(
                imageId,
                user.getId()
        );

        String contentType =
                imageService.getImageContentType(imageId);

        MediaType mediaType;

        try {
            mediaType = MediaType.parseMediaType(contentType);
        } catch (IllegalArgumentException exception) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .contentType(mediaType)
                .body(image);
    }
}
