package com.traceback.traceback.service;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.UserRepository;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.gridfs.GridFsOperations;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ImageServiceValidationTest {

    private final GridFsTemplate gridFsTemplate = mock(GridFsTemplate.class);
    private final GridFsOperations gridFsOperations = mock(GridFsOperations.class);
    private final LostReportRepository lostReportRepository = mock(LostReportRepository.class);
    private final FoundItemRepository foundItemRepository = mock(FoundItemRepository.class);
    private final ItemRequestRepository itemRequestRepository = mock(ItemRequestRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final MatchingService matchingService = mock(MatchingService.class);

    private final ImageService imageService = new ImageService(
            gridFsTemplate,
            gridFsOperations,
            lostReportRepository,
            foundItemRepository,
            itemRequestRepository,
            userRepository,
            matchingService
    );

    @Test
    void rejectsSvgAndSpoofedImageSignatureAndOversizedUpload() {
        MockMultipartFile svgFile = new MockMultipartFile(
                "image",
                "xss.svg",
                "image/svg+xml",
                "<svg onload=alert(1)></svg>".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> imageService.storeImage(svgFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Only image files are allowed");

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "image",
                "payload.png",
                "image/png",
                "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> imageService.storeImage(spoofedPng))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supported image format");

        byte[] oversized = new byte[5 * 1024 * 1024 + 10];
        oversized[0] = (byte) 0x89;
        oversized[1] = 0x50;
        oversized[2] = 0x4E;
        oversized[3] = 0x47;
        MockMultipartFile bigFile = new MockMultipartFile("image", "big.png", "image/png", oversized);
        assertThatThrownBy(() -> imageService.storeImage(bigFile))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("maximum allowed size limit");
    }

    @Test
    void acceptsValidPngAndJpegMagicBytes() {
        ObjectId storedId = new ObjectId();
        when(gridFsTemplate.store(any(), anyString(), anyString())).thenReturn(storedId);

        MockMultipartFile png = new MockMultipartFile(
                "image",
                "valid.png",
                "image/png",
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}
        );
        MockMultipartFile jpg = new MockMultipartFile(
                "image",
                "valid.jpg",
                "image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}
        );

        assertThat(imageService.storeImage(png)).isEqualTo(storedId.toString());
        assertThat(imageService.storeImage(jpg)).isEqualTo(storedId.toString());
    }
}
