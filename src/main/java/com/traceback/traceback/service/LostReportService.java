
package com.traceback.traceback.service;

import com.traceback.traceback.dto.LostReportRequest;
import com.traceback.traceback.dto.LostReportResponse;
import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.model.Counter;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.LostReportRepository;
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
public class LostReportService {

    private final LostReportRepository lostReportRepository;
    private final UserRepository userRepository;
    private final MongoTemplate mongoTemplate;
    private final ImageService imageService;

    public LostReportService(
            LostReportRepository lostReportRepository,
            UserRepository userRepository,
            MongoTemplate mongoTemplate,
            ImageService imageService
    ) {
        this.lostReportRepository = lostReportRepository;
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
                .orElseThrow();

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

        return mapToResponse(saved);
    }

    public List<LostReportResponse> getAllReports() {

        return lostReportRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public List<LostReportResponse> getMyReports(String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow();

        return lostReportRepository.findByUserId(user.getId())
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    public LostReportResponse getReportById(String id) {

        LostReport report = lostReportRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(
                        "Lost report not found"
                ));

        return mapToResponse(report);
    }

    public void deleteReport(String id, String email) {

        User user = userRepository.findByEmail(email)
                .orElseThrow();

        LostReport report = lostReportRepository.findById(id)
                .orElseThrow(() -> new ReportNotFoundException(
                        "Lost report not found"
                ));

        if (!report.getUserId().equals(user.getId())) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "You cannot delete another user's report"
            );
        }

        if (report.getImageId() != null) {
            imageService.deleteImage(report.getImageId());
        }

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
