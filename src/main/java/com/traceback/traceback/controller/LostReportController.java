package com.traceback.traceback.controller;

import com.traceback.traceback.dto.LostReportRequest;
import com.traceback.traceback.dto.LostReportResponse;
import com.traceback.traceback.service.LostReportService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.Authentication;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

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
    public ResponseEntity<List<LostReportResponse>> getAllReports() {

        return ResponseEntity.ok(
                lostReportService.getAllReports()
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
            @PathVariable String id
    ) {

        return ResponseEntity.ok(
                lostReportService.getReportById(id)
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