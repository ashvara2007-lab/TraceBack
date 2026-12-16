package com.traceback.traceback;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Requires a dedicated, isolated Testcontainers MongoDB instance for integration tests.
 * Never falls back to a shared or production MongoDB Atlas cluster.
 */
public abstract class IsolatedMongoTestSupport {

    private static final MongoDBContainer MONGO_CONTAINER = startIsolatedContainerIfAvailable();

    private static MongoDBContainer startIsolatedContainerIfAvailable() {
        try {
            if (!DockerClientFactory.instance().isDockerAvailable()) {
                return null;
            }
            MongoDBContainer container = new MongoDBContainer("mongo:8.0");
            container.start();
            return container;
        } catch (Throwable ex) {
            return null;
        }
    }

    @DynamicPropertySource
    static void configureIsolatedMongo(DynamicPropertyRegistry registry) {
        if (MONGO_CONTAINER == null || !MONGO_CONTAINER.isRunning()) {
            throw new IllegalStateException(
                    "Isolated MongoDB Testcontainers instance is unavailable (Docker not running). "
                            + "Refusing to fall back to shared MongoDB Atlas."
            );
        }
        registry.add("spring.mongodb.uri", MONGO_CONTAINER::getConnectionString);
        registry.add("spring.mongodb.database", () -> "TraceBack_IsolatedTest");
        registry.add("spring.config.import", () -> "");
        registry.add("jwt.secret", () -> "isolated-test-only-hmac-secret-key-minimum-32-bytes");
    }

    protected static void assertIsolatedTestDatabase(MongoTemplate mongoTemplate) {
        if (mongoTemplate == null) {
            return;
        }
        if (MONGO_CONTAINER == null || !MONGO_CONTAINER.isRunning()) {
            throw new IllegalStateException(
                    "Refusing to run integration cleanup without an active isolated Testcontainers MongoDB instance."
            );
        }
        String dbName = mongoTemplate.getDb().getName();
        if (!"TraceBack_IsolatedTest".equals(dbName)) {
            throw new IllegalStateException(
                    "Refusing to delete data from non-isolated MongoDB database '" + dbName + "'."
            );
        }
    }
}
