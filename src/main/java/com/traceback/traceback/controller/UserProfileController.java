
package com.traceback.traceback.controller;

import com.traceback.traceback.dto.ContactDetailsResponse;
import com.traceback.traceback.dto.PhoneNumberRequest;
import com.traceback.traceback.dto.UserProfileResponse;

import com.traceback.traceback.service.UserProfileService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
public class UserProfileController {

    private final UserProfileService userProfileService;

    public UserProfileController(
            UserProfileService userProfileService
    ) {
        this.userProfileService = userProfileService;
    }

    // 1. Get my profile
    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getMyProfile(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                userProfileService.getMyProfile(
                        authentication.getName()
                )
        );
    }

    // 2. Add or update my phone number
    @PutMapping("/me/phone")
    public ResponseEntity<UserProfileResponse> updatePhoneNumber(
            @Valid @RequestBody PhoneNumberRequest request,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                userProfileService.updatePhoneNumber(
                        request,
                        authentication.getName()
                )
        );
    }

    // 3. Get the other participant's contact details
    @GetMapping("/requests/{requestId}/contact")
    public ResponseEntity<ContactDetailsResponse> getContactDetails(
            @PathVariable String requestId,
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                userProfileService.getContactDetails(
                        requestId,
                        authentication.getName()
                )
        );
    }
}
