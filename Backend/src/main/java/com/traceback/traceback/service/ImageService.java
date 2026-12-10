
package com.traceback.traceback.service;

import com.mongodb.client.gridfs.model.GridFSFile;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.bson.types.ObjectId;

import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.data.mongodb.gridfs.GridFsOperations;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

@Service
public class ImageService {

    private final GridFsTemplate gridFsTemplate;
    private final GridFsOperations gridFsOperations;

    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final UserRepository userRepository;
    private final MatchingService matchingService;

    public ImageService(
            GridFsTemplate gridFsTemplate,
            GridFsOperations gridFsOperations,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            ItemRequestRepository itemRequestRepository,
            UserRepository userRepository,
            MatchingService matchingService
    ) {
        this.gridFsTemplate = gridFsTemplate;
        this.gridFsOperations = gridFsOperations;
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.userRepository = userRepository;
        this.matchingService = matchingService;
    }

    // 1. Store an uploaded image
    public String storeImage(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Image file is required"
            );
        }

        String contentType = file.getContentType();

        if (contentType == null
                || !contentType.toLowerCase().startsWith("image/")) {

            throw new IllegalArgumentException(
                    "Only image files are allowed"
            );
        }

        try {

            return gridFsTemplate.store(
                    file.getInputStream(),
                    file.getOriginalFilename(),
                    contentType
            ).toString();

        } catch (IOException exception) {

            throw new RuntimeException(
                    "Unable to store image",
                    exception
            );
        }
    }

    // 2. Find an image in GridFS
    public GridFSFile getImage(String imageId) {

        if (imageId == null || !ObjectId.isValid(imageId)) {
            throw new IllegalArgumentException(
                    "Invalid image ID"
            );
        }

        GridFSFile file = gridFsTemplate.findOne(
                org.springframework.data.mongodb.core.query.Query.query(
                        org.springframework.data.mongodb.core.query.Criteria
                                .where("_id")
                                .is(new ObjectId(imageId))
                )
        );

        if (file == null) {
            throw new IllegalArgumentException(
                    "Image not found"
            );
        }

        return file;
    }

    // 3. Retrieve image bytes only after authorization
    public byte[] getImageBytes(
            String imageId,
            String userId
    ) {

        verifyImageAccess(imageId, userId);

        GridFSFile file = getImage(imageId);

        try {

            return gridFsOperations.getResource(file)
                    .getContentAsByteArray();

        } catch (IOException exception) {

            throw new RuntimeException(
                    "Unable to retrieve image",
                    exception
            );
        }
    }

    // 4. Retrieve image content type
    public String getImageContentType(String imageId) {

        GridFSFile file = getImage(imageId);

        if (file.getMetadata() != null) {
            Object contentType = file.getMetadata().get("_contentType");
            if (contentType == null) {
                contentType = file.getMetadata().get("contentType");
            }
            if (contentType != null) {
                return contentType.toString();
            }
        }

        return "application/octet-stream";
    }

    // 5. Verify whether the authenticated user can access an image
    private void verifyImageAccess(
            String imageId,
            String userId
    ) {

        // Check whether this image belongs to a Lost Report
        LostReport lostReport = lostReportRepository
                .findByImageId(imageId)
                .orElse(null);

        if (lostReport != null) {

            // Owner can always access their own report image
            if (Objects.equals(lostReport.getUserId(), userId)) {
                return;
            }

            // Other participant can access after acceptance
            List<ItemRequest> requests =
                    itemRequestRepository.findByLostReportId(
                            lostReport.getId()
                    );

            for (ItemRequest request : requests) {

                if ((request.getStatus() == RequestStatus.ACCEPTED
                        || request.getStatus() == RequestStatus.COMPLETED)
                        && isParticipant(request, userId)) {
                    return;
                }
            }

            throw new AccessDeniedException(
                    "You are not authorized to access this Lost Report image"
            );
        }

        // Check whether this image belongs to a Found Item
        FoundItem foundItem = foundItemRepository
                .findByImageId(imageId)
                .orElse(null);

        if (foundItem != null) {

            // Owner can always access their own found item image
            if (Objects.equals(foundItem.getUserId(), userId)) {
                return;
            }

            // Eligible matched claimant can view the found item image
            if (matchingService.isUserMatchedToFoundItem(userId, foundItem.getId())) {
                return;
            }

            // Other participant can access after acceptance or completion
            List<ItemRequest> requests =
                    itemRequestRepository.findByFoundItemId(
                            foundItem.getId()
                    );

            for (ItemRequest request : requests) {

                if ((request.getStatus() == RequestStatus.ACCEPTED
                        || request.getStatus() == RequestStatus.COMPLETED)
                        && isParticipant(request, userId)) {
                    return;
                }
            }

            throw new AccessDeniedException(
                    "You are not authorized to access this Found Item image"
            );
        }

        // Check whether this image belongs to a User profile avatar
        User avatarOwner = userRepository
                .findByAvatarImageId(imageId)
                .orElse(null);

        if (avatarOwner != null) {
            if (Objects.equals(avatarOwner.getId(), userId)) {
                return;
            }
            throw new AccessDeniedException(
                    "You are not authorized to access this profile picture"
            );
        }

        // Image exists in GridFS but is not associated with a record
        throw new AccessDeniedException(
                "This image is not associated with an accessible record"
        );
    }

    // 6. Check whether a user is the claimant or finder
    private boolean isParticipant(
            ItemRequest request,
            String userId
    ) {

        return Objects.equals(request.getClaimantId(), userId)
                || Objects.equals(request.getFinderId(), userId);
    }

    // 7. Delete an image
    public void deleteImage(String imageId) {

        if (imageId != null && !imageId.isBlank()) {

            if (!ObjectId.isValid(imageId)) {
                throw new IllegalArgumentException(
                        "Invalid image ID"
                );
            }

            gridFsTemplate.delete(
                    org.springframework.data.mongodb.core.query.Query.query(
                            org.springframework.data.mongodb.core.query.Criteria
                                    .where("_id")
                                    .is(new ObjectId(imageId))
                    )
            );
        }
    }
}
