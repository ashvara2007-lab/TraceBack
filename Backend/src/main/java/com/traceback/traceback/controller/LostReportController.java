package com.traceback.traceback.controller;

import com.traceback.traceback.dto.LostReportRequest;
import com.traceback.traceback.dto.LostReportResponse;
import com.traceback.traceback.service.LostReportService;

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
@RequestMapping("/api/lost-reports")
public class LostReportController {

    private final LostReportService lostReportService;

    public LostReportController(LostReportService lostReportService) {
        this.lostReportService = lostReportService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LostReportResponse> createReport(
            @Valid @RequestPart("report") LostReportRequest request,
            @RequestPart(value = "image", required = false) MultipartFile image,
            Authentication authentication
    ) {

        LostReportResponse response = lostReportService.createReport(
                request,
                image,
                authentication.getName()
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping
    public ResponseEntity<List<LostReportResponse>> getAllReports(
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
                        ? lostReportService.searchReports(q, category, location, brand, status, fromDate, toDate, sort, viewerEmail, page, size)
                        : lostReportService.getAllReports(viewerEmail, page, size)
        );
    }

    @GetMapping("/my")
    public ResponseEntity<List<LostReportResponse>> getMyReports(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                lostReportService.getMyReports(authentication.getName())
        );
    }

    @GetMapping("/{id}")
    public ResponseEntity<LostReportResponse> getReport(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                lostReportService.getReportById(
                        id,
                        authentication != null ? authentication.getName() : null
                )
        );
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteReport(
            @PathVariable String id,
            Authentication authentication
    ) {

        lostReportService.deleteReport(
                id,
                authentication.getName()
        );

        return ResponseEntity.noContent().build();
    }
}