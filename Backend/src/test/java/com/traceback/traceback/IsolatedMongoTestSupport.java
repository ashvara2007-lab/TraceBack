package com.traceback.traceback;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Shared integration test support that routes MongoDB connections to an isolated
 * Testcontainers MongoDB instance whenever Docker is available (e.g. GitHub Actions CI),
 * and guards database cleanup against ever touching production data.
 */
public abstract class IsolatedMongoTestSupport {

    private static final boolean DOCKER_AVAILABLE = detectDocker();
    private static final MongoDBContainer MONGO_CONTAINER;

    static {
        if (DOCKER_AVAILABLE) {
            MONGO_CONTAINER = new MongoDBContainer("mongo:8.0");
            MONGO_CONTAINER.start();
        } else {
            MONGO_CONTAINER = null;
        }
    }

    private static boolean detectDocker() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ex) {
            return false;
        }
    }

    @DynamicPropertySource
    static void configureIsolatedMongo(DynamicPropertyRegistry registry) {
        if (MONGO_CONTAINER != null && MONGO_CONTAINER.isRunning()) {
            registry.add("spring.mongodb.uri", MONGO_CONTAINER::getConnectionString);
            registry.add("spring.mongodb.database", () -> "TraceBack_IsolatedTest");
        } else {
            registry.add("spring.mongodb.database", () -> "TraceBack_AuditTest");
        }
    }

    protected static void assertIsolatedTestDatabase(MongoTemplate mongoTemplate) {
        if (mongoTemplate == null) {
            return;
        }
        String dbName = mongoTemplate.getDb().getName();
        if ("TraceBack".equalsIgnoreCase(dbName) || (!dbName.contains("Test") && !dbName.contains("test"))) {
            throw new IllegalStateException(
                    "Refusing to delete data from non-test MongoDB database '" + dbName + "'."
            );
        }
    }
}
