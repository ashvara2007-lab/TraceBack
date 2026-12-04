
package com.traceback.traceback.service;

import com.traceback.traceback.dto.ItemRequestRequest;
import com.traceback.traceback.dto.ItemRequestResponse;
import com.traceback.traceback.exception.ReportNotFoundException;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ItemRequestService {

    private final ItemRequestRepository itemRequestRepository;
    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;

    public ItemRequestService(
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository
    ) {
        this.itemRequestRepository = itemRequestRepository;
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
    }

    // 1. Send a claim request
    public ItemRequestResponse createRequest(
            ItemRequestRequest request,
            String email
    ) {

        User claimant = getUser(email);

        LostReport lostReport = lostReportRepository
                .findById(request.getLostReportId())
                .orElseThrow(() ->
                        new ReportNotFoundException("Lost report not found")
                );

        FoundItem foundItem = foundItemRepository
                .findById(request.getFoundItemId())
                .orElseThrow(() ->
                        new ReportNotFoundException("Found item not found")
                );

        // Only the owner of the Lost Report can claim
        if (!lostReport.getUserId().equals(claimant.getId())) {
            throw new AccessDeniedException(
                    "You can only request items for your own lost reports"
            );
        }

        // A user cannot claim their own Found Item
        if (foundItem.getUserId().equals(claimant.getId())) {
            throw new IllegalArgumentException(
                    "You cannot request your own found item"
            );
        }

        if (!"OPEN".equals(lostReport.getStatus())) {
            throw new IllegalArgumentException(
                    "This Lost Report is no longer open"
            );
        }

        if (!"AVAILABLE".equals(foundItem.getStatus())) {
            throw new IllegalArgumentException(
                    "This Found Item is no longer available"
            );
        }

        // Prevent duplicate requests for the same pair
        if (itemRequestRepository.existsByLostReportIdAndFoundItemId(
                lostReport.getId(),
                foundItem.getId()
        )) {
            throw new IllegalArgumentException(
                    "A request already exists for this Lost Report and Found Item"
            );
        }

        LocalDateTime now = LocalDateTime.now();

        ItemRequest itemRequest = new ItemRequest();

        itemRequest.setLostReportId(lostReport.getId());
        itemRequest.setFoundItemId(foundItem.getId());

        itemRequest.setClaimantId(claimant.getId());
        itemRequest.setClaimantName(claimant.getName());

        itemRequest.setFinderId(foundItem.getUserId());
        itemRequest.setFinderName(foundItem.getUserName());

        itemRequest.setOwnershipDetails(
                request.getOwnershipDetails().trim()
        );

        itemRequest.setStatus(RequestStatus.PENDING);
        itemRequest.setCreatedAt(now);
        itemRequest.setUpdatedAt(now);

        ItemRequest saved = itemRequestRepository.save(itemRequest);

        return mapToResponse(saved);
    }

    // 2. View requests sent by the claimant
    public List<ItemRequestResponse> getSentRequests(String email) {

        User user = getUser(email);

        return itemRequestRepository
                .findByClaimantId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // 3. View requests received by the finder
    public List<ItemRequestResponse> getReceivedRequests(String email) {

        User user = getUser(email);

        return itemRequestRepository
                .findByFinderId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // 4. View a specific request
    public ItemRequestResponse getRequestById(
            String requestId,
            String email
    ) {

        User user = getUser(email);

        ItemRequest request = getRequest(requestId);

        verifyParticipant(request, user.getId());

        return mapToResponse(request);
    }

    // 5. Finder accepts a request
    public ItemRequestResponse acceptRequest(
            String requestId,
            String email
    ) {

        User finder = getUser(email);

        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyPending(request);

        FoundItem foundItem = foundItemRepository
                .findById(request.getFoundItemId())
                .orElseThrow(() ->
                        new ReportNotFoundException("Found item not found")
                );

        LostReport lostReport = lostReportRepository
                .findById(request.getLostReportId())
                .orElseThrow(() ->
                        new ReportNotFoundException("Lost report not found")
                );

        if (!"AVAILABLE".equals(foundItem.getStatus())
                || !"OPEN".equals(lostReport.getStatus())) {
            throw new IllegalArgumentException(
                    "This item or Lost Report is no longer available"
            );
        }

        // Accept the selected request
        LocalDateTime now = LocalDateTime.now();

        request.setStatus(RequestStatus.ACCEPTED);
        request.setUpdatedAt(now);

        // Mark the Found Item as claimed
        foundItem.setStatus("CLAIMED");
        foundItem.setUpdatedAt(now);

        // Close the Lost Report from further matching
        lostReport.setStatus("MATCHED");
        lostReport.setUpdatedAt(now);

        foundItemRepository.save(foundItem);
        lostReportRepository.save(lostReport);

        // Reject other pending requests for the same Found Item
        List<ItemRequest> otherRequests =
                itemRequestRepository.findByFoundItemIdAndStatus(
                        foundItem.getId(),
                        RequestStatus.PENDING
                );

        for (ItemRequest other : otherRequests) {

            if (!other.getId().equals(request.getId())) {
                other.setStatus(RequestStatus.REJECTED);
                other.setUpdatedAt(now);
            }
        }

        itemRequestRepository.saveAll(otherRequests);

        ItemRequest saved = itemRequestRepository.save(request);

        return mapToResponse(saved);
    }

    // 6. Finder rejects a request
    public ItemRequestResponse rejectRequest(
            String requestId,
            String email
    ) {

        User finder = getUser(email);

        ItemRequest request = getRequest(requestId);

        verifyFinder(request, finder.getId());
        verifyPending(request);

        request.setStatus(RequestStatus.REJECTED);
        request.setUpdatedAt(LocalDateTime.now());

        return mapToResponse(
                itemRequestRepository.save(request)
        );
    }

    // Helper methods

    private User getUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );
    }

    private ItemRequest getRequest(String requestId) {

        return itemRequestRepository.findById(requestId)
                .orElseThrow(() ->
                        new ReportNotFoundException("Request not found")
                );
    }

    private void verifyParticipant(
            ItemRequest request,
            String userId
    ) {

        if (!request.getClaimantId().equals(userId)
                && !request.getFinderId().equals(userId)) {

            throw new AccessDeniedException(
                    "You are not authorized to view this request"
            );
        }
    }

    private void verifyFinder(
            ItemRequest request,
            String userId
    ) {

        if (!request.getFinderId().equals(userId)) {
            throw new AccessDeniedException(
                    "Only the finder can manage this request"
            );
        }
    }

    private void verifyPending(ItemRequest request) {

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalArgumentException(
                    "Only pending requests can be accepted or rejected"
            );
        }
    }

    private ItemRequestResponse mapToResponse(ItemRequest request) {

        return new ItemRequestResponse(
                request.getId(),
                request.getLostReportId(),
                request.getFoundItemId(),
                request.getClaimantId(),
                request.getClaimantName(),
                request.getFinderId(),
                request.getFinderName(),
                request.getOwnershipDetails(),
                request.getStatus(),
                request.getCreatedAt(),
                request.getUpdatedAt()
        );
    }
}
