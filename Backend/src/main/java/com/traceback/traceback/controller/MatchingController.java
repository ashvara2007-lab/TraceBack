package com.traceback.traceback.controller;

import com.traceback.traceback.dto.MatchingResponse;
import com.traceback.traceback.service.MatchingService;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class MatchingController {

    private final MatchingService matchingService;

    public MatchingController(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @GetMapping("/matches")
    public ResponseEntity<List<MatchingResponse>> getMyMatches(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                matchingService.getMyMatches(authentication.getName())
        );
    }

    @GetMapping("/lost-reports/{reportId}/matches")
    public ResponseEntity<List<MatchingResponse>> getMatches(
            @PathVariable String reportId,
            Authentication authentication
    ) {

        List<MatchingResponse> matches =
                matchingService.findMatches(
                        reportId,
                        authentication.getName()
                );

        return ResponseEntity.ok(matches);
    }
}
