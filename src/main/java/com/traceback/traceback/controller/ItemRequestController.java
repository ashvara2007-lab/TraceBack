
package com.traceback.traceback.controller;

import com.traceback.traceback.dto.ItemRequestRequest;
import com.traceback.traceback.dto.ItemRequestResponse;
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
}
