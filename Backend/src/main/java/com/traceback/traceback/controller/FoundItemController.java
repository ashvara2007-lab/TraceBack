package com.traceback.traceback.controller;

import com.traceback.traceback.dto.FoundItemRequest;
import com.traceback.traceback.dto.FoundItemResponse;
import com.traceback.traceback.service.FoundItemService;

import jakarta.validation.Valid;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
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
    public ResponseEntity<List<FoundItemResponse>> getAllFoundItems(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            Authentication authentication
    ) {
        boolean hasFilter = q != null || category != null || location != null
                || brand != null || status != null || fromDate != null || toDate != null || sort != null;
        String viewerEmail = authentication != null ? authentication.getName() : null;

        return ResponseEntity.ok(
                hasFilter
                        ? foundItemService.searchFoundItems(q, category, location, brand, status, fromDate, toDate, sort, viewerEmail, page, size)
                        : foundItemService.getAllFoundItems(viewerEmail, page, size)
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
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                foundItemService.getFoundItemById(
                        id,
                        authentication != null ? authentication.getName() : null
                )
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