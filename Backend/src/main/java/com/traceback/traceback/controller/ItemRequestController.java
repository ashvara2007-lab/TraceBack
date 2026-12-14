
package com.traceback.traceback.controller;

import com.traceback.traceback.dto.HandoverScheduleRequest;
import com.traceback.traceback.dto.ItemRequestRequest;
import com.traceback.traceback.dto.ItemRequestResponse;
import com.traceback.traceback.dto.OwnershipVerificationRequest;
import com.traceback.traceback.dto.QrTokenResponse;
import com.traceback.traceback.dto.QrVerifyRequest;

import com.traceback.traceback.service.ItemRequestService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/requests")
public class ItemRequestController {

    private final ItemRequestService itemRequestService;

    public ItemRequestController(ItemRequestService itemRequestService) {
        this.itemRequestService = itemRequestService;
    }

    // Create a claim request
    @PostMapping
    public ResponseEntity<ItemRequestResponse> createRequest(
            @Valid @RequestBody ItemRequestRequest request,
            Authentication authentication
    ) {

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(itemRequestService.createRequest(
                        request,
                        authentication.getName()
                ));
    }

    // View requests sent by claimant
    @GetMapping("/sent")
    public ResponseEntity<List<ItemRequestResponse>> getSentRequests(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.getSentRequests(
                        authentication.getName()
                )
        );
    }

    // View requests received by finder
    @GetMapping("/received")
    public ResponseEntity<List<ItemRequestResponse>> getReceivedRequests(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.getReceivedRequests(
                        authentication.getName()
                )
        );
    }

    // View a specific request
    @GetMapping("/{id}")
    public ResponseEntity<ItemRequestResponse> getRequest(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.getRequestById(
                        id,
                        authentication.getName()
                )
        );
    }

    // Finder verifies ownership details
    @PutMapping("/{id}/verify-ownership")
    public ResponseEntity<ItemRequestResponse> verifyOwnership(
            @PathVariable String id,
            @Valid @RequestBody OwnershipVerificationRequest request,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.verifyOwnership(
                        id,
                        request,
                        authentication.getName()
                )
        );
    }

    // Finder accepts a verified request
    @PutMapping("/{id}/accept")
    public ResponseEntity<ItemRequestResponse> acceptRequest(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.acceptRequest(
                        id,
                        authentication.getName()
                )
        );
    }

    // Finder rejects a request
    @PutMapping("/{id}/reject")
    public ResponseEntity<ItemRequestResponse> rejectRequest(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.rejectRequest(
                        id,
                        authentication.getName()
                )
        );
    }

    // Finder confirms physical handover
    @PutMapping("/{id}/confirm-handover")
    public ResponseEntity<ItemRequestResponse> confirmHandover(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.confirmHandover(
                        id,
                        authentication.getName()
                )
        );
    }

    // Claimant confirms receipt
    @PutMapping("/{id}/confirm-receipt")
    public ResponseEntity<ItemRequestResponse> confirmReceipt(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.confirmReceipt(
                        id,
                        authentication.getName()
                )
        );
    }

    // Participant proposes or updates campus handover appointment
    @PutMapping("/{id}/schedule-handover")
    public ResponseEntity<ItemRequestResponse> scheduleHandover(
            @PathVariable String id,
            @Valid @RequestBody HandoverScheduleRequest request,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.scheduleHandover(
                        id,
                        request,
                        authentication.getName()
                )
        );
    }

    // Finder generates a single-use handover QR token
    @PostMapping("/{id}/qr-token")
    public ResponseEntity<QrTokenResponse> generateQrToken(
            @PathVariable String id,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.generateQrToken(
                        id,
                        authentication.getName()
                )
        );
    }

    // Claimant scans and verifies a specific request's handover QR
    @PostMapping("/{id}/qr-verify")
    public ResponseEntity<ItemRequestResponse> verifyQrForRequest(
            @PathVariable String id,
            @Valid @RequestBody QrVerifyRequest request,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.verifyQrHandover(
                        id,
                        request.getQrPayload(),
                        authentication.getName()
                )
        );
    }

    // Claimant scans any handover QR payload directly
    @PostMapping("/qr-verify")
    public ResponseEntity<ItemRequestResponse> verifyQr(
            @Valid @RequestBody QrVerifyRequest request,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                itemRequestService.verifyQrHandover(
                        request.getRequestId(),
                        request.getQrPayload(),
                        authentication.getName()
                )
        );
    }
}
