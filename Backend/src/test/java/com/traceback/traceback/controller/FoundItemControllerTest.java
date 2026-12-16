package com.traceback.traceback.controller;

import com.traceback.traceback.dto.LostReportResponse;
import com.traceback.traceback.exception.GlobalExceptionHandler;
import com.traceback.traceback.model.Counter;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.security.CustomUserDetailsService;
import com.traceback.traceback.security.JwtService;
import com.traceback.traceback.service.FoundItemService;
import com.traceback.traceback.service.ImageService;
import com.traceback.traceback.service.LostReportService;
import com.traceback.traceback.service.MatchingService;
import com.traceback.traceback.service.PointsService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {FoundItemController.class, LostReportController.class})
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, FoundItemService.class})
class FoundItemControllerTest {

    private static final UsernamePasswordAuthenticationToken TEST_AUTH =
            new UsernamePasswordAuthenticationToken("finder@example.com", null, List.of());

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private FoundItemRepository foundItemRepository;

    @MockitoBean
    private ItemRequestRepository itemRequestRepository;

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private MongoTemplate mongoTemplate;

    @MockitoBean
    private ImageService imageService;

    @MockitoBean
    private LostReportService lostReportService;

    @MockitoBean
    private MatchingService matchingService;

    @MockitoBean
    private PointsService pointsService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private MockMultipartFile validItemPart() {
        String json = """
                {
                  "title": "Black Wallet",
                  "description": "Leather wallet found near library",
                  "category": "ACCESSORIES",
                  "location": "LIBRARY",
                  "foundDate": "2026-12-01T10:15:00"
                }
                """;
        return new MockMultipartFile(
                "item",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(StandardCharsets.UTF_8)
        );
    }

    @Test
    void createFoundItem_withoutImagePart_returnsBadRequest() throws Exception {
        mockMvc.perform(multipart("/api/found-items")
                        .file(validItemPart())
                        .principal(TEST_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("An image is required when registering a found item"));
    }

    @Test
    void createFoundItem_withEmptyImage_returnsBadRequest() throws Exception {
        MockMultipartFile emptyImage = new MockMultipartFile(
                "image",
                "empty.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[0]
        );

        mockMvc.perform(multipart("/api/found-items")
                        .file(validItemPart())
                        .file(emptyImage)
                        .principal(TEST_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("An image is required when registering a found item"));
    }

    @Test
    void createFoundItem_withInvalidItemAndNoImage_returnsFieldValidationErrors() throws Exception {
        String invalidJson = """
                {
                  "title": "",
                  "description": "Leather wallet found near library",
                  "category": "ACCESSORIES",
                  "location": "LIBRARY",
                  "foundDate": "2026-12-01T10:15:00"
                }
                """;
        MockMultipartFile invalidItemPart = new MockMultipartFile(
                "item",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                invalidJson.getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/found-items")
                        .file(invalidItemPart)
                        .principal(TEST_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.title").value("Item title is required"));
    }

    @Test
    void createFoundItem_withoutItemPart_returnsBadRequest() throws Exception {
        MockMultipartFile validImage = new MockMultipartFile(
                "image",
                "wallet.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[]{1, 2, 3}
        );

        mockMvc.perform(multipart("/api/found-items")
                        .file(validImage)
                        .principal(TEST_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").isNotEmpty());
    }

    @Test
    void createFoundItem_withNonImageFile_returnsBadRequest() throws Exception {
        User user = new User("Finder", "finder@example.com", "encoded");
        user.setId("user-1");

        MockMultipartFile textFile = new MockMultipartFile(
                "image",
                "notes.txt",
                MediaType.TEXT_PLAIN_VALUE,
                "not an image".getBytes(StandardCharsets.UTF_8)
        );

        when(userRepository.findByEmail("finder@example.com")).thenReturn(Optional.of(user));
        when(imageService.storeImage(any())).thenThrow(new IllegalArgumentException("Only image files are allowed"));

        mockMvc.perform(multipart("/api/found-items")
                        .file(validItemPart())
                        .file(textFile)
                        .principal(TEST_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only image files are allowed"));
    }

    @Test
    void createFoundItem_withValidItemAndImage_returnsCreated() throws Exception {
        User user = new User("Finder", "finder@example.com", "encoded");
        user.setId("user-1");

        Counter counter = new Counter();
        counter.setId("foundItems");
        counter.setSequence(1L);

        MockMultipartFile validImage = new MockMultipartFile(
                "image",
                "wallet.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[]{1, 2, 3}
        );

        when(userRepository.findByEmail("finder@example.com")).thenReturn(Optional.of(user));
        when(imageService.storeImage(any())).thenReturn("img-123");
        when(mongoTemplate.findAndModify(any(Query.class), any(Update.class), any(FindAndModifyOptions.class), eq(Counter.class)))
                .thenReturn(counter);
        when(foundItemRepository.save(any(FoundItem.class))).thenAnswer(invocation -> {
            FoundItem item = invocation.getArgument(0);
            item.setId("item-1");
            return item;
        });

        mockMvc.perform(multipart("/api/found-items")
                        .file(validItemPart())
                        .file(validImage)
                        .principal(TEST_AUTH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.foundNumber").value("FOUND-0001"))
                .andExpect(jsonPath("$.imageId").value("img-123"));
    }

    @Test
    void createLostReport_withoutImage_stillReturnsCreated() throws Exception {
        String reportJson = """
                {
                  "title": "Lost Keys",
                  "description": "Silver keychain",
                  "category": "KEYS",
                  "location": "CANTEEN",
                  "lostDate": "2026-12-01T09:00:00"
                }
                """;
        MockMultipartFile reportPart = new MockMultipartFile(
                "report",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                reportJson.getBytes(StandardCharsets.UTF_8)
        );

        LostReportResponse response = new LostReportResponse(
                "rep-1",
                "LOST-0001",
                "Lost Keys",
                "Silver keychain",
                ItemCategory.KEYS,
                "Cafeteria",
                LocalDateTime.of(2026, 12, 1, 9, 0),
                null,
                "user-1",
                "Finder",
                "OPEN",
                LocalDateTime.now()
        );

        when(lostReportService.createReport(any(), eq(null), eq("finder@example.com")))
                .thenReturn(response);

        mockMvc.perform(multipart("/api/lost-reports")
                        .file(reportPart)
                        .principal(TEST_AUTH))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.complaintNumber").value("LOST-0001"));
    }

    @Test
    void createFoundItem_withOversizedTitleOrDescription_returnsValidationErrors() throws Exception {
        String longTitle = "A".repeat(121);
        String longDesc = "B".repeat(2001);
        String json = """
                {
                  "title": "%s",
                  "description": "%s",
                  "category": "ELECTRONICS",
                  "location": "LIBRARY",
                  "foundDate": "2026-12-01T10:15:00"
                }
                """.formatted(longTitle, longDesc);

        MockMultipartFile invalidPart = new MockMultipartFile(
                "item",
                "",
                MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile validImage = new MockMultipartFile(
                "image",
                "valid.png",
                MediaType.IMAGE_PNG_VALUE,
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47}
        );

        mockMvc.perform(multipart("/api/found-items")
                        .file(invalidPart)
                        .file(validImage)
                        .principal(TEST_AUTH))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.title").value("Item title must not exceed 120 characters"))
                .andExpect(jsonPath("$.validationErrors.description").value("Description must not exceed 2000 characters"));
    }
}
