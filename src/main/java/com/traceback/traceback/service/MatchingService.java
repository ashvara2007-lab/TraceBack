
package com.traceback.traceback.service;

import com.traceback.traceback.dto.MatchingResponse;
import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class MatchingService {

    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final UserRepository userRepository;

    public MatchingService(
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            UserRepository userRepository
    ) {
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.userRepository = userRepository;
    }

    public List<MatchingResponse> findMatches(
            String reportId,
            String email
    ) {

        // 1. Find the currently authenticated user
        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );

        // 2. Find the Lost Report
        LostReport lostReport = lostReportRepository.findById(reportId)
                .orElseThrow(() ->
                        new ReportNotFoundException("Lost report not found")
                );

        // 3. Verify that the Lost Report belongs to this user
        if (!lostReport.getUserId().equals(user.getId())) {
            throw new AccessDeniedException(
                    "You can only search matches for your own lost reports"
            );
        }

        // 4. Only OPEN Lost Reports can be matched
        if (!"OPEN".equals(lostReport.getStatus())) {
            throw new IllegalArgumentException(
                    "Matches are available only for open lost reports"
            );
        }

        // 5. Validate the lost date
        if (lostReport.getLostDate() == null) {
            throw new IllegalArgumentException(
                    "Lost report date is missing"
            );
        }

        // 6. Calculate the beginning and end of the lost date
        LocalDate lostDate = lostReport.getLostDate().toLocalDate();

        LocalDateTime startOfDay = lostDate.atStartOfDay();
        LocalDateTime startOfNextDay =
                lostDate.plusDays(1).atStartOfDay();

        // 7. Find matching Found Items
        // Same category, location and calendar date
        // Only AVAILABLE Found Items are considered
        List<FoundItem> matches =
                foundItemRepository.findMatchingItems(
                        lostReport.getCategory(),
                        lostReport.getLocation(),
                        startOfDay,
                        startOfNextDay,
                        "AVAILABLE"
                );

        // 8. Convert Found Items into MatchingResponse DTOs
        return matches.stream()
                .map(item -> new MatchingResponse(
                        item.getId(),
                        item.getFoundNumber(),
                        item.getTitle(),
                        item.getDescription(),
                        item.getCategory(),
                        item.getLocation(),
                        item.getFoundDate()
                ))
                .toList();
    }
}
