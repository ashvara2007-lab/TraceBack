package com.traceback.traceback.service;

import com.traceback.traceback.dto.FoundItemRequest;
import com.traceback.traceback.dto.FoundItemResponse;
import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.model.Counter;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class FoundItemService {

    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;
    private final ImageService imageService;

    public FoundItemService(
            FoundItemRepository foundItemRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            ImageService imageService
    ) {
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
        this.mongoTemplate = mongoTemplate;
        this.imageService = imageService;
    }

    private long generateSequence(String counterId) {

        Counter counter = mongoTemplate.findAndModify(
                Query.query(Criteria.where("_id").is(counterId)),
                new Update().inc("sequence", 1),
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                Counter.class
        );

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
                .orElseThrow();

        String imageId = imageService.storeImage(image);

        LocalDateTime now = LocalDateTime.now();

        FoundItem item = new FoundItem();

        item.setFoundNumber(generateFoundNumber());
        item.setTitle(request.getTitle().trim());
        item.setDescription(request.getDescription().trim());
        item.setCategory(request.getCategory());
        item.setLocation(request.getLocation().trim());
        item.setFoundDate(request.getFoundDate());
        item.setImageId(imageId);
        item.setUserId(user.getId());
        item.setUserName(user.getName());
        item.setStatus("AVAILABLE");
        item.setCreatedAt(now);
        item.setUpdatedAt(now);

        FoundItem saved = foundItemRepository.save(item);

        return mapToResponse(saved);
    }

    public List<FoundItemResponse> getAllFoundItems() {

        return foundItemRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public List<FoundItemResponse> getMyFoundItems(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow();

        return foundItemRepository.findByUserId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public FoundItemResponse getFoundItemById(String id) {

        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(
                        "Found item not found"
                ));

        return mapToResponse(item);
    }

    public void deleteFoundItem(String id, String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow();

        FoundItem item = foundItemRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(
                        "Found item not found"
                ));

        if (!item.getUserId().equals(user.getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You cannot delete another user's found item"
            );
        }

        imageService.deleteImage(item.getImageId());

        foundItemRepository.delete(item);
    }

    private FoundItemResponse mapToResponse(FoundItem item) {

        return new FoundItemResponse(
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
    }
}