package com.traceback.traceback.service;

import com.traceback.traceback.dto.ChangePasswordRequest;
import com.traceback.traceback.dto.ContactDetailsResponse;
import com.traceback.traceback.dto.DeleteAccountRequest;
import com.traceback.traceback.dto.PhoneNumberRequest;
import com.traceback.traceback.dto.PreferencesRequest;
import com.traceback.traceback.dto.UpdateProfileRequest;
import com.traceback.traceback.dto.UserProfileResponse;

import com.traceback.traceback.exception.ReportNotFoundException;
import com.traceback.traceback.exception.ResourceConflictException;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.security.JwtService;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class UserProfileService {

    private final UserRepository userRepository;
    private final ItemRequestRepository itemRequestRepository;
    private final LostReportRepository lostReportRepository;
    private final FoundItemRepository foundItemRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final ImageService imageService;
    private final MatchingService matchingService;
    private final PointsService pointsService;
    private final JwtService jwtService;
    private final List<String> departmentOptions;
    private final List<String> academicYearOptions;

    public UserProfileService(
            UserRepository userRepository,
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            NotificationRepository notificationRepository,
            PasswordEncoder passwordEncoder,
            ImageService imageService,
            MatchingService matchingService,
            PointsService pointsService,
            String departments,
            String academicYears
    ) {
        this(
                userRepository, itemRequestRepository, lostReportRepository, foundItemRepository,
                notificationRepository, passwordEncoder, imageService, matchingService, pointsService,
                null, departments, academicYears
        );
    }

    @Autowired
    public UserProfileService(
            UserRepository userRepository,
            ItemRequestRepository itemRequestRepository,
            LostReportRepository lostReportRepository,
            FoundItemRepository foundItemRepository,
            NotificationRepository notificationRepository,
            PasswordEncoder passwordEncoder,
            ImageService imageService,
            MatchingService matchingService,
            PointsService pointsService,
            ObjectProvider<JwtService> jwtServiceProvider,
            @Value("${app.profile.departments:Computer Science and Engineering,Information Technology,Electronics and Communication Engineering,Mechanical Engineering,Other}") String departments,
            @Value("${app.profile.academic-years:First Year,Second Year,Third Year,Fourth Year}") String academicYears
    ) {
        this.userRepository = userRepository;
        this.itemRequestRepository = itemRequestRepository;
        this.lostReportRepository = lostReportRepository;
        this.foundItemRepository = foundItemRepository;
        this.notificationRepository = notificationRepository;
        this.passwordEncoder = passwordEncoder;
        this.imageService = imageService;
        this.matchingService = matchingService;
        this.pointsService = pointsService;
        this.jwtService = jwtServiceProvider != null ? jwtServiceProvider.getIfAvailable() : null;
        this.departmentOptions = parseOptions(departments);
        this.academicYearOptions = parseOptions(academicYears);
    }

    // 1. Get the authenticated user's profile
    public UserProfileResponse getMyProfile(String email) {
        User user = getUser(email);
        return mapToProfileResponse(user);
    }

    // 2. Update the authenticated user's profile
    public UserProfileResponse updateProfile(
            UpdateProfileRequest request,
            String email
    ) {
        User user = getUser(email);

        String trimmedName = request.getName().trim();
        String phoneNumber = cleanOptional(request.getPhoneNumber());

        if (phoneNumber != null
                && userRepository.existsByPhoneNumberAndIdNot(phoneNumber, user.getId())) {
            throw new ResourceConflictException(
                    "Mobile number is already registered to another account"
            );
        }

        user.setName(trimmedName);
        user.setPhoneNumber(phoneNumber);
        user.setDepartment(cleanOptional(request.getDepartment()));
        user.setAcademicYear(cleanOptional(request.getAcademicYear()));
        user.setStudentId(cleanOptional(request.getStudentId()));
        user.setUpdatedAt(LocalDateTime.now());

        User savedUser;
        try {
            savedUser = userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw new ResourceConflictException(
                    "Mobile number is already registered to another account"
            );
        }
        return mapToProfileResponse(savedUser);
    }

    // 3. Add or update the authenticated user's phone number
    public UserProfileResponse updatePhoneNumber(
            PhoneNumberRequest request,
            String email
    ) {
        User user = getUser(email);
        String phoneNumber = request.getPhoneNumber().trim();

        if (userRepository.existsByPhoneNumberAndIdNot(phoneNumber, user.getId())) {
            throw new ResourceConflictException(
                    "Mobile number is already registered to another account"
            );
        }

        user.setPhoneNumber(phoneNumber);
        user.setUpdatedAt(LocalDateTime.now());

        User savedUser;
        try {
            savedUser = userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw new ResourceConflictException(
                    "Mobile number is already registered to another account"
            );
        }
        return mapToProfileResponse(savedUser);
    }

    // 4. Upload or replace profile picture
    public UserProfileResponse updateAvatar(MultipartFile image, String email) {
        User user = getUser(email);
        String newImageId = imageService.storeImage(image);
        String oldImageId = user.getAvatarImageId();

        user.setAvatarImageId(newImageId);
        user.setUpdatedAt(LocalDateTime.now());
        User saved = userRepository.save(user);

        if (oldImageId != null && !oldImageId.isBlank() && !oldImageId.equals(newImageId)) {
            imageService.deleteImage(oldImageId);
        }

        return mapToProfileResponse(saved);
    }

    // 5. Remove profile picture
    public UserProfileResponse removeAvatar(String email) {
        User user = getUser(email);
        String oldImageId = user.getAvatarImageId();

        user.setAvatarImageId(null);
        user.setUpdatedAt(LocalDateTime.now());
        User saved = userRepository.save(user);

        if (oldImageId != null && !oldImageId.isBlank()) {
            imageService.deleteImage(oldImageId);
        }

        return mapToProfileResponse(saved);
    }

    // 6. Update notification preferences
    public UserProfileResponse updatePreferences(PreferencesRequest request, String email) {
        User user = getUser(email);
        user.setMatchNotificationsEnabled(request.isMatchNotificationsEnabled());
        user.setRequestNotificationsEnabled(request.isRequestNotificationsEnabled());
        user.setUpdatedAt(LocalDateTime.now());

        return mapToProfileResponse(userRepository.save(user));
    }

    // 7. Change the authenticated user's password and invalidate prior JWTs via tokenVersion increment
    public void changePassword(
            ChangePasswordRequest request,
            String email
    ) {
        changePasswordAndIssueToken(request, email);
    }

    public String changePasswordAndIssueToken(
            ChangePasswordRequest request,
            String email
    ) {
        User user = getUser(email);

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            throw new IllegalArgumentException(
                    "This account uses Google Sign-In and does not have a local password."
            );
        }

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }

        if (!Objects.equals(request.getNewPassword(), request.getConfirmPassword())) {
            throw new IllegalArgumentException("New password and confirmation do not match");
        }

        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must be different from current password");
        }

        long nextVersion = user.getTokenVersion() + 1L;
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setTokenVersion(nextVersion);
        user.setUpdatedAt(LocalDateTime.now());
        userRepository.save(user);

        return jwtService != null ? jwtService.generateToken(user.getEmail(), nextVersion) : null;
    }

    // 8. Permanently delete the authenticated user's account while preserving unrelated/completed records
    public void deleteAccount(DeleteAccountRequest request, String email) {
        User user = getUser(email);

        if (user.getPassword() == null || user.getPassword().isBlank()) {
            if (request.getPassword() == null || !user.getEmail().equalsIgnoreCase(request.getPassword().trim())) {
                throw new IllegalArgumentException("Please enter your account email address to confirm account deletion");
            }
        } else if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Password confirmation is incorrect");
        }

        String userId = user.getId();
        LocalDateTime now = LocalDateTime.now();

        // Collect all requests involving this user
        Map<String, ItemRequest> requestsMap = new LinkedHashMap<>();
        for (ItemRequest r : itemRequestRepository.findByClaimantId(userId)) {
            requestsMap.put(r.getId(), r);
        }
        for (ItemRequest r : itemRequestRepository.findByFinderId(userId)) {
            requestsMap.put(r.getId(), r);
        }

        for (ItemRequest req : requestsMap.values()) {
            if (req.getStatus() == RequestStatus.COMPLETED) {
                if (Objects.equals(req.getClaimantId(), userId)) {
                    req.setClaimantId(null);
                    req.setClaimantName("Deleted User");
                }
                if (Objects.equals(req.getFinderId(), userId)) {
                    req.setFinderId(null);
                    req.setFinderName("Deleted User");
                }
                req.setUpdatedAt(now);
                itemRequestRepository.save(req);
            } else {
                if (req.getStatus() == RequestStatus.ACCEPTED) {
                    if (!Objects.equals(req.getFinderId(), userId)) {
                        foundItemRepository.findById(req.getFoundItemId()).ifPresent(item -> {
                            if ("CLAIMED".equals(item.getStatus())) {
                                item.setStatus("AVAILABLE");
                                item.setUpdatedAt(now);
                                foundItemRepository.save(item);
                            }
                        });
                    }
                    if (!Objects.equals(req.getClaimantId(), userId)) {
                        lostReportRepository.findById(req.getLostReportId()).ifPresent(report -> {
                            if ("MATCHED".equals(report.getStatus())) {
                                report.setStatus("OPEN");
                                report.setUpdatedAt(now);
                                lostReportRepository.save(report);
                            }
                        });
                    }
                }
                itemRequestRepository.delete(req);
            }
        }

        // Handle LostReports owned by user
        for (LostReport report : lostReportRepository.findByUserId(userId)) {
            matchingService.removeMatchesForLostReport(report.getId());
            if ("CLOSED".equals(report.getStatus()) || report.isArchived()) {
                report.setUserId(null);
                report.setUserName("Deleted User");
                report.setUpdatedAt(now);
                lostReportRepository.save(report);
            } else {
                if (report.getImageId() != null) {
                    imageService.deleteImage(report.getImageId());
                }
                lostReportRepository.delete(report);
            }
        }

        // Handle FoundItems owned by user
        for (FoundItem item : foundItemRepository.findByUserId(userId)) {
            matchingService.removeMatchesForFoundItem(item.getId());
            if ("RETURNED".equals(item.getStatus()) || item.isArchived()) {
                item.setUserId(null);
                item.setUserName("Deleted User");
                item.setUpdatedAt(now);
                foundItemRepository.save(item);
            } else {
                if (item.getImageId() != null) {
                    imageService.deleteImage(item.getImageId());
                }
                foundItemRepository.delete(item);
            }
        }

        if (user.getAvatarImageId() != null && !user.getAvatarImageId().isBlank()) {
            imageService.deleteImage(user.getAvatarImageId());
        }

        notificationRepository.deleteByRecipientId(userId);
        pointsService.deleteUserPoints(userId);
        userRepository.delete(user);
    }

    // 9. Get the other participant's contact details (only after acceptance)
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

        if (itemRequest.getStatus() != RequestStatus.ACCEPTED) {
            throw new AccessDeniedException(
                    "Contact details are available only after the request is accepted"
            );
        }

        String otherUserId = isClaimant
                ? itemRequest.getFinderId()
                : itemRequest.getClaimantId();

        if (otherUserId == null || otherUserId.isBlank()) {
            throw new ReportNotFoundException("Contact user is no longer available");
        }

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

    private String cleanOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private List<String> parseOptions(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found")
                );
    }

    private UserProfileResponse mapToProfileResponse(User user) {
        UserProfileResponse response = new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getDepartment(),
                user.getAcademicYear(),
                user.getStudentId(),
                user.getAvatarImageId(),
                user.getTotalPoints(),
                user.isMatchNotificationsEnabled(),
                user.isRequestNotificationsEnabled(),
                user.getCreatedAt(),
                departmentOptions,
                academicYearOptions
        );
        response.setAuthProvider(user.getAuthProvider() != null ? user.getAuthProvider() : "LOCAL");
        response.setHasPassword(user.getPassword() != null && !user.getPassword().isBlank());
        return response;
    }
}
