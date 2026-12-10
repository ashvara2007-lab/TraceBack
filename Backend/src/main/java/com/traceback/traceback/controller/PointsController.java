package com.traceback.traceback.controller;

import com.traceback.traceback.dto.PointsSummaryResponse;
import com.traceback.traceback.service.PointsService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/points")
public class PointsController {

    private final PointsService pointsService;

    public PointsController(PointsService pointsService) {
        this.pointsService = pointsService;
    }

    @GetMapping("/me")
    public ResponseEntity<PointsSummaryResponse> getMyPoints(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                pointsService.getMyPoints(authentication.getName())
        );
    }
}
