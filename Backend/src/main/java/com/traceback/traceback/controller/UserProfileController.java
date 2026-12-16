package com.traceback.traceback.controller;

import com.traceback.traceback.dto.ChangePasswordRequest;
import com.traceback.traceback.dto.ContactDetailsResponse;
import com.traceback.traceback.dto.DeleteAccountRequest;
import com.traceback.traceback.dto.PhoneNumberRequest;
import com.traceback.traceback.dto.PreferencesRequest;
import com.traceback.traceback.dto.UpdateProfileRequest;
import com.traceback.traceback.dto.UserProfileResponse;

import com.traceback.traceback.service.UserProfileService;

import jakarta.validation.Valid;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserProfileController {

    private final UserProfileService userProfileService;

    public UserProfileController(
            UserProfileService userProfileService
    ) {
        this.userProfileService = userProfileService;
    }

    @GetMapping("/me")
    public ResponseEntity<UserProfileResponse> getMyProfile(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.getMyProfile(authentication.getName())
        );
    }

    @PutMapping("/me")
    public ResponseEntity<UserProfileResponse> updateMyProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.updateProfile(request, authentication.getName())
        );
    }

    @PutMapping("/me/phone")
    public ResponseEntity<UserProfileResponse> updatePhoneNumber(
            @Valid @RequestBody PhoneNumberRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.updatePhoneNumber(request, authentication.getName())
        );
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UserProfileResponse> uploadAvatar(
            @RequestPart("image") MultipartFile image,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.updateAvatar(image, authentication.getName())
        );
    }

    @DeleteMapping("/me/avatar")
    public ResponseEntity<UserProfileResponse> removeAvatar(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.removeAvatar(authentication.getName())
        );
    }

    @PutMapping("/me/preferences")
    public ResponseEntity<UserProfileResponse> updatePreferences(
            @RequestBody PreferencesRequest request,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.updatePreferences(request, authentication.getName())
        );
    }

    @PutMapping("/me/password")
    public ResponseEntity<Map<String, String>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication authentication
    ) {
        String newToken = userProfileService.changePasswordAndIssueToken(request, authentication.getName());
        if (newToken != null && !newToken.isBlank()) {
            return ResponseEntity.ok(
                    Map.of(
                            "message", "Password updated successfully",
                            "token", newToken
                    )
            );
        }
        return ResponseEntity.ok(
                Map.of("message", "Password updated successfully")
        );
    }

    @DeleteMapping("/me")
    public ResponseEntity<Map<String, String>> deleteMyAccount(
            @Valid @RequestBody DeleteAccountRequest request,
            Authentication authentication
    ) {
        userProfileService.deleteAccount(request, authentication.getName());
        return ResponseEntity.ok(
                Map.of("message", "Account deleted permanently")
        );
    }

    @GetMapping("/requests/{requestId}/contact")
    public ResponseEntity<ContactDetailsResponse> getContactDetails(
            @PathVariable String requestId,
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                userProfileService.getContactDetails(requestId, authentication.getName())
        );
    }
}
