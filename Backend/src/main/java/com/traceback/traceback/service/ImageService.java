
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

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.data.mongodb.gridfs.GridFsOperations;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
public class ImageService {

    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "image/gif"
    );

    private final GridFsTemplate gridFsTemplate;
    private final GridFsOperations gridFsOperations;

    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final UserRepository userRepository;
    private final MatchingService matchingService;

    @Value("${app.upload.max-image-bytes:5242880}")
    private long maxImageBytes = 5L * 1024L * 1024L;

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

    // 1. Store an uploaded image with size, MIME, and magic-byte validation
    public String storeImage(MultipartFile file) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Image file is required"
            );
        }

        if (file.getSize() > maxImageBytes) {
            throw new IllegalArgumentException(
                    "Image file exceeds the maximum allowed size limit"
            );
        }

        String rawContentType = file.getContentType();
        String contentType = rawContentType == null
                ? ""
                : rawContentType.toLowerCase(Locale.ROOT).split(";")[0].trim();

        if (!contentType.startsWith("image/") || !ALLOWED_IMAGE_TYPES.contains(contentType)) {
            throw new IllegalArgumentException(
                    "Only image files are allowed"
            );
        }

        try {
            byte[] bytes = file.getBytes();
            if (!hasValidImageSignature(bytes, contentType)) {
                throw new IllegalArgumentException(
                        "Uploaded file content does not match a supported image format"
                );
            }

            String originalName = file.getOriginalFilename();
            String safeFilename = (originalName == null || originalName.isBlank())
                    ? "upload.img"
                    : StringUtils.cleanPath(originalName);

            return gridFsTemplate.store(
                    new ByteArrayInputStream(bytes),
                    safeFilename,
                    contentType
            ).toString();

        } catch (IOException exception) {

            throw new RuntimeException(
                    "Unable to store image",
                    exception
            );
        }
    }

    private boolean hasValidImageSignature(byte[] bytes, String contentType) {
        if (bytes == null || bytes.length < 4) {
            return false;
        }
        return switch (contentType) {
            case "image/png" -> bytes[0] == (byte) 0x89 && bytes[1] == 0x50
                    && bytes[2] == 0x4E && bytes[3] == 0x47;
            case "image/jpeg", "image/jpg" -> (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
            case "image/gif" -> bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8';
            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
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
