package com.traceback.traceback.controller;

import com.traceback.traceback.dto.FoundItemRequest;
import com.traceback.traceback.dto.FoundItemResponse;
import com.traceback.traceback.service.FoundItemService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/found-items")
public class FoundItemController {

    private final FoundItemService foundItemService;

    public FoundItemController(FoundItemService foundItemService) {
        this.foundItemService = foundItemService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FoundItemResponse> createFoundItem(
            @Valid @RequestPart("item") FoundItemRequest request,
            @RequestPart(value = "image", required = false) MultipartFile image,
            Authentication authentication
    ) {

        FoundItemResponse response = foundItemService.createFoundItem(
                request,
                image,
                authentication.getName()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping
    public ResponseEntity<List<FoundItemResponse>> getAllFoundItems() {

        return ResponseEntity.ok(
                foundItemService.getAllFoundItems()
        );
    }

    @GetMapping("/my")
    public ResponseEntity<List<FoundItemResponse>> getMyFoundItems(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                foundItemService.getMyFoundItems(authentication.getName())
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<FoundItemResponse> getFoundItem(
            @PathVariable String id
    ) {

        return ResponseEntity.ok(
                foundItemService.getFoundItemById(id)
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFoundItem(
            @PathVariable String id,
            Authentication authentication
    ) {

        foundItemService.deleteFoundItem(
                id,
                authentication.getName()
        );

        return ResponseEntity.noContent().build();
    }
}