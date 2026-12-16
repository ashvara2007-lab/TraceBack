package com.traceback.traceback.config;

import com.traceback.traceback.model.FoundItem;
import com.traceback.traceback.model.ItemCategory;
import com.traceback.traceback.model.ItemMatch;
import com.traceback.traceback.model.ItemRequest;
import com.traceback.traceback.model.LostReport;
import com.traceback.traceback.model.Notification;
import com.traceback.traceback.model.PointTransaction;
import com.traceback.traceback.model.User;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;

import java.util.List;

@Configuration
public class MongoConfig {

    private static final Logger log = LoggerFactory.getLogger(MongoConfig.class);

    @Bean
    public MongoCustomConversions mongoCustomConversions() {
        return new MongoCustomConversions(List.of(new StringToItemCategoryConverter()));
    }

    @Bean
    public ApplicationRunner ensureMongoUniqueIndexes(ObjectProvider<MongoTemplate> mongoTemplateProvider) {
        return args -> {
            MongoTemplate mongoTemplate = mongoTemplateProvider.getIfAvailable();
            if (mongoTemplate == null) {
                return;
            }

            ensureUniqueIndexSafely(mongoTemplate, User.class, "users",
                    new Index().named("unique_user_email").on("email", Sort.Direction.ASC).unique(),
                    "email");

            ensureUniqueIndexSafely(mongoTemplate, User.class, "users",
                    new Index().named("unique_user_phone")
                            .on("phoneNumber", Sort.Direction.ASC)
                            .unique()
                            .partial(PartialIndexFilter.of(Criteria.where("phoneNumber").type(2))),
                    "phoneNumber");

            ensureUniqueIndexSafely(mongoTemplate, User.class, "users",
                    new Index().named("unique_user_google_subject")
                            .on("googleSubject", Sort.Direction.ASC)
                            .unique()
                            .partial(PartialIndexFilter.of(Criteria.where("googleSubject").type(2))),
                    "googleSubject");

            ensureUniqueIndexSafely(mongoTemplate, PointTransaction.class, "pointTransactions",
                    new Index()
                            .named("unique_user_action_ref")
                            .on("userId", Sort.Direction.ASC)
                            .on("actionType", Sort.Direction.ASC)
                            .on("referenceId", Sort.Direction.ASC)
                            .unique(),
                    "userId", "actionType", "referenceId");

            ensureUniqueIndexSafely(mongoTemplate, ItemMatch.class, "itemMatches",
                    new Index()
                            .named("lost_found_pair_idx")
                            .on("lostReportId", Sort.Direction.ASC)
                            .on("foundItemId", Sort.Direction.ASC)
                            .unique(),
                    "lostReportId", "foundItemId");

            ensureUniqueIndexSafely(mongoTemplate, ItemRequest.class, "itemRequests",
                    new Index()
                            .named("unique_lost_found_request")
                            .on("lostReportId", Sort.Direction.ASC)
                            .on("foundItemId", Sort.Direction.ASC)
                            .unique(),
                    "lostReportId", "foundItemId");

            // Query performance indexes (non-unique)
            mongoTemplate.indexOps(LostReport.class).createIndex(
                    new Index().named("lost_status_archived_date")
                            .on("status", Sort.Direction.ASC)
                            .on("archived", Sort.Direction.ASC)
                            .on("lostDate", Sort.Direction.DESC)
            );
            mongoTemplate.indexOps(LostReport.class).createIndex(
                    new Index().named("lost_user_idx").on("userId", Sort.Direction.ASC)
            );
            mongoTemplate.indexOps(FoundItem.class).createIndex(
                    new Index().named("found_status_archived_date")
                            .on("status", Sort.Direction.ASC)
                            .on("archived", Sort.Direction.ASC)
                            .on("foundDate", Sort.Direction.DESC)
            );
            mongoTemplate.indexOps(FoundItem.class).createIndex(
                    new Index().named("found_user_idx").on("userId", Sort.Direction.ASC)
            );
            mongoTemplate.indexOps(ItemMatch.class).createIndex(
                    new Index().named("match_owner_score_idx")
                            .on("lostOwnerId", Sort.Direction.ASC)
                            .on("matchScore", Sort.Direction.DESC)
            );
            mongoTemplate.indexOps(ItemRequest.class).createIndex(
                    new Index().named("request_claimant_idx").on("claimantId", Sort.Direction.ASC)
            );
            mongoTemplate.indexOps(ItemRequest.class).createIndex(
                    new Index().named("request_finder_status_idx")
                            .on("finderId", Sort.Direction.ASC)
                            .on("status", Sort.Direction.ASC)
            );
            mongoTemplate.indexOps(Notification.class).createIndex(
                    new Index().named("notif_recipient_created_idx")
                            .on("recipientId", Sort.Direction.ASC)
                            .on("createdAt", Sort.Direction.DESC)
            );
        };
    }

    private void ensureUniqueIndexSafely(
            MongoTemplate mongoTemplate,
            Class<?> entityClass,
            String collectionName,
            Index index,
            String... keyFields
    ) {
        try {
            if (hasExistingDuplicates(mongoTemplate, collectionName, keyFields)) {
                log.warn("Skipped creating unique index '{}' on '{}' because duplicate values already exist for fields {}",
                        index.getIndexOptions().getString("name"), collectionName, List.of(keyFields));
                return;
            }
            mongoTemplate.indexOps(entityClass).createIndex(index);
        } catch (Exception ex) {
            log.warn("Could not ensure unique index on '{}': {}", collectionName, ex.getMessage());
        }
    }

    private boolean hasExistingDuplicates(MongoTemplate mongoTemplate, String collectionName, String... keyFields) {
        if (!mongoTemplate.collectionExists(collectionName) || keyFields.length == 0) {
            return false;
        }
        Criteria[] nonNullCriteria = new Criteria[keyFields.length];
        for (int i = 0; i < keyFields.length; i++) {
            nonNullCriteria[i] = Criteria.where(keyFields[i]).ne(null);
        }
        Aggregation agg = Aggregation.newAggregation(
                Aggregation.match(new Criteria().andOperator(nonNullCriteria)),
                Aggregation.group(keyFields).count().as("cnt"),
                Aggregation.match(Criteria.where("cnt").gt(1)),
                Aggregation.limit(1)
        );
        return !mongoTemplate.aggregate(agg, collectionName, Document.class).getMappedResults().isEmpty();
    }

    @ReadingConverter
    static class StringToItemCategoryConverter implements Converter<String, ItemCategory> {
        @Override
        public ItemCategory convert(String source) {
            if (source == null || source.isBlank()) {
                return null;
            }
            try {
                return ItemCategory.fromValue(source);
            } catch (IllegalArgumentException ignored) {
                return ItemCategory.OTHER;
            }
        }
    }
}
