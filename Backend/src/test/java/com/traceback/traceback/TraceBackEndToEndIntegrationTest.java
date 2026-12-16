package com.traceback.traceback;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.Notification;
import com.traceback.traceback.model.OwnershipVerificationStatus;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;

import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TraceBackEndToEndIntegrationTest extends IsolatedMongoTestSupport {

    private static final byte[] SAMPLE_PNG = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    };

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LostReportRepository lostReportRepository;

    @Autowired
    private FoundItemRepository foundItemRepository;

    @Autowired
    private ItemRequestRepository itemRequestRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private GridFsTemplate gridFsTemplate;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        assertIsolatedTestDatabase(mongoTemplate);
        notificationRepository.deleteAll();
        itemRequestRepository.deleteAll();
        lostReportRepository.deleteAll();
        foundItemRepository.deleteAll();
        userRepository.deleteAll();
        gridFsTemplate.delete(new Query());
        mongoTemplate.dropCollection("counters");
    }

    private JsonNode registerUser(String name, String email, String password) throws Exception {
        String body = """
                {
                  "name": "%s",
                  "email": "%s",
                  "password": "%s"
                }
                """.formatted(name, email, password);

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private MockMultipartFile jsonPart(String partName, String json) {
        return new MockMultipartFile(
                partName,
                "",
                MediaType.APPLICATION_JSON_VALUE,
                json.getBytes(StandardCharsets.UTF_8)
        );
    }

    private MockMultipartFile pngPart(String partName, String filename) {
        return new MockMultipartFile(
                partName,
                filename,
                MediaType.IMAGE_PNG_VALUE,
                SAMPLE_PNG
        );
    }

    @Test
    void fullEndToEndWorkflow_andSecurityAndDatabaseVerification() throws Exception {
        // 1. Registration & Login
        JsonNode claimantReg = registerUser("TraceBack Claimant", "Claimant.Audit@Example.COM", "TraceBack@123");
        JsonNode finderReg = registerUser("TraceBack Finder", "finder.audit@example.com", "TraceBack@123");
        JsonNode outsiderReg = registerUser("TraceBack Outsider", "outsider.audit@example.com", "TraceBack@123");
        JsonNode secondClaimantReg = registerUser("Second Claimant", "second.audit@example.com", "TraceBack@123");

        String claimantId = claimantReg.get("userId").asText();
        String finderId = finderReg.get("userId").asText();
        String secondClaimantId = secondClaimantReg.get("userId").asText();

        String claimantToken = claimantReg.get("token").asText();
        String finderToken = finderReg.get("token").asText();
        String outsiderToken = outsiderReg.get("token").asText();
        String secondClaimantToken = secondClaimantReg.get("token").asText();

        // Duplicate email -> 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Duplicate",
                                  "email": "claimant.audit@example.com",
                                  "password": "TraceBack@123"
                                }
                                """))
                .andExpect(status().isConflict());

        // Login valid -> 200 + fresh JWT
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claimant.audit@example.com",
                                  "password": "TraceBack@123"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        claimantToken = objectMapper.readTree(loginRes.getResponse().getContentAsString()).get("token").asText();

        // Login wrong password -> 401
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "claimant.audit@example.com",
                                  "password": "WrongPassword123"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        // Unauthenticated / invalid token -> 401
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        // 2. Profile & Phone number setup
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("claimant.audit@example.com"));

        mockMvc.perform(put("/api/users/me/phone")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"+919876543210\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("+919876543210"));

        mockMvc.perform(put("/api/users/me/phone")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"+919876543211\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("+919876543211"));

        mockMvc.perform(put("/api/users/me/phone")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"invalid\"}"))
                .andExpect(status().isBadRequest());

        // 3. Lost Reports: create, list, delete protection, delete unreferenced
        String lostJson = """
                {
                  "title": "TraceBack Test Wallet",
                  "description": "Distinctive test wallet with initials TK and a blue card inside",
                  "category": "WALLET_AND_PURSE",
                  "location": "LIBRARY",
                  "lostDate": "2026-12-08T10:00:00"
                }
                """;
        MvcResult lostCreateRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", lostJson))
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn();
        String lostReportId = objectMapper.readTree(lostCreateRes.getResponse().getContentAsString()).get("id").asText();

        // Create second Lost Report (for second claimant + later auto-rejection test, and temporary delete test)
        MvcResult tempLostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", lostJson))
                        .file(pngPart("image", "lost.png"))
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String tempLostId = objectMapper.readTree(tempLostRes.getResponse().getContentAsString()).get("id").asText();

        // Outsider cannot delete claimant's report -> 403
        mockMvc.perform(delete("/api/lost-reports/" + lostReportId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Owner can delete unreferenced report -> 204
        mockMvc.perform(delete("/api/lost-reports/" + tempLostId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNoContent());
        assertThat(lostReportRepository.findById(tempLostId)).isEmpty();

        mockMvc.perform(get("/api/lost-reports")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/lost-reports/my")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(lostReportId));

        // 4. Found Items: validation without image, non-image, create, list, delete
        String foundJson = """
                {
                  "title": "TraceBack Test Wallet",
                  "description": "Wallet matching the claimant description; blue card and initials TK",
                  "category": "WALLET_AND_PURSE",
                  "location": "LIBRARY",
                  "foundDate": "2026-12-08T14:00:00"
                }
                """;

        // Missing image -> 400
        mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", foundJson))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("An image is required when registering a found item"));

        // Non-image file -> 400
        mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", foundJson))
                        .file(new MockMultipartFile("image", "bad.txt", MediaType.TEXT_PLAIN_VALUE, "hello".getBytes()))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Only image files are allowed"));

        // Valid Found Item -> 201
        MvcResult foundCreateRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", foundJson))
                        .file(pngPart("image", "wallet.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andReturn();
        JsonNode foundJsonNode = objectMapper.readTree(foundCreateRes.getResponse().getContentAsString());
        String foundItemId = foundJsonNode.get("id").asText();
        String foundImageId = foundJsonNode.get("imageId").asText();

        // Create and delete a temporary Found Item
        MvcResult tempFoundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Different Date Wallet",
                                  "description": "Should not match Dec 08 lost report",
                                  "category": "WALLET_AND_PURSE",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-09T10:00:00"
                                }
                                """))
                        .file(pngPart("image", "temp.png"))
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String tempFoundId = objectMapper.readTree(tempFoundRes.getResponse().getContentAsString()).get("id").asText();

        // Matching Engine: matches Dec 08 item, excludes Dec 09 item; outsider gets 403
        mockMvc.perform(get("/api/lost-reports/" + lostReportId + "/matches")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].foundItemId").value(foundItemId));

        mockMvc.perform(get("/api/lost-reports/" + lostReportId + "/matches")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Delete unreferenced Found Item
        mockMvc.perform(delete("/api/found-items/" + tempFoundId)
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/found-items/" + tempFoundId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNoContent());
        assertThat(foundItemRepository.findById(tempFoundId)).isEmpty();

        // 5. Protected Image Access BEFORE acceptance (matched claimant can view; outsider denied)
        mockMvc.perform(get("/api/images/" + foundImageId))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(SAMPLE_PNG));
        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(SAMPLE_PNG));
        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // 6. Claim Request Creation + Ownership & Privacy Checks
        String requestPayload = """
                {
                  "lostReportId": "%s",
                  "foundItemId": "%s",
                  "ownershipDetails": "The wallet has my initials TK on the inner flap and contains a blue student card."
                }
                """.formatted(lostReportId, foundItemId);

        // Outsider cannot request using claimant's lost report -> 403
        mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestPayload))
                .andExpect(status().isForbidden());

        // Claimant creates primary request -> 201
        MvcResult reqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andReturn();
        String requestId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("id").asText();

        // Duplicate request -> 400
        mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestPayload))
                .andExpect(status().isBadRequest());

        // Second claimant creates competing request (to test rejection/auto-rejection)
        MvcResult secondLostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", lostJson))
                        .header("Authorization", "Bearer " + secondClaimantToken))
                .andExpect(status().isCreated())
                .andReturn();
        String secondLostReportId = objectMapper.readTree(secondLostRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult secondReqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + secondClaimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Another user claiming this wallet with generic details for rejection test."
                                }
                                """.formatted(secondLostReportId, foundItemId)))
                .andExpect(status().isCreated())
                .andReturn();
        String secondRequestId = objectMapper.readTree(secondReqRes.getResponse().getContentAsString()).get("id").asText();

        // Referenced Lost Report / Found Item cannot be deleted -> 409 Conflict
        mockMvc.perform(delete("/api/lost-reports/" + lostReportId)
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/found-items/" + foundItemId)
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isConflict());

        // Phone privacy: contact unavailable while PENDING -> 403
        mockMvc.perform(get("/api/users/requests/" + requestId + "/contact")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/requests/" + requestId + "/contact")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // Outsider cannot view request -> 403
        mockMvc.perform(get("/api/requests/" + requestId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // 7. Ownership Verification, Accept & Reject
        // Cannot accept before verification -> 400
        mockMvc.perform(put("/api/requests/" + requestId + "/accept")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ownership must be verified before accepting"));

        // Claimant cannot verify own request -> 403
        mockMvc.perform(put("/api/requests/" + requestId + "/verify-ownership")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isForbidden());

        // Finder verifies primary request -> VERIFIED
        mockMvc.perform(put("/api/requests/" + requestId + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true,\"remarks\":\"Initials and card confirmed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        // Finder accepts primary request -> ACCEPTED, competing request auto-rejected
        mockMvc.perform(put("/api/requests/" + requestId + "/accept")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        // Verify DB intermediate state after acceptance
        FoundItem claimedItem = foundItemRepository.findById(foundItemId).orElseThrow();
        LostReport matchedReport = lostReportRepository.findById(lostReportId).orElseThrow();
        ItemRequest rejectedOther = itemRequestRepository.findById(secondRequestId).orElseThrow();
        assertThat(claimedItem.getStatus()).isEqualTo("CLAIMED");
        assertThat(matchedReport.getStatus()).isEqualTo("MATCHED");
        assertThat(rejectedOther.getStatus()).isEqualTo(RequestStatus.REJECTED);

        // Also test explicit reject endpoint on a fresh report/item/request
        MvcResult rejectLostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", lostJson))
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isCreated())
                .andReturn();
        String rejectLostId = objectMapper.readTree(rejectLostRes.getResponse().getContentAsString()).get("id").asText();
        MvcResult rejectFoundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", foundJson))
                        .file(pngPart("image", "wallet2.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String rejectFoundId = objectMapper.readTree(rejectFoundRes.getResponse().getContentAsString()).get("id").asText();
        MvcResult rejectReqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Request created specifically to verify explicit rejection endpoint."
                                }
                                """.formatted(rejectLostId, rejectFoundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String rejectReqId = objectMapper.readTree(rejectReqRes.getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(put("/api/requests/" + rejectReqId + "/reject")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        // 8. Post-Acceptance Protected Image Access & Phone Privacy
        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(SAMPLE_PNG));
        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/requests/" + requestId + "/contact")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("+919876543211"));
        mockMvc.perform(get("/api/users/requests/" + requestId + "/contact")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phoneNumber").value("+919876543210"));
        mockMvc.perform(get("/api/users/requests/" + requestId + "/contact")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // 9. Handover & Receipt Confirmation + Automatic Return Completion
        mockMvc.perform(put("/api/requests/" + requestId + "/confirm-handover")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + requestId + "/confirm-receipt")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/requests/" + requestId + "/confirm-handover")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finderHandoverConfirmed").value(true))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(put("/api/requests/" + requestId + "/confirm-receipt")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimantReceiptConfirmed").value(true))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());

        // 10. Database Verification after completion
        User dbClaimant = userRepository.findById(claimantId).orElseThrow();
        User dbFinder = userRepository.findById(finderId).orElseThrow();
        LostReport dbLostReport = lostReportRepository.findById(lostReportId).orElseThrow();
        FoundItem dbFoundItem = foundItemRepository.findById(foundItemId).orElseThrow();
        ItemRequest dbRequest = itemRequestRepository.findById(requestId).orElseThrow();

        assertThat(dbClaimant.getPhoneNumber()).isEqualTo("+919876543210");
        assertThat(dbFinder.getPhoneNumber()).isEqualTo("+919876543211");
        assertThat(dbLostReport.getStatus()).isEqualTo("CLOSED");
        assertThat(dbFoundItem.getStatus()).isEqualTo("RETURNED");
        assertThat(dbFoundItem.getImageId()).isEqualTo(foundImageId);
        assertThat(dbRequest.getVerificationStatus()).isEqualTo(OwnershipVerificationStatus.VERIFIED);
        assertThat(dbRequest.getStatus()).isEqualTo(RequestStatus.COMPLETED);
        assertThat(dbRequest.getCompletedAt()).isNotNull();

        List<Notification> claimantNotifs = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(claimantId);
        List<Notification> finderNotifs = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(finderId);
        List<Notification> secondClaimantNotifs = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(secondClaimantId);

        assertThat(claimantNotifs).extracting(Notification::getType)
                .contains("OWNERSHIP_VERIFIED", "REQUEST_ACCEPTED", "HANDOVER_CONFIRMED", "RETURN_COMPLETED");
        assertThat(finderNotifs).extracting(Notification::getType)
                .contains("REQUEST_CREATED", "RETURN_COMPLETED");
        assertThat(secondClaimantNotifs).extracting(Notification::getType)
                .contains("REQUEST_AUTO_REJECTED");

        // 11. Notifications endpoints & mark as read
        MvcResult notifListRes = mockMvc.perform(get("/api/notifications")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode notifArray = objectMapper.readTree(notifListRes.getResponse().getContentAsString());
        String firstNotifId = notifArray.get(0).get("id").asText();
        int totalClaimantNotifs = notifArray.size();

        mockMvc.perform(get("/api/notifications/unread/count")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(totalClaimantNotifs));

        // Outsider cannot mark claimant's notification read -> 404
        mockMvc.perform(put("/api/notifications/" + firstNotifId + "/read")
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/notifications/" + firstNotifId + "/read")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mockMvc.perform(get("/api/notifications/unread/count")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(totalClaimantNotifs - 1));

        mockMvc.perform(put("/api/notifications/read-all")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", containsString("marked as read")));

        mockMvc.perform(get("/api/notifications/unread/count")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test
    void failedOwnershipVerification_andReverseReturnOrder_andLostReportImagePrivacy() throws Exception {
        JsonNode claimantReg = registerUser("Claimant Two", "claimant2.audit@example.com", "TraceBack@123");
        JsonNode finderReg = registerUser("Finder Two", "finder2.audit@example.com", "TraceBack@123");
        JsonNode outsiderReg = registerUser("Outsider Two", "outsider2.audit@example.com", "TraceBack@123");

        String claimantId = claimantReg.get("userId").asText();
        String claimantToken = claimantReg.get("token").asText();
        String finderToken = finderReg.get("token").asText();
        String outsiderToken = outsiderReg.get("token").asText();

        // Lost Report WITH image
        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Blue Backpack",
                                  "description": "Backpack with red zipper",
                                  "category": "BAGS",
                                  "location": "MAIN_BLOCK",
                                  "lostDate": "2026-12-08T09:00:00"
                                }
                                """))
                        .file(pngPart("image", "lost-bag.png"))
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode lostNode = objectMapper.readTree(lostRes.getResponse().getContentAsString());
        String lostId = lostNode.get("id").asText();
        String lostImageId = lostNode.get("imageId").asText();

        // Found Item WITH image
        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Blue Backpack",
                                  "description": "Found near main block stairs",
                                  "category": "BAGS",
                                  "location": "MAIN_BLOCK",
                                  "foundDate": "2026-12-08T11:30:00"
                                }
                                """))
                        .file(pngPart("image", "found-bag.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String foundId = objectMapper.readTree(foundRes.getResponse().getContentAsString()).get("id").asText();

        // Lost Report image: owner OK, finder/outsider 403 before acceptance
        mockMvc.perform(get("/api/images/" + lostImageId)
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
        mockMvc.perform(get("/api/images/" + lostImageId)
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/images/" + lostImageId)
                        .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden());

        // First claim fails ownership verification
        MvcResult failedReqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Initial attempt with wrong zipper description for failure test."
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String failedReqId = objectMapper.readTree(failedReqRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + failedReqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":false,\"remarks\":\"Wrong tag color\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("FAILED"))
                .andExpect(jsonPath("$.status").value("REJECTED"));

        assertThat(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(claimantId))
                .extracting(Notification::getType)
                .contains("OWNERSHIP_VERIFICATION_FAILED");

        // Second Lost Report + Found Item for reverse confirmation order (receipt first, handover second)
        MvcResult lost2Res = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Lab Notebook",
                                  "description": "Spiral notebook",
                                  "category": "BOOKS_AND_NOTES",
                                  "location": "COMPUTER_LABS",
                                  "lostDate": "2026-12-08T10:00:00"
                                }
                                """))
                        .file(pngPart("image", "notebook.png"))
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode lost2Node = objectMapper.readTree(lost2Res.getResponse().getContentAsString());
        String lost2Id = lost2Node.get("id").asText();
        String lost2ImageId = lost2Node.get("imageId").asText();

        MvcResult found2Res = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Lab Notebook",
                                  "description": "Spiral notebook found in lab",
                                  "category": "BOOKS_AND_NOTES",
                                  "location": "COMPUTER_LABS",
                                  "foundDate": "2026-12-08T12:00:00"
                                }
                                """))
                        .file(pngPart("image", "found-notebook.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String found2Id = objectMapper.readTree(found2Res.getResponse().getContentAsString()).get("id").asText();

        MvcResult req2Res = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + claimantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Has my name and roll number on the inside cover page."
                                }
                                """.formatted(lost2Id, found2Id)))
                .andExpect(status().isCreated())
                .andReturn();
        String req2Id = objectMapper.readTree(req2Res.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + req2Id + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + req2Id + "/accept")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk());

        // Finder can now view Lost Report image after acceptance
        mockMvc.perform(get("/api/images/" + lost2ImageId)
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));

        // Claimant confirms receipt FIRST -> still ACCEPTED
        mockMvc.perform(put("/api/requests/" + req2Id + "/confirm-receipt")
                        .header("Authorization", "Bearer " + claimantToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimantReceiptConfirmed").value(true))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        // Finder confirms handover SECOND -> COMPLETED
        mockMvc.perform(put("/api/requests/" + req2Id + "/confirm-handover")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finderHandoverConfirmed").value(true))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        assertThat(foundItemRepository.findById(found2Id).orElseThrow().getStatus()).isEqualTo("RETURNED");
        assertThat(lostReportRepository.findById(lost2Id).orElseThrow().getStatus()).isEqualTo("CLOSED");
    }
}
