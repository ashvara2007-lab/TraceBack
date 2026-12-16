package com.traceback.traceback;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.traceback.traceback.model.ItemMatch;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.Notification;
import com.traceback.traceback.model.PointTransaction;
import com.traceback.traceback.model.RequestStatus;
import com.traceback.traceback.model.User;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemMatchRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.PointTransactionRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityAndConcurrencyIntegrationTest extends IsolatedMongoTestSupport {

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
    private ItemMatchRepository itemMatchRepository;

    @Autowired
    private ItemRequestRepository itemRequestRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private PointTransactionRepository pointTransactionRepository;

    @Autowired
    private GridFsTemplate gridFsTemplate;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        assertIsolatedTestDatabase(mongoTemplate);
        notificationRepository.deleteAll();
        pointTransactionRepository.deleteAll();
        itemRequestRepository.deleteAll();
        itemMatchRepository.deleteAll();
        lostReportRepository.deleteAll();
        foundItemRepository.deleteAll();
        userRepository.deleteAll();
        gridFsTemplate.delete(new Query());
        mongoTemplate.dropCollection("counters");
    }

    private JsonNode registerUser(String name, String email, String phone, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "email": "%s",
                                  "phoneNumber": "%s",
                                  "password": "%s"
                                }
                                """.formatted(name, email, phone, password)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private MockMultipartFile jsonPart(String partName, String json) {
        return new MockMultipartFile(partName, "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));
    }

    private MockMultipartFile pngPart(String partName, String filename) {
        return new MockMultipartFile(partName, filename, MediaType.IMAGE_PNG_VALUE, SAMPLE_PNG);
    }

    @Test
    void idorAndNegativeAuthorization_rejectsCrossUserAccessAndProtectsPrivateFields() throws Exception {
        JsonNode userA = registerUser("Alice Owner", "alice.sec@campus.edu", "+919900000001", "Secure@123");
        JsonNode userB = registerUser("Bob Finder", "bob.sec@campus.edu", "+919900000002", "Secure@123");
        JsonNode userC = registerUser("Charlie Attacker", "charlie.sec@campus.edu", "+919900000003", "Secure@123");

        String tokenA = userA.get("token").asText();
        String idA = userA.get("userId").asText();
        String tokenB = userB.get("token").asText();
        String tokenC = userC.get("token").asText();

        // User A creates Lost Report with photo; User B creates matching Found Item with photo
        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Apple MacBook Air",
                                  "description": "Silver M2 MacBook Air with blue sticker on lid",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "lostDate": "2026-12-10T10:00:00"
                                }
                                """))
                        .file(pngPart("image", "lost-mac.png"))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode lostNode = objectMapper.readTree(lostRes.getResponse().getContentAsString());
        String lostId = lostNode.get("id").asText();
        String lostImageId = lostNode.get("imageId").asText();

        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Apple MacBook Air",
                                  "description": "Silver laptop with blue sticker found near study desk",
                                  "brand": "Apple",
                                  "distinguishingFeatures": "Secret hairline scratch under left hinge",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-10T12:00:00"
                                }
                                """))
                        .file(pngPart("image", "found-mac.png"))
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.brand").value("Apple"))
                .andExpect(jsonPath("$.distinguishingFeatures").value("Secret hairline scratch under left hinge"))
                .andReturn();
        JsonNode foundNode = objectMapper.readTree(foundRes.getResponse().getContentAsString());
        String foundId = foundNode.get("id").asText();
        String foundImageId = foundNode.get("imageId").asText();

        // Unrelated User C browsing listings MUST NOT receive imageIds, brand, distinguishingFeatures, or phone numbers
        mockMvc.perform(get("/api/found-items/" + foundId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").doesNotExist())
                .andExpect(jsonPath("$.brand").doesNotExist())
                .andExpect(jsonPath("$.distinguishingFeatures").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());

        mockMvc.perform(get("/api/lost-reports/" + lostId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").doesNotExist())
                .andExpect(jsonPath("$.brand").doesNotExist())
                .andExpect(jsonPath("$.distinguishingFeatures").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist());

        // Matched owner User A CAN see foundImageId in GET /api/found-items/{id} and /api/matches,
        // but MUST NOT see finder's private brand or distinguishingFeatures
        mockMvc.perform(get("/api/found-items/" + foundId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").value(foundImageId))
                .andExpect(jsonPath("$.brand").doesNotExist())
                .andExpect(jsonPath("$.distinguishingFeatures").doesNotExist());

        mockMvc.perform(get("/api/matches").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].foundItemId").value(foundId))
                .andExpect(jsonPath("$[0].brand").doesNotExist())
                .andExpect(jsonPath("$[0].distinguishingFeatures").doesNotExist());

        // Legitimate finder User B CAN see their own private brand and distinguishingFeatures
        mockMvc.perform(get("/api/found-items/" + foundId).header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brand").value("Apple"))
                .andExpect(jsonPath("$.distinguishingFeatures").value("Secret hairline scratch under left hinge"));

        // Direct GridFS image access: User C denied for both lost and found images
        mockMvc.perform(get("/api/images/" + foundImageId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/images/" + lostImageId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        // Cross-user lost-report matches & delete denied
        mockMvc.perform(get("/api/lost-reports/" + lostId + "/matches").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/lost-reports/" + lostId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/found-items/" + foundId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        // Cross-user claim creation using User A's lostReportId denied
        mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + tokenC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Attempting IDOR claim using another user's report ID"
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isForbidden());

        // User C cannot read or mark User A's notification read
        List<Notification> notifsA = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(idA);
        assertThat(notifsA).isNotEmpty();
        String notifId = notifsA.get(0).getId();

        mockMvc.perform(put("/api/notifications/" + notifId + "/read").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isNotFound());
        assertThat(notificationRepository.findById(notifId).orElseThrow().isRead()).isFalse();

        // Legitimate claim by User A
        MvcResult claimRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Blue geometric sticker in the top corner and serial M2A."
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(claimRes.getResponse().getContentAsString()).get("id").asText();

        // Cross-user request inspection, verification, acceptance, rejection, handover, QR, schedule -> all rejected!
        mockMvc.perform(get("/api/requests/" + reqId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/requests/" + reqId + "/contact").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/users/requests/" + reqId + "/contact").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + tokenC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/requests/" + reqId + "/reject").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/accept").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        // Finder verifies and accepts legitimately
        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/requests/" + reqId + "/accept").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());

        // Accepted contact protection: participants allowed, User C denied
        mockMvc.perform(get("/api/users/requests/" + reqId + "/contact").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/schedule-handover")
                        .header("Authorization", "Bearer " + tokenC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"location\":\"LIBRARY\",\"scheduledAt\":\"2026-12-17T10:00:00\"}"))
                .andExpect(status().isForbidden());

        // Role enforcement on QR & confirmation endpoints
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-token").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-token").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-handover").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-handover").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-receipt").header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-receipt").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // Complete return via Finder QR + Claimant QR verify
        MvcResult qrRes = mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        String qrPayload = objectMapper.readTree(qrRes.getResponse().getContentAsString()).get("qrPayload").asText();

        mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                        .header("Authorization", "Bearer " + tokenC)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Archived / closed records are blocked for unrelated User C while still readable by participants
        mockMvc.perform(get("/api/found-items/" + foundId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/lost-reports/" + lostId).header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/found-items/" + foundId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageId").value(foundImageId));
    }

    @Test
    void rejectedClaimant_losesMatchedFoundItemImageAccess() throws Exception {
        JsonNode claimant = registerUser("Sam Claim", "sam.rej@campus.edu", "+919900000101", "Secure@123");
        JsonNode finder = registerUser("Nina Find", "nina.rej@campus.edu", "+919900000102", "Secure@123");

        String claimToken = claimant.get("token").asText();
        String finderToken = finder.get("token").asText();

        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "RayBan Sunglasses",
                                  "description": "Black polarized sunglasses in brown case",
                                  "category": "ACCESSORIES",
                                  "location": "CANTEEN",
                                  "lostDate": "2026-12-10T10:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + claimToken))
                .andExpect(status().isCreated())
                .andReturn();
        String lostId = objectMapper.readTree(lostRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "RayBan Sunglasses",
                                  "description": "Black sunglasses in brown case found in canteen",
                                  "category": "ACCESSORIES",
                                  "location": "CANTEEN",
                                  "foundDate": "2026-12-10T11:00:00"
                                }
                                """))
                        .file(pngPart("image", "shades.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode foundNode = objectMapper.readTree(foundRes.getResponse().getContentAsString());
        String foundId = foundNode.get("id").asText();
        String foundImageId = foundNode.get("imageId").asText();

        // Matched before claim -> image accessible
        mockMvc.perform(get("/api/images/" + foundImageId).header("Authorization", "Bearer " + claimToken))
                .andExpect(status().isOk());

        // Claimant submits claim -> Finder rejects
        MvcResult reqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + claimToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lostReportId\":\"" + lostId + "\",\"foundItemId\":\"" + foundId + "\",\"ownershipDetails\":\"Wrong guess.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + reqId + "/reject").header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk());

        // After rejection -> matched photo access revoked!
        mockMvc.perform(get("/api/images/" + foundImageId).header("Authorization", "Bearer " + claimToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentQrHandoverRequests_completeOnceAndAwardFinderPointsOnceOnly() throws Exception {
        JsonNode lostUser = registerUser("Lost Concurrent", "lost.qrconc@campus.edu", "+919911111101", "Pass@123");
        JsonNode finderUser = registerUser("Finder Concurrent", "finder.qrconc@campus.edu", "+919911111102", "Pass@123");

        String lostToken = lostUser.get("token").asText();
        String lostUserId = lostUser.get("userId").asText();
        String finderToken = finderUser.get("token").asText();
        String finderId = finderUser.get("userId").asText();

        String lostId = createSimpleLostReport(lostToken, "Dell XPS 13 Charger", "Black 65W USB-C adapter");
        String foundId = createSimpleFoundItem(finderToken, "Dell XPS 13 Charger", "Black 65W USB-C charger found in lab");

        MvcResult reqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lostReportId\":\"" + lostId + "\",\"foundItemId\":\"" + foundId + "\",\"ownershipDetails\":\"Has silver tape around brick.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/accept")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk());

        MvcResult qrRes = mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andReturn();
        String qrPayload = objectMapper.readTree(qrRes.getResponse().getContentAsString()).get("qrPayload").asText();

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                startGate.await();
                MvcResult res = mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                                .header("Authorization", "Bearer " + lostToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                        .andReturn();
                return res.getResponse().getStatus();
            });
        }

        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        startGate.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get(15, TimeUnit.SECONDS));
        }
        pool.shutdown();

        long okCount = statuses.stream().filter(s -> s == 200).count();
        long badRequestCount = statuses.stream().filter(s -> s == 400).count();
        assertThat(okCount).isEqualTo(1);
        assertThat(badRequestCount).isEqualTo(threads - 1);

        // Follow-up sequential duplicate QR and confirmation calls must remain blocked with 400
        mockMvc.perform(post("/api/requests/qr-verify")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + reqId + "\",\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-handover")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isBadRequest());

        // Verify database exactly-once award & single return notifications
        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(30);
        assertThat(userRepository.findById(lostUserId).orElseThrow().getTotalPoints()).isEqualTo(0);

        List<PointTransaction> finderTx = pointTransactionRepository.findByUserIdOrderByCreatedAtDesc(finderId);
        assertThat(finderTx).hasSize(2);
        assertThat(finderTx).extracting(PointTransaction::getPoints).containsExactlyInAnyOrder(5, 25);

        assertThat(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(finderId)
                .stream().filter(n -> "RETURN_COMPLETED".equals(n.getType())).toList()).hasSize(1);
        assertThat(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(lostUserId)
                .stream().filter(n -> "RETURN_COMPLETED".equals(n.getType())).toList()).hasSize(1);
    }

    @Test
    void concurrentConfirmHandoverAndReceipt_andDuplicateClaims_areAtomic() throws Exception {
        JsonNode claimant1 = registerUser("Claim One", "c1.conc@campus.edu", "+919922222201", "Pass@123");
        JsonNode claimant2 = registerUser("Claim Two", "c2.conc@campus.edu", "+919922222202", "Pass@123");
        JsonNode finder = registerUser("Finder Two", "f.conc@campus.edu", "+919922222203", "Pass@123");

        String token1 = claimant1.get("token").asText();
        String token2 = claimant2.get("token").asText();
        String finderToken = finder.get("token").asText();
        String finderId = finder.get("userId").asText();

        String lost1Id = createSimpleLostReport(token1, "Ti-84 Graphing Calculator", "Black TI-84 Plus CE");
        String lost2Id = createSimpleLostReport(token2, "Ti-84 Graphing Calculator", "Black TI-84 Plus CE");
        String foundId = createSimpleFoundItem(finderToken, "Ti-84 Graphing Calculator", "Found black TI-84 Plus CE in math hall");

        // Concurrent duplicate claim submissions for claimant 1 -> only ONE request persisted
        ExecutorService claimPool = Executors.newFixedThreadPool(4);
        CountDownLatch claimGate = new CountDownLatch(1);
        List<Future<Integer>> claimFutures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            claimFutures.add(claimPool.submit(() -> {
                claimGate.await();
                return mockMvc.perform(post("/api/requests")
                                .header("Authorization", "Bearer " + token1)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"lostReportId\":\"" + lost1Id + "\",\"foundItemId\":\"" + foundId + "\",\"ownershipDetails\":\"My initials XY etched inside cover.\"}"))
                        .andReturn().getResponse().getStatus();
            }));
        }
        claimGate.countDown();
        List<Integer> claimStatuses = new ArrayList<>();
        for (Future<Integer> f : claimFutures) {
            claimStatuses.add(f.get(15, TimeUnit.SECONDS));
        }
        claimPool.shutdown();
        assertThat(claimStatuses.stream().filter(s -> s == 201).count()).isEqualTo(1);

        // Claim 2 also submitted and verified, then Finder attempts concurrent accept on BOTH claims
        MvcResult claim2Res = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lostReportId\":\"" + lost2Id + "\",\"foundItemId\":\"" + foundId + "\",\"ownershipDetails\":\"Second competing claim.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String req2Id = objectMapper.readTree(claim2Res.getResponse().getContentAsString()).get("id").asText();
        String req1Id = itemRequestRepository.findByLostReportId(lost1Id).get(0).getId();

        mockMvc.perform(put("/api/requests/" + req1Id + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/requests/" + req2Id + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isOk());

        ExecutorService acceptPool = Executors.newFixedThreadPool(2);
        CountDownLatch acceptGate = new CountDownLatch(1);
        Future<Integer> accept1 = acceptPool.submit(() -> {
            acceptGate.await();
            return mockMvc.perform(put("/api/requests/" + req1Id + "/accept")
                    .header("Authorization", "Bearer " + finderToken)).andReturn().getResponse().getStatus();
        });
        Future<Integer> accept2 = acceptPool.submit(() -> {
            acceptGate.await();
            return mockMvc.perform(put("/api/requests/" + req2Id + "/accept")
                    .header("Authorization", "Bearer " + finderToken)).andReturn().getResponse().getStatus();
        });
        acceptGate.countDown();
        int s1 = accept1.get(15, TimeUnit.SECONDS);
        int s2 = accept2.get(15, TimeUnit.SECONDS);
        acceptPool.shutdown();

        List<ItemRequest> acceptedList = itemRequestRepository.findByFoundItemIdAndStatus(foundId, RequestStatus.ACCEPTED);
        assertThat(acceptedList).hasSize(1);
        assertThat((s1 == 200 ? 1 : 0) + (s2 == 200 ? 1 : 0)).isEqualTo(1);

        String winningReqId = acceptedList.get(0).getId();
        String winningClaimantToken = winningReqId.equals(req1Id) ? token1 : token2;

        // Concurrent confirm-handover (x3) AND confirm-receipt (x3) firing simultaneously
        ExecutorService confirmPool = Executors.newFixedThreadPool(6);
        CountDownLatch confirmGate = new CountDownLatch(1);
        List<Future<Integer>> handoverFutures = new ArrayList<>();
        List<Future<Integer>> receiptFutures = new ArrayList<>();

        for (int i = 0; i < 3; i++) {
            handoverFutures.add(confirmPool.submit(() -> {
                confirmGate.await();
                return mockMvc.perform(put("/api/requests/" + winningReqId + "/confirm-handover")
                        .header("Authorization", "Bearer " + finderToken)).andReturn().getResponse().getStatus();
            }));
            receiptFutures.add(confirmPool.submit(() -> {
                confirmGate.await();
                return mockMvc.perform(put("/api/requests/" + winningReqId + "/confirm-receipt")
                        .header("Authorization", "Bearer " + winningClaimantToken)).andReturn().getResponse().getStatus();
            }));
        }
        confirmGate.countDown();

        List<Integer> hStatuses = new ArrayList<>();
        List<Integer> rStatuses = new ArrayList<>();
        for (Future<Integer> f : handoverFutures) hStatuses.add(f.get(15, TimeUnit.SECONDS));
        for (Future<Integer> f : receiptFutures) rStatuses.add(f.get(15, TimeUnit.SECONDS));
        confirmPool.shutdown();

        assertThat(hStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
        assertThat(rStatuses.stream().filter(s -> s == 200).count()).isEqualTo(1);

        assertThat(itemRequestRepository.findById(winningReqId).orElseThrow().getStatus()).isEqualTo(RequestStatus.COMPLETED);
        assertThat(foundItemRepository.findById(foundId).orElseThrow().getStatus()).isEqualTo("RETURNED");
        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(30);
        assertThat(pointTransactionRepository.findByUserIdOrderByCreatedAtDesc(finderId)).hasSize(2);
    }

    @Test
    void databaseIndexesExist_loginRateLimitBlocksBruteForce_andPasswordChangeInvalidatesOldJwt() throws Exception {
        // 1. Verify required unique indexes actually exist in MongoDB
        assertThat(mongoTemplate.indexOps(User.class).getIndexInfo())
                .anyMatch(idx -> idx.isUnique() && idx.getIndexFields().stream().anyMatch(f -> "email".equals(f.getKey())));
        assertThat(mongoTemplate.indexOps(PointTransaction.class).getIndexInfo())
                .anyMatch(idx -> idx.isUnique() && idx.getIndexFields().size() == 3);
        assertThat(mongoTemplate.indexOps(ItemRequest.class).getIndexInfo())
                .anyMatch(idx -> idx.isUnique() && idx.getIndexFields().size() == 2);
        assertThat(mongoTemplate.indexOps(ItemMatch.class).getIndexInfo())
                .anyMatch(idx -> idx.isUnique() && idx.getIndexFields().size() == 2);

        // 2. Register user and verify password-change invalidates prior JWT
        JsonNode user = registerUser("Sec Student", "rate.jwt@campus.edu", "+919933333301", "FirstPass@123");
        String oldToken = user.get("token").asText();

        MvcResult pwdRes = mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"FirstPass@123\",\"newPassword\":\"SecondPass@123\",\"confirmPassword\":\"SecondPass@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String newToken = objectMapper.readTree(pwdRes.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/users/me").header("Authorization", "Bearer " + newToken))
                .andExpect(status().isOk());

        // 3. Login rate limiting blocks excessive failed login attempts (429 Too Many Requests)
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"identifier\":\"rate.jwt@campus.edu\",\"password\":\"WrongPass\"}"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"rate.jwt@campus.edu\",\"password\":\"SecondPass@123\"}"))
                .andExpect(status().isTooManyRequests());
    }

    private String createSimpleLostReport(String token, String title, String description) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "%s",
                                  "description": "%s",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "lostDate": "2026-12-10T09:00:00"
                                }
                                """.formatted(title, description)))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }

    private String createSimpleFoundItem(String token, String title, String description) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "%s",
                                  "description": "%s",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-10T10:00:00"
                                }
                                """.formatted(title, description)))
                        .file(pngPart("image", "item.png"))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();
    }
}
