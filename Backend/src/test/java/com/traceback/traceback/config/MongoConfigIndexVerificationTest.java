package com.traceback.traceback.config;

import com.mongodb.client.MongoCollection;
import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemMatch;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.Notification;
import com.traceback.traceback.model.PointTransaction;
import com.traceback.traceback.model.User;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.index.IndexField;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MongoConfigIndexVerificationTest {

    private final MongoConfig mongoConfig = new MongoConfig();

    @Test
    void throwsWhenExistingDuplicatesPreventUniqueIndexCreation() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.collectionExists("users")).thenReturn(true);

        @SuppressWarnings("unchecked")
        AggregationResults<Document> dupResults = mock(AggregationResults.class);
        when(dupResults.getMappedResults()).thenReturn(List.of(new Document("_id", "dup@campus.edu").append("cnt", 2)));
        when(mongoTemplate.aggregate(any(Aggregation.class), eq("users"), eq(Document.class))).thenReturn(dupResults);

        assertThatThrownBy(() -> mongoConfig.ensureAndVerifyAllIndexes(mongoTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("duplicate values exist")
                .hasMessageContaining("unique_user_email");
    }

    @Test
    void throwsWhenIndexCreationFailsOrPostCheckMissesUniqueConstraint() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.collectionExists(anyString())).thenReturn(false);

        IndexOperations userIndexOps = mock(IndexOperations.class);
        when(mongoTemplate.indexOps(User.class)).thenReturn(userIndexOps);
        when(userIndexOps.getIndexInfo()).thenReturn(List.of(
                // Not unique! Should fail verification
                new IndexInfo(List.of(IndexField.create("email", org.springframework.data.domain.Sort.Direction.ASC)),
                        "unique_user_email", false, false, "")
        ));

        assertThatThrownBy(() -> mongoConfig.ensureAndVerifyAllIndexes(mongoTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("could not be verified");
    }

    @Test
    void succeedsWhenAllUniqueIndexesAreCreatedAndVerified() {
        MongoTemplate mongoTemplate = mock(MongoTemplate.class);
        when(mongoTemplate.collectionExists(anyString())).thenReturn(false);

        IndexOperations userOps = mockOps(mongoTemplate, User.class, List.of(
                uniqueIndex("unique_user_email", "email"),
                uniqueIndex("unique_user_phone", "phoneNumber"),
                uniqueIndex("unique_user_google_subject", "googleSubject")
        ));
        mockOps(mongoTemplate, PointTransaction.class, List.of(
                uniqueIndex("unique_user_action_ref", "userId", "actionType", "referenceId")
        ));
        mockOps(mongoTemplate, ItemMatch.class, List.of(
                uniqueIndex("lost_found_pair_idx", "lostReportId", "foundItemId")
        ));
        mockOps(mongoTemplate, ItemRequest.class, List.of(
                uniqueIndex("unique_lost_found_request", "lostReportId", "foundItemId")
        ));
        mockOps(mongoTemplate, LostReport.class, List.of());
        mockOps(mongoTemplate, FoundItem.class, List.of());
        mockOps(mongoTemplate, Notification.class, List.of());

        assertThatCode(() -> mongoConfig.ensureAndVerifyAllIndexes(mongoTemplate))
                .doesNotThrowAnyException();
        assertThatCode(userOps::getIndexInfo).doesNotThrowAnyException();
    }

    private IndexOperations mockOps(MongoTemplate template, Class<?> cls, List<IndexInfo> infos) {
        IndexOperations ops = mock(IndexOperations.class);
        when(template.indexOps(cls)).thenReturn(ops);
        when(ops.getIndexInfo()).thenReturn(infos);
        return ops;
    }

    private IndexInfo uniqueIndex(String name, String... fields) {
        List<IndexField> indexFields = java.util.Arrays.stream(fields)
                .map(f -> IndexField.create(f, org.springframework.data.domain.Sort.Direction.ASC))
                .toList();
        return new IndexInfo(indexFields, name, true, false, "");
    }
}
