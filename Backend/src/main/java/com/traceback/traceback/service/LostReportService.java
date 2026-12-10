
package com.traceback.traceback.service;

import com.traceback.traceback.dto.LostReportRequest;
import com.traceback.traceback.dto.LostReportResponse;

import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.exception.ResourceConflictException;

import com.traceback.traceback.model.Counter;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class LostReportService {

    private final LostReportRepository lostReportRepository;
    private final UserRepository userRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final MongoTemplate mongoTemplate;
    private final ImageService imageService;
    private final MatchingService matchingService;

    public LostReportService(
            LostReportRepository lostReportRepository,
            UserRepository userRepository,
            ItemRequestRepository itemRequestRepository,
            MongoTemplate mongoTemplate,
            ImageService imageService,
            MatchingService matchingService
    ) {
        this.lostReportRepository = lostReportRepository;
        this.userRepository = userRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.mongoTemplate = mongoTemplate;
        this.imageService = imageService;
        this.matchingService = matchingService;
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
                    "Unable to generate Lost Report number"
            );
        }

        return counter.getSequence();
    }

    private String generateComplaintNumber() {
        long sequence = generateSequence("lostReports");
        return String.format("LOST-%04d", sequence);
    }

    public LostReportResponse createReport(
            LostReportRequest request,
            MultipartFile image,
            String email
    ) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        String imageId = null;

        if (image != null && !image.isEmpty()) {
            imageId = imageService.storeImage(image);
        }

        LocalDateTime now = LocalDateTime.now();

        LostReport report = new LostReport();

        report.setComplaintNumber(generateComplaintNumber());
        report.setTitle(request.getTitle().trim());
        report.setDescription(request.getDescription().trim());
        report.setCategory(request.getCategory());
        report.setLocation(request.getLocation().name());
        report.setLostDate(request.getLostDate());
        report.setImageId(imageId);
        report.setUserId(user.getId());
        report.setUserName(user.getName());
        report.setStatus("OPEN");
        report.setCreatedAt(now);
        report.setUpdatedAt(now);

        LostReport saved = lostReportRepository.save(report);

        matchingService.syncMatchesForLostReport(saved);

        return mapToResponse(saved);
    }

    public List<LostReportResponse> getAllReports() {

        return lostReportRepository.findAll()
                .stream()
                .filter(report -> !report.isArchived() && !"CLOSED".equals(report.getStatus()))
                .map(this::mapToResponse)
                .toList();
    }

    public List<LostReportResponse> getMyReports(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        return lostReportRepository.findByUserId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public LostReportResponse getReportById(String id) {

        LostReport report = lostReportRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException(
                                "Lost report not found"
                        )
                );

        return mapToResponse(report);
    }

    public void deleteReport(String id, String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        LostReport report = lostReportRepository.findById(id)
                .orElseThrow(() ->
                        new ReportNotFoundException(
                                "Lost report not found"
                        )
                );

        if (!report.getUserId().equals(user.getId())) {
            throw new AccessDeniedException(
                    "You cannot delete another user's report"
            );
        }

        if (itemRequestRepository.existsByLostReportId(report.getId())) {
            throw new ResourceConflictException(
                    "This Lost Report cannot be deleted because claim requests are associated with it"
            );
        }

        if (report.getImageId() != null) {
            imageService.deleteImage(report.getImageId());
        }

        matchingService.removeMatchesForLostReport(report.getId());
        lostReportRepository.delete(report);
    }

    private LostReportResponse mapToResponse(LostReport report) {

        return new LostReportResponse(
                report.getId(),
                report.getComplaintNumber(),
                report.getTitle(),
                report.getDescription(),
                report.getCategory(),
                report.getLocation(),
                report.getLostDate(),
                report.getImageId(),
                report.getUserId(),
                report.getUserName(),
                report.getStatus(),
                report.getCreatedAt()
        );
    }
}
