package com.traceback.traceback;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.traceback.traceback.model.Notification;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemMatchRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.PointTransactionRepository;
import com.traceback.traceback.repository.UserRepository;
import com.traceback.traceback.service.PointsService;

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
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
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
class WorkflowAndMatchingIntegrationTest extends IsolatedMongoTestSupport {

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
    private PointsService pointsService;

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
        String body = """
                {
                  "name": "%s",
                  "email": "%s",
                  "phoneNumber": "%s",
                  "password": "%s"
                }
                """.formatted(name, email, phone, password);

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token", notNullValue()))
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
    void authProfilePassword_andWeightedMatchingBothOrders_andProtectedImagesAndClaims() throws Exception {
        // 1. Register users with mobile numbers
        JsonNode userA = registerUser("Alice Owner", "alice@campus.edu", "+919800000001", "Pass@123");
        JsonNode userB = registerUser("Bob Finder", "bob@campus.edu", "+919800000002", "Pass@123");
        JsonNode userC = registerUser("Charlie Outsider", "charlie@campus.edu", "+919800000003", "Pass@123");

        String userAId = userA.get("userId").asText();
        String tokenA = userA.get("token").asText();
        String tokenB = userB.get("token").asText();
        String tokenC = userC.get("token").asText();

        // 2. Login via email AND via mobile number
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"alice@campus.edu\",\"password\":\"Pass@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", notNullValue()));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"+919800000001\",\"password\":\"Pass@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@campus.edu"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"+919800000001\",\"password\":\"WrongPass\"}"))
                .andExpect(status().isUnauthorized());

        // 3. Profile update & duplicate mobile conflict & password change
        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alice Updated\",\"phoneNumber\":\"+919800000002\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Alice Updated\",\"phoneNumber\":\"+919800000011\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Updated"))
                .andExpect(jsonPath("$.phoneNumber").value("+919800000011"))
                .andExpect(jsonPath("$.password").doesNotExist());

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"WrongOld\",\"newPassword\":\"NewPass@123\",\"confirmPassword\":\"NewPass@123\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/users/me/password")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Pass@123\",\"newPassword\":\"NewPass@123\",\"confirmPassword\":\"NewPass@123\"}"))
                .andExpect(status().isOk());

        // Login with new password via updated mobile number
        MvcResult relogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"+919800000011\",\"password\":\"NewPass@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        tokenA = objectMapper.readTree(relogin.getResponse().getContentAsString()).get("token").asText();

        // 4. Matching Order 1: Lost first (Dec 9), Found second (Dec 10)
        MvcResult lostNeckbandRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "OnePlus Neckband",
                                  "description": "Black wireless neckband with a red power button.",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "lostDate": "2026-12-09T11:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andReturn();
        String lostNeckbandId = objectMapper.readTree(lostNeckbandRes.getResponse().getContentAsString()).get("id").asText();

        // Unrelated Found Item should NOT match
        mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Steel Water Bottle",
                                  "description": "Blue insulated bottle left near the sports field.",
                                  "category": "WATER_BOTTLES",
                                  "location": "SPORTS_GROUND",
                                  "foundDate": "2026-12-10T09:00:00"
                                }
                                """))
                        .file(pngPart("image", "bottle.png"))
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isCreated());

        // Matching Found Item (One Plus Neckband, Dec 10)
        MvcResult foundNeckbandRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "One Plus Neckband",
                                  "description": "Black neckband, red button near the power control.",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-10T15:30:00"
                                }
                                """))
                        .file(pngPart("image", "neckband.png"))
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode foundNeckband = objectMapper.readTree(foundNeckbandRes.getResponse().getContentAsString());
        String foundNeckbandId = foundNeckband.get("id").asText();
        String foundImageId = foundNeckband.get("imageId").asText();

        // Verify dedicated /api/matches returns the match for User A with score & imageId, and not the bottle
        mockMvc.perform(get("/api/matches")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].foundItemId").value(foundNeckbandId))
                .andExpect(jsonPath("$[0].imageId").value(foundImageId))
                .andExpect(jsonPath("$[0].matchScore", greaterThanOrEqualTo(75)))
                .andExpect(jsonPath("$[0].matchExplanation", notNullValue()));

        // Calling /api/matches again must NOT create duplicate notifications
        mockMvc.perform(get("/api/matches")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        List<Notification> matchNotifs = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userAId)
                .stream()
                .filter(n -> "MATCH_FOUND".equals(n.getType()))
                .toList();
        assertThat(matchNotifs).hasSize(1);

        // User C has no matches and cannot view User A's lost report matches
        mockMvc.perform(get("/api/matches")
                        .header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/lost-reports/" + lostNeckbandId + "/matches")
                        .header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        // 5. Protected Image Visibility: Matched claimant User A CAN view image; Outsider User C is DENIED
        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(SAMPLE_PNG));

        mockMvc.perform(get("/api/images/" + foundImageId)
                        .header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        // 6. Matching Order 2: Found first, then Lost
        MvcResult foundKeysRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Silver Hostel Keys",
                                  "description": "Two silver keys on a blue keychain ring.",
                                  "category": "KEYS",
                                  "location": "HOSTEL",
                                  "foundDate": "2026-12-09T18:00:00"
                                }
                                """))
                        .file(pngPart("image", "keys.png"))
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isCreated())
                .andReturn();
        String foundKeysId = objectMapper.readTree(foundKeysRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Silver Hostel Key",
                                  "description": "Lost pair of silver keys with blue keychain.",
                                  "category": "KEYS",
                                  "location": "HOSTEL",
                                  "lostDate": "2026-12-08T08:30:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/matches")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        assertThat(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userAId)
                .stream()
                .filter(n -> "MATCH_FOUND".equals(n.getType()))
                .toList()).hasSize(2);

        // 7. Full Claim -> Verify -> Accept -> Handover -> Receipt workflow for OnePlus Neckband
        MvcResult claimRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "It has a tiny scratch near the red power button and USB-C port."
                                }
                                """.formatted(lostNeckbandId, foundNeckbandId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.foundItemTitle").value("One Plus Neckband"))
                .andExpect(jsonPath("$.lostReportTitle").value("OnePlus Neckband"))
                .andReturn();
        String reqId = objectMapper.readTree(claimRes.getResponse().getContentAsString()).get("id").asText();

        // Outsider cannot view request
        mockMvc.perform(get("/api/requests/" + reqId)
                        .header("Authorization", "Bearer " + tokenC))
                .andExpect(status().isForbidden());

        // Verify ownership -> Accept -> Handover -> Receipt
        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true,\"remarks\":\"Scratch confirmed\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/accept")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-handover")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-receipt")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // After neckband claim acceptance/completion, only the keys match remains active in /api/matches
        mockMvc.perform(get("/api/matches")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].foundItemId").value(foundKeysId));
    }

    @Test
    void dashboardPointsAvatarLifecycleAndAccountDeletion_endToEnd() throws Exception {
        JsonNode userA = registerUser("Priya Lost", "priya@campus.edu", "+919844444401", "Pass@123");
        JsonNode userB = registerUser("Rohan Finder", "rohan@campus.edu", "+919844444402", "Pass@123");

        String tokenA = userA.get("token").asText();
        String tokenB = userB.get("token").asText();

        // 1. Update campus profile fields & upload protected avatar
        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Priya Nair",
                                  "phoneNumber": "+919844444401",
                                  "department": "Computer Science and Engineering",
                                  "academicYear": "Third Year",
                                  "studentId": "CS2024-042"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.department").value("Computer Science and Engineering"))
                .andExpect(jsonPath("$.academicYear").value("Third Year"))
                .andExpect(jsonPath("$.studentId").value("CS2024-042"));

        MvcResult avatarRes = mockMvc.perform(multipart("/api/users/me/avatar")
                        .file(pngPart("image", "avatar.png"))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarImageId", notNullValue()))
                .andReturn();
        String avatarId = objectMapper.readTree(avatarRes.getResponse().getContentAsString())
                .get("avatarImageId").asText();

        // Owner can fetch avatar; other user is denied
        mockMvc.perform(get("/api/images/" + avatarId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(content().bytes(SAMPLE_PNG));
        mockMvc.perform(get("/api/images/" + avatarId)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden());

        // 2. Create Lost Report (0 points) & Found Item (+5 points for finder)
        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Casio Scientific Calculator",
                                  "description": "Black Casio fx-991EX calculator with sticker on back.",
                                  "category": "ELECTRONICS",
                                  "location": "CLASSROOMS",
                                  "lostDate": "2026-12-09T10:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isCreated())
                .andReturn();
        String lostId = objectMapper.readTree(lostRes.getResponse().getContentAsString()).get("id").asText();

        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Casio Scientific Calculator",
                                  "description": "Black Casio fx-991EX with small sticker found on desk.",
                                  "category": "ELECTRONICS",
                                  "location": "CLASSROOMS",
                                  "foundDate": "2026-12-10T11:00:00"
                                }
                                """))
                        .file(pngPart("image", "calc.png"))
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isCreated())
                .andReturn();
        String foundId = objectMapper.readTree(foundRes.getResponse().getContentAsString()).get("id").asText();

        // Finder has +5 points only; Claimant has 0 points before return completion
        mockMvc.perform(get("/api/points/me")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(5))
                .andExpect(jsonPath("$.transactions", hasSize(1)));

        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeLostReports").value(1))
                .andExpect(jsonPath("$.activeFoundReports").value(1))
                .andExpect(jsonPath("$.potentialMatches").value(1))
                .andExpect(jsonPath("$.pointsEarned").value(0));

        // 3. Complete full return workflow
        MvcResult reqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "It has my name initials PN on the back sticker."
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/accept")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-handover")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-receipt")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Repeated confirmation blocked -> 400
        mockMvc.perform(put("/api/requests/" + reqId + "/confirm-receipt")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isBadRequest());

        // Points awarded: Finder = 5 + 25 = 30; Claimant = 0 (lost item reporter earns 0 points)
        mockMvc.perform(get("/api/points/me")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(30))
                .andExpect(jsonPath("$.transactions", hasSize(2)))
                .andExpect(jsonPath("$.transactions[0].actionType").value("ITEM_RETURNED_FINDER"))
                .andExpect(jsonPath("$.transactions[0].points").value(25))
                .andExpect(jsonPath("$.transactions[1].actionType").value("FOUND_ITEM_REPORTED"))
                .andExpect(jsonPath("$.transactions[1].points").value(5));

        mockMvc.perform(get("/api/points/me")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(0))
                .andExpect(jsonPath("$.transactions", hasSize(0)));

        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pointsEarned").value(0));

        // Returned item & closed report are removed from active listings and matches
        mockMvc.perform(get("/api/lost-reports")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/found-items")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeLostReports").value(0))
                .andExpect(jsonPath("$.activeFoundReports").value(0))
                .andExpect(jsonPath("$.pointsEarned").value(30));

        // 4. Account deletion with password confirmation & token invalidation
        mockMvc.perform(delete("/api/users/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"WrongPassword\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/users/me")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"Pass@123\"}"))
                .andExpect(status().isOk());

        // Deleted user's JWT is immediately invalid -> 401
        mockMvc.perform(get("/api/users/me")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isUnauthorized());

        // Unrelated user B's completed request history & points remain intact
        mockMvc.perform(get("/api/requests/received")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].claimantName").value("Deleted User"))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));

        mockMvc.perform(get("/api/points/me")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(30));
    }

    @Test
    void finderOnlyPointsRules_duplicateCallsAndUnsuccessfulReturns() throws Exception {
        JsonNode lostReporter = registerUser("Lost Reporter", "lost.points@campus.edu", "+919877777701", "Pass@123");
        JsonNode finder = registerUser("Finder User", "finder.points@campus.edu", "+919877777702", "Pass@123");

        String lostUserId = lostReporter.get("userId").asText();
        String finderId = finder.get("userId").asText();
        String lostToken = lostReporter.get("token").asText();
        String finderToken = finder.get("token").asText();

        // Attempting to manipulate points via profile update payload is ignored by backend
        mockMvc.perform(put("/api/users/me")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Lost Reporter\",\"totalPoints\":9999}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(0));

        // 1. Reporting lost item awards 0 points
        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Black Backpack",
                                  "description": "Black canvas backpack with silver zipper.",
                                  "category": "BAGS",
                                  "location": "LIBRARY",
                                  "lostDate": "2026-12-09T09:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isCreated())
                .andReturn();
        String lostId = objectMapper.readTree(lostRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/points/me").header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(0))
                .andExpect(jsonPath("$.transactions", hasSize(0)));

        // 2. Reporting found item awards +5 points only to finder
        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Black Backpack",
                                  "description": "Black canvas backpack found near study desk.",
                                  "category": "BAGS",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-10T10:00:00"
                                }
                                """))
                        .file(pngPart("image", "bag.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String foundId = objectMapper.readTree(foundRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/points/me").header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(5))
                .andExpect(jsonPath("$.transactions", hasSize(1)));

        // Duplicate found-item points invocation does NOT award duplicate points
        var dbFinder = userRepository.findById(finderId).orElseThrow();
        var dbFoundItem = foundItemRepository.findById(foundId).orElseThrow();
        pointsService.awardFoundItemReported(dbFinder, dbFoundItem);
        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(5);
        assertThat(pointTransactionRepository.findByUserIdOrderByCreatedAtDesc(finderId)).hasSize(1);

        // 3. Unsuccessful return: failed verification -> no return points
        MvcResult failReqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Wrong initial claim details for verification failure test."
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String failReqId = objectMapper.readTree(failReqRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + failReqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":false,\"remarks\":\"Did not match\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(5);
        assertThat(userRepository.findById(lostUserId).orElseThrow().getTotalPoints()).isEqualTo(0);

        // 4. Partial handover confirmation does NOT award +25 points until receipt is also confirmed
        MvcResult lost2Res = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Blue Metal Bottle",
                                  "description": "Insulated blue bottle with dent at base.",
                                  "category": "WATER_BOTTLES",
                                  "location": "CANTEEN",
                                  "lostDate": "2026-12-09T12:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isCreated())
                .andReturn();
        String lost2Id = objectMapper.readTree(lost2Res.getResponse().getContentAsString()).get("id").asText();

        MvcResult found2Res = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Blue Metal Bottle",
                                  "description": "Blue insulated water bottle with base dent.",
                                  "category": "WATER_BOTTLES",
                                  "location": "CANTEEN",
                                  "foundDate": "2026-12-10T12:00:00"
                                }
                                """))
                        .file(pngPart("image", "bottle.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String found2Id = objectMapper.readTree(found2Res.getResponse().getContentAsString()).get("id").asText();

        // Finder now has 5 + 5 = 10 points from 2 found items
        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(10);

        MvcResult req2Res = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "There is a small dent on the bottom and a sticker inside the cap."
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

        // Handover only -> NOT completed yet -> still 10 points!
        mockMvc.perform(put("/api/requests/" + req2Id + "/confirm-handover")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(10);
        assertThat(userRepository.findById(lostUserId).orElseThrow().getTotalPoints()).isEqualTo(0);

        // Receipt confirmed -> COMPLETED -> finder receives +25 (total 35); claimant remains at 0!
        mockMvc.perform(put("/api/requests/" + req2Id + "/confirm-receipt")
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/points/me").header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(35))
                .andExpect(jsonPath("$.transactions", hasSize(3)));

        mockMvc.perform(get("/api/points/me").header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPoints").value(0))
                .andExpect(jsonPath("$.transactions", hasSize(0)));

        // Duplicate API calls & direct duplicate service invocation do NOT award extra points
        mockMvc.perform(put("/api/requests/" + req2Id + "/confirm-receipt")
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/requests/" + req2Id + "/confirm-handover")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isBadRequest());

        var completedReq = itemRequestRepository.findById(req2Id).orElseThrow();
        var completedFound = foundItemRepository.findById(found2Id).orElseThrow();
        pointsService.awardReturnCompleted(completedReq, completedFound, null);

        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(35);
        assertThat(pointTransactionRepository.findByUserIdOrderByCreatedAtDesc(finderId)).hasSize(3);
        assertThat(userRepository.findById(lostUserId).orElseThrow().getTotalPoints()).isEqualTo(0);
        assertThat(pointTransactionRepository.findByUserIdOrderByCreatedAtDesc(lostUserId)).isEmpty();
    }

    @Test
    void qrHandoverGenerationExpirySingleUseAndAuthorization() throws Exception {
        JsonNode lostUser = registerUser("QR Lost User", "qr.lost@traceback.edu", "9800000101", "QrPass123!");
        JsonNode finderUser = registerUser("QR Finder User", "qr.finder@traceback.edu", "9800000102", "QrPass123!");
        JsonNode thirdUser = registerUser("QR Third User", "qr.third@traceback.edu", "9800000103", "QrPass123!");

        String lostToken = lostUser.get("token").asText();
        String lostUserId = lostUser.get("userId").asText();
        String finderToken = finderUser.get("token").asText();
        String finderId = finderUser.get("userId").asText();
        String thirdToken = thirdUser.get("token").asText();

        // Lost item reported
        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Sony WH-1000XM5 Headphones",
                                  "description": "Black over-ear wireless headphones in matte gray case",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "lostDate": "2026-12-09T10:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isCreated())
                .andReturn();
        String lostId = objectMapper.readTree(lostRes.getResponse().getContentAsString()).get("id").asText();

        // Found item reported (+5 points for finder)
        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Sony WH1000XM5 Headphones",
                                  "description": "Over-ear black headphones inside gray fabric carrying case",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-10T10:00:00"
                                }
                                """))
                        .file(pngPart("image", "headphones.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andReturn();
        String foundId = objectMapper.readTree(foundRes.getResponse().getContentAsString()).get("id").asText();

        // Claimant creates request
        MvcResult reqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Has a small silver initials tag zipped inside the pouch."
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("id").asText();

        // Cannot generate QR before acceptance
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isBadRequest());

        // Verify ownership and accept
        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true,\"remarks\":\"Confirmed silver tag\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/accept")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk());

        // Non-finder (claimant or unrelated user) cannot generate QR
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + thirdToken))
                .andExpect(status().isForbidden());

        // Finder generates QR token
        MvcResult qrRes = mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value(reqId))
                .andExpect(jsonPath("$.qrPayload").value(notNullValue()))
                .andExpect(jsonPath("$.ttlSeconds").value(greaterThanOrEqualTo(60)))
                .andReturn();
        String qrPayload = objectMapper.readTree(qrRes.getResponse().getContentAsString()).get("qrPayload").asText();

        // Finder or third party cannot scan/verify QR (claimant only)
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                        .header("Authorization", "Bearer " + thirdToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isForbidden());

        // Tampered or mismatched request QR fails
        mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"TBQR:invalid:token\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/requests/different-req-id/qr-verify")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isBadRequest());

        // Expired QR fails
        var storedReq = itemRequestRepository.findById(reqId).orElseThrow();
        storedReq.setQrTokenExpiresAt(LocalDateTime.now().minusMinutes(1));
        itemRequestRepository.save(storedReq);

        mockMvc.perform(post("/api/requests/" + reqId + "/qr-verify")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"qrPayload\":\"" + qrPayload + "\"}"))
                .andExpect(status().isBadRequest());

        // Finder regenerates a fresh QR token
        MvcResult qrRes2 = mockMvc.perform(post("/api/requests/" + reqId + "/qr-token")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andReturn();
        String freshQrPayload = objectMapper.readTree(qrRes2.getResponse().getContentAsString()).get("qrPayload").asText();

        // Claimant verifies QR via general endpoint -> COMPLETED, RETURNED, CLOSED, +25 points to finder only
        mockMvc.perform(post("/api/requests/qr-verify")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + reqId + "\",\"qrPayload\":\"" + freshQrPayload + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.finderHandoverConfirmed").value(true))
                .andExpect(jsonPath("$.claimantReceiptConfirmed").value(true));

        assertThat(foundItemRepository.findById(foundId).orElseThrow().getStatus()).isEqualTo("RETURNED");
        assertThat(lostReportRepository.findById(lostId).orElseThrow().getStatus()).isEqualTo("CLOSED");
        assertThat(userRepository.findById(finderId).orElseThrow().getTotalPoints()).isEqualTo(30);
        assertThat(userRepository.findById(lostUserId).orElseThrow().getTotalPoints()).isEqualTo(0);

        // Single-use check: scanning again fails
        mockMvc.perform(post("/api/requests/qr-verify")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + reqId + "\",\"qrPayload\":\"" + freshQrPayload + "\"}"))
                .andExpect(status().isBadRequest());
    }
}
