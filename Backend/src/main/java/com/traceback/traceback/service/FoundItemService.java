
package com.traceback.traceback.service;

import com.traceback.traceback.dto.FoundItemRequest;
import com.traceback.traceback.dto.FoundItemResponse;

import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.exception.ResourceConflictException;

import com.traceback.traceback.model.Counter;
import com.traceback.traceback.model.FoundItem;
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
import java.util.List;
import java.util.Locale;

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

        return mapToResponse(saved);
    }

    public List<FoundItemResponse> getAllFoundItems() {

        return foundItemRepository.findAll()
                .stream()
                .filter(item -> !item.isArchived() && !"RETURNED".equals(item.getStatus()))
                .map(this::mapToResponse)
                .toList();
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

        return foundItemRepository.findAll()
                .stream()
                .filter(item -> !item.isArchived() && !"RETURNED".equals(item.getStatus()))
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
                .map(this::mapToResponse)
                .toList();
    }

    public List<FoundItemResponse> getMyFoundItems(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        return foundItemRepository.findByUserId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public FoundItemResponse getFoundItemById(String id) {

        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException(
                                "Found item not found"
                        )
                );

        return mapToResponse(item);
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

        if (!item.getUserId().equals(user.getId())) {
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

    private FoundItemResponse mapToResponse(FoundItem item) {

        FoundItemResponse response = new FoundItemResponse(
                item.getId(),
                item.getFoundNumber(),
                item.getTitle(),
                item.getDescription(),
                item.getCategory(),
                item.getLocation(),
                item.getFoundDate(),
                item.getImageId(),
                item.getUserId(),
                item.getUserName(),
                item.getStatus(),
                item.getCreatedAt()
        );
        response.setBrand(item.getBrand());
        response.setDistinguishingFeatures(item.getDistinguishingFeatures());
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
