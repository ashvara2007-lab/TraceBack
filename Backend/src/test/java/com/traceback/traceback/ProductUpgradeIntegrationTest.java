package com.traceback.traceback;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.Notification;
import com.traceback.traceback.repository.FoundItemRepository;
import com.traceback.traceback.repository.ItemMatchRepository;
import com.traceback.traceback.repository.ItemRequestRepository;
import com.traceback.traceback.repository.LostReportRepository;
import com.traceback.traceback.repository.NotificationRepository;
import com.traceback.traceback.repository.PointTransactionRepository;
import com.traceback.traceback.repository.UserRepository;
import org.bson.Document;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ProductUpgradeIntegrationTest extends IsolatedMongoTestSupport {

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
        itemRequestRepository.deleteAll();
        itemMatchRepository.deleteAll();
        pointTransactionRepository.deleteAll();
        lostReportRepository.deleteAll();
        foundItemRepository.deleteAll();
        userRepository.deleteAll();
        gridFsTemplate.delete(new Query());
        mongoTemplate.dropCollection("counters");
    }

    private JsonNode registerUser(String name, String email, String phone, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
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
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private MockMultipartFile jsonPart(String partName, String json) {
        return new MockMultipartFile(partName, "", MediaType.APPLICATION_JSON_VALUE, json.getBytes(StandardCharsets.UTF_8));
    }

    private MockMultipartFile pngPart(String partName, String filename) {
        return new MockMultipartFile(partName, filename, MediaType.IMAGE_PNG_VALUE, SAMPLE_PNG);
    }

    @Test
    void legacyMongoCategoryRecords_deserializeSafelyIntoCanonicalCategories() throws Exception {
        JsonNode user = registerUser("Legacy Reader", "legacy@traceback.edu", "9800000201", "Pass123!");
        String token = user.get("token").asText();
        String userId = user.get("userId").asText();

        LocalDateTime now = LocalDateTime.now();
        mongoTemplate.insert(new Document()
                .append("complaintNumber", "LOST-9001")
                .append("title", "Brown Leather Wallet")
                .append("description", "Old record stored under legacy category")
                .append("category", "WALLET_AND_PURSE")
                .append("location", "LIBRARY")
                .append("lostDate", now)
                .append("userId", userId)
                .append("userName", "Legacy Reader")
                .append("status", "OPEN")
                .append("archived", false)
                .append("createdAt", now)
                .append("updatedAt", now), "lostReports");

        mongoTemplate.insert(new Document()
                .append("foundNumber", "FOUND-9001")
                .append("title", "Student Campus ID Card")
                .append("description", "Legacy ID_CARDS category record")
                .append("category", "ID_CARDS")
                .append("location", "CANTEEN")
                .append("foundDate", now)
                .append("userId", userId)
                .append("userName", "Legacy Reader")
                .append("status", "AVAILABLE")
                .append("archived", false)
                .append("createdAt", now)
                .append("updatedAt", now), "foundItems");

        assertThat(ItemCategory.fromValue("STATIONERY")).isEqualTo(ItemCategory.BOOKS_AND_NOTES);
        assertThat(ItemCategory.fromValue("FOOTWEAR")).isEqualTo(ItemCategory.CLOTHING);

        mockMvc.perform(get("/api/lost-reports").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].category").value("ACCESSORIES"));

        mockMvc.perform(get("/api/found-items").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].category").value("DOCUMENTS"));
    }

    @Test
    void hybridMatchingSynonymsTyposSearchFiltersAndHandoverSchedule() throws Exception {
        JsonNode lostOwner = registerUser("Riya Lost", "riya@traceback.edu", "9800000301", "Pass123!");
        JsonNode finder = registerUser("Karan Finder", "karan@traceback.edu", "9800000302", "Pass123!");

        String lostToken = lostOwner.get("token").asText();
        String lostUserId = lostOwner.get("userId").asText();
        String finderToken = finder.get("token").asText();

        // Lost item using "earphones" + brand + distinguishingFeatures
        MvcResult lostRes = mockMvc.perform(multipart("/api/lost-reports")
                        .file(jsonPart("report", """
                                {
                                  "title": "Black Wireless Earphones",
                                  "description": "Matte black bluetooth audio gear lost near quiet study area",
                                  "brand": "OnePlus",
                                  "distinguishingFeatures": "Red power button with small scratch",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "lostDate": "2026-12-10T10:00:00"
                                }
                                """))
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isCreated())
                .andReturn();
        String lostId = objectMapper.readTree(lostRes.getResponse().getContentAsString()).get("id").asText();

        // Found item using synonym "Neckband" + typo "Wireles" + "Crimson" color synonym
        MvcResult foundRes = mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "One Plus Wireles Neckband",
                                  "description": "Black wireles neckband found on desk",
                                  "brand": "OnePlus",
                                  "distinguishingFeatures": "Crimson power button",
                                  "category": "ELECTRONICS",
                                  "location": "LIBRARY",
                                  "foundDate": "2026-12-11T11:00:00"
                                }
                                """))
                        .file(pngPart("image", "neckband.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.brand").value("OnePlus"))
                .andReturn();
        String foundId = objectMapper.readTree(foundRes.getResponse().getContentAsString()).get("id").asText();

        // Dissimilar found item that must NOT match
        mockMvc.perform(multipart("/api/found-items")
                        .file(jsonPart("item", """
                                {
                                  "title": "Steel Water Flask",
                                  "description": "Silver insulated flask left at sports complex",
                                  "brand": "Milton",
                                  "category": "WATER_BOTTLES",
                                  "location": "SPORTS_GROUND",
                                  "foundDate": "2026-12-11T12:00:00"
                                }
                                """))
                        .file(pngPart("image", "flask.png"))
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isCreated());

        // Matches endpoint finds only the neckband with confidenceLevel + duplicate notification prevention
        mockMvc.perform(get("/api/matches").header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].foundItemId").value(foundId))
                .andExpect(jsonPath("$[0].matchScore", greaterThanOrEqualTo(60)))
                .andExpect(jsonPath("$[0].confidenceLevel").value(notNullValue()));

        // Trigger second evaluation; still only ONE MATCH_FOUND notification for this pair
        mockMvc.perform(get("/api/matches").header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        List<Notification> matchNotifs = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(lostUserId)
                .stream()
                .filter(n -> "MATCH_FOUND".equals(n.getType()))
                .toList();
        assertThat(matchNotifs).hasSize(1);

        // Dashboard summary exposes unread breakdown for welcome-back UI
        mockMvc.perform(get("/api/dashboard/summary").header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadNotifications").value(1))
                .andExpect(jsonPath("$.unreadMatchNotifications").value(1));

        // Advanced server-side search filtering by brand & category
        mockMvc.perform(get("/api/found-items?q=crimson&brand=OnePlus&category=ELECTRONICS")
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(foundId));

        mockMvc.perform(get("/api/found-items?brand=Milton&sort=title")
                        .header("Authorization", "Bearer " + lostToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].title").value("Steel Water Flask"));

        // Claim -> verify -> accept -> schedule campus handover appointment -> verify timeline fields
        MvcResult reqRes = mockMvc.perform(post("/api/requests")
                        .header("Authorization", "Bearer " + lostToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "lostReportId": "%s",
                                  "foundItemId": "%s",
                                  "ownershipDetails": "Has a tiny scratch next to the red power button."
                                }
                                """.formatted(lostId, foundId)))
                .andExpect(status().isCreated())
                .andReturn();
        String reqId = objectMapper.readTree(reqRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/requests/" + reqId + "/verify-ownership")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verified\":true,\"remarks\":\"Scratch confirmed\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/requests/" + reqId + "/accept")
                        .header("Authorization", "Bearer " + finderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedAt").value(notNullValue()));

        mockMvc.perform(put("/api/requests/" + reqId + "/schedule-handover")
                        .header("Authorization", "Bearer " + finderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "location": "LIBRARY",
                                  "scheduledAt": "2026-12-15T15:30:00",
                                  "notes": "Meet near front helpdesk"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scheduledLocation").value("LIBRARY"))
                .andExpect(jsonPath("$.scheduledNotes").value("Meet near front helpdesk"))
                .andExpect(jsonPath("$.scheduledByName").value("Karan Finder"));
    }

    @Test
    void googleAuthConfigAndUnconfiguredEndpointReturnCleanResponses() throws Exception {
        mockMvc.perform(get("/api/auth/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.googleEnabled").value(false));

        mockMvc.perform(post("/api/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"dummy.jwt.token\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Google Sign-In is not configured on the server yet."));
    }
}
