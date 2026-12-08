
package com.traceback.traceback.service;

import com.traceback.traceback.dto.ContactDetailsResponse;
import com.traceback.traceback.dto.PhoneNumberRequest;
import com.traceback.traceback.dto.UserProfileResponse;

import com.traceback.traceback.exception.ReportNotFoundException;

import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class UserProfileService {

    private final UserRepository userRepository;
    private final ItemRequestRepository itemRequestRepository;

    public UserProfileService(
            UserRepository userRepository,
            ItemRequestRepository itemRequestRepository
    ) {
        this.userRepository = userRepository;
        this.itemRequestRepository = itemRequestRepository;
    }

    // 1. Get the authenticated user's profile
    public UserProfileResponse getMyProfile(String email) {

        User user = getUser(email);

        return mapToProfileResponse(user);
    }

    // 2. Add or update the authenticated user's phone number
    public UserProfileResponse updatePhoneNumber(
            PhoneNumberRequest request,
            String email
    ) {

        User user = getUser(email);

        String phoneNumber = request.getPhoneNumber().trim();

        user.setPhoneNumber(phoneNumber);

        User savedUser = userRepository.save(user);

        return mapToProfileResponse(savedUser);
    }

    // 3. Get the other participant's contact details
    // Only available after the request has been accepted
    public ContactDetailsResponse getContactDetails(
            String requestId,
            String email
    ) {

        User currentUser = getUser(email);

        ItemRequest itemRequest = itemRequestRepository
                .findById(requestId)
                .orElseThrow(() ->
                        new ReportNotFoundException("Request not found")
                );

        // Only claimant or finder can access this request
        boolean isClaimant = Objects.equals(
                itemRequest.getClaimantId(),
                currentUser.getId()
        );

        boolean isFinder = Objects.equals(
                itemRequest.getFinderId(),
                currentUser.getId()
        );

        if (!isClaimant && !isFinder) {
            throw new AccessDeniedException(
                    "You are not authorized to view these contact details"
            );
        }

        // Contact sharing is allowed only after acceptance
        if (itemRequest.getStatus() != RequestStatus.ACCEPTED) {
            throw new AccessDeniedException(
                    "Contact details are available only after the request is accepted"
            );
        }

        // Determine whose contact details should be returned
        String otherUserId = isClaimant
                ? itemRequest.getFinderId()
                : itemRequest.getClaimantId();

        User otherUser = userRepository.findById(otherUserId)
                .orElseThrow(() ->
                        new ReportNotFoundException("User not found")
                );

        return new ContactDetailsResponse(
                otherUser.getId(),
                otherUser.getName(),
                otherUser.getPhoneNumber()
        );
    }

    // Helper: Find user using authenticated email
    private User getUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );
    }

    // Helper: Convert User into profile response
    private UserProfileResponse mapToProfileResponse(User user) {

        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhoneNumber()
        );
    }
}
