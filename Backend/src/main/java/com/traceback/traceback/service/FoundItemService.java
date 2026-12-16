
package com.traceback.traceback.service;

import com.traceback.traceback.dto.FoundItemRequest;
import com.traceback.traceback.dto.FoundItemResponse;

import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.exception.ResourceConflictException;

import com.traceback.traceback.model.Counter;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
public class FoundItemService {

    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final MongoTemplate mongoTemplate;
    private final ImageService imageService;
    private final MatchingService matchingService;
    private final PointsService pointsService;

    public FoundItemService(
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            ItemRequestRepository itemRequestRepository,
            MongoTemplate mongoTemplate,
            ImageService imageService,
            MatchingService matchingService,
            PointsService pointsService
    ) {
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.mongoTemplate = mongoTemplate;
        this.imageService = imageService;
        this.matchingService = matchingService;
        this.pointsService = pointsService;
    }

    private long generateSequence(String counterId) {

        Counter counter = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(counterId)),
                new Update().inc("sequence", 1),
                FindAndModifyOptions.options()
                        .upsert(true)
                        .returnNew(true),
                Counter.class
        );

        if (counter == null) {
            throw new IllegalStateException(
                    "Unable to generate Found Item number"
            );
        }

        return counter.getSequence();
    }

    private String generateFoundNumber() {
        long sequence = generateSequence("foundItems");
        return String.format("FOUND-%04d", sequence);
    }

    public FoundItemResponse createFoundItem(
            FoundItemRequest request,
            MultipartFile image,
            String email
    ) {

        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException(
                    "An image is required when registering a found item"
            );
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        String imageId = imageService.storeImage(image);

        LocalDateTime now = LocalDateTime.now();

        FoundItem item = new FoundItem();

        item.setFoundNumber(generateFoundNumber());
        item.setTitle(request.getTitle().trim());
        item.setDescription(request.getDescription().trim());
        item.setBrand(trimToNull(request.getBrand()));
        item.setDistinguishingFeatures(trimToNull(request.getDistinguishingFeatures()));
        item.setCategory(request.getCategory());
        item.setLocation(request.getLocation().name());
        item.setFoundDate(request.getFoundDate());
        item.setImageId(imageId);
        item.setUserId(user.getId());
        item.setUserName(user.getName());
        item.setStatus("AVAILABLE");
        item.setCreatedAt(now);
        item.setUpdatedAt(now);

        FoundItem saved = foundItemRepository.save(item);

        pointsService.awardFoundItemReported(user, saved);
        matchingService.syncMatchesForFoundItem(saved);

        return mapToResponse(saved, user.getId());
    }

    public List<FoundItemResponse> getAllFoundItems() {
        return getAllFoundItems(null, null, null);
    }

    public List<FoundItemResponse> getAllFoundItems(String viewerEmail) {
        return getAllFoundItems(viewerEmail, null, null);
    }

    public List<FoundItemResponse> getAllFoundItems(String viewerEmail, Integer page, Integer size) {
        String viewerId = resolveUserId(viewerEmail);
        Set<String> authorizedIds = computeAuthorizedFoundImageIds(viewerId);
        List<FoundItemResponse> results = foundItemRepository.findAllActiveItems()
                .stream()
                .sorted(Comparator.comparing(FoundItem::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(item -> mapToResponse(item, viewerId, authorizedIds))
                .toList();
        return paginate(results, page, size);
    }

    public List<FoundItemResponse> searchFoundItems(
            String q,
            String category,
            String location,
            String brand,
            String status,
            LocalDate fromDate,
            LocalDate toDate,
            String sort
    ) {
        return searchFoundItems(q, category, location, brand, status, fromDate, toDate, sort, null, null, null);
    }

    public List<FoundItemResponse> searchFoundItems(
            String q,
            String category,
            String location,
            String brand,
            String status,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            String viewerEmail
    ) {
        return searchFoundItems(q, category, location, brand, status, fromDate, toDate, sort, viewerEmail, null, null);
    }

    public List<FoundItemResponse> searchFoundItems(
            String q,
            String category,
            String location,
            String brand,
            String status,
            LocalDate fromDate,
            LocalDate toDate,
            String sort,
            String viewerEmail,
            Integer page,
            Integer size
    ) {
        String viewerId = resolveUserId(viewerEmail);
        Set<String> authorizedIds = computeAuthorizedFoundImageIds(viewerId);
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String brandFilter = brand == null ? "" : brand.trim().toLowerCase(Locale.ROOT);
        String locationFilter = location == null ? "" : location.trim().toUpperCase(Locale.ROOT);
        String statusFilter = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        com.traceback.traceback.model.ItemCategory categoryFilter =
                (category == null || category.isBlank()) ? null : com.traceback.traceback.model.ItemCategory.fromValue(category);

        Comparator<FoundItem> comparator = switch (sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT)) {
            case "oldest" -> Comparator.comparing(FoundItem::getFoundDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case "title" -> Comparator.comparing(FoundItem::getTitle, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            default -> Comparator.comparing(FoundItem::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
        };

        List<FoundItemResponse> results = foundItemRepository.findAllActiveItems()
                .stream()
                .filter(item -> categoryFilter == null || item.getCategory() == categoryFilter)
                .filter(item -> locationFilter.isEmpty() || (item.getLocation() != null && item.getLocation().equalsIgnoreCase(locationFilter)))
                .filter(item -> statusFilter.isEmpty() || (item.getStatus() != null && item.getStatus().equalsIgnoreCase(statusFilter)))
                .filter(item -> brandFilter.isEmpty() || (item.getBrand() != null && item.getBrand().toLowerCase(Locale.ROOT).contains(brandFilter)))
                .filter(item -> fromDate == null || (item.getFoundDate() != null && !item.getFoundDate().toLocalDate().isBefore(fromDate)))
                .filter(item -> toDate == null || (item.getFoundDate() != null && !item.getFoundDate().toLocalDate().isAfter(toDate)))
                .filter(item -> {
                    if (query.isEmpty()) {
                        return true;
                    }
                    String haystack = String.join(" ",
                            safe(item.getFoundNumber()),
                            safe(item.getTitle()),
                            safe(item.getDescription()),
                            safe(item.getBrand()),
                            safe(item.getDistinguishingFeatures()),
                            item.getCategory() != null ? item.getCategory().name() + " " + item.getCategory().getDisplayName() : "",
                            safe(item.getLocation()),
                            safe(item.getStatus())
                    ).toLowerCase(Locale.ROOT);
                    return haystack.contains(query);
                })
                .sorted(comparator)
                .map(item -> mapToResponse(item, viewerId, authorizedIds))
                .toList();
        return paginate(results, page, size);
    }

    public List<FoundItemResponse> getMyFoundItems(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        return foundItemRepository.findByUserId(user.getId())
                .stream()
                .map(item -> mapToResponse(item, user.getId()))
                .toList();
    }

    public FoundItemResponse getFoundItemById(String id, String viewerEmail) {

        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException(
                                "Found item not found"
                        )
                );

        String viewerId = resolveUserId(viewerEmail);
        if ((item.isArchived() || "RETURNED".equals(item.getStatus()))
                && !isAcceptedOrCompletedParticipant(item, viewerId)) {
            throw new AccessDeniedException(
                    "You are not authorized to view this archived found item"
            );
        }

        return mapToResponse(item, viewerId);
    }

    public void deleteFoundItem(String id, String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException(
                                "Found item not found"
                        )
                );

        if (!Objects.equals(item.getUserId(), user.getId())) {
            throw new AccessDeniedException(
                    "You cannot delete another user's found item"
            );
        }

        if (itemRequestRepository.existsByFoundItemId(item.getId())) {
            throw new ResourceConflictException(
                    "This Found Item cannot be deleted because claim requests are associated with it"
            );
        }

        imageService.deleteImage(item.getImageId());

        matchingService.removeMatchesForFoundItem(item.getId());
        foundItemRepository.delete(item);
    }

    private String resolveUserId(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElse(null);
    }

    private boolean isAcceptedOrCompletedParticipant(FoundItem item, String viewerId) {
        if (viewerId == null) {
            return false;
        }
        if (Objects.equals(item.getUserId(), viewerId)) {
            return true;
        }
        List<ItemRequest> requests = itemRequestRepository.findByFoundItemId(item.getId());
        for (ItemRequest req : requests) {
            if ((req.getStatus() == RequestStatus.ACCEPTED || req.getStatus() == RequestStatus.COMPLETED)
                    && (Objects.equals(req.getClaimantId(), viewerId)
                    || Objects.equals(req.getFinderId(), viewerId))) {
                return true;
            }
        }
        return false;
    }

    private boolean canViewerAccessFoundImage(FoundItem item, String viewerId) {
        if (item.getImageId() == null || viewerId == null) {
            return false;
        }
        if (isAcceptedOrCompletedParticipant(item, viewerId)) {
            return true;
        }
        return matchingService.isUserMatchedToFoundItem(viewerId, item.getId());
    }

    private Set<String> computeAuthorizedFoundImageIds(String viewerId) {
        if (viewerId == null) {
            return Set.of();
        }
        Set<String> ids = new HashSet<>(matchingService.getAuthorizedMatchedFoundItemIds(viewerId));
        for (ItemRequest req : itemRequestRepository.findByClaimantId(viewerId)) {
            if ((req.getStatus() == RequestStatus.ACCEPTED || req.getStatus() == RequestStatus.COMPLETED)
                    && req.getFoundItemId() != null) {
                ids.add(req.getFoundItemId());
            }
        }
        for (ItemRequest req : itemRequestRepository.findByFinderId(viewerId)) {
            if ((req.getStatus() == RequestStatus.ACCEPTED || req.getStatus() == RequestStatus.COMPLETED)
                    && req.getFoundItemId() != null) {
                ids.add(req.getFoundItemId());
            }
        }
        return ids;
    }

    private <T> List<T> paginate(List<T> items, Integer page, Integer size) {
        if (page == null && size == null) {
            return items;
        }
        int safePage = Math.max(0, page != null ? page : 0);
        int safeSize = Math.min(100, Math.max(1, size != null ? size : 24));
        int fromIndex = safePage * safeSize;
        if (fromIndex >= items.size()) {
            return List.of();
        }
        int toIndex = Math.min(items.size(), fromIndex + safeSize);
        return items.subList(fromIndex, toIndex);
    }

    private FoundItemResponse mapToResponse(FoundItem item, String viewerId) {
        String visibleImageId = canViewerAccessFoundImage(item, viewerId) ? item.getImageId() : null;
        return buildResponse(item, viewerId, visibleImageId);
    }

    private FoundItemResponse mapToResponse(FoundItem item, String viewerId, Set<String> precomputedAuthorizedIds) {
        boolean canView = item.getImageId() != null && viewerId != null
                && (Objects.equals(item.getUserId(), viewerId) || precomputedAuthorizedIds.contains(item.getId()));
        return buildResponse(item, viewerId, canView ? item.getImageId() : null);
    }

    private FoundItemResponse buildResponse(FoundItem item, String viewerId, String visibleImageId) {
        boolean isOwner = viewerId != null && Objects.equals(item.getUserId(), viewerId);
        FoundItemResponse response = new FoundItemResponse(
                item.getId(),
                item.getFoundNumber(),
                item.getTitle(),
                item.getDescription(),
                item.getCategory(),
                item.getLocation(),
                item.getFoundDate(),
                visibleImageId,
                item.getUserId(),
                item.getUserName(),
                item.getStatus(),
                item.getCreatedAt()
        );
        if (isOwner) {
            response.setBrand(item.getBrand());
            response.setDistinguishingFeatures(item.getDistinguishingFeatures());
        }
        return response;
    }

    private String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
