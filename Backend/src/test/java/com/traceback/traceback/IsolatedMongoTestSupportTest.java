package com.traceback.traceback;

import com.mongodb.client.MongoDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IsolatedMongoTestSupportTest {

    @Test
    void rejectsNonIsolatedDatabaseCleanup() {
        MongoTemplate prodTemplate = mock(MongoTemplate.class);
        MongoDatabase prodDb = mock(MongoDatabase.class);
        when(prodTemplate.getDb()).thenReturn(prodDb);
        when(prodDb.getName()).thenReturn("TraceBack");

        assertThatThrownBy(() -> IsolatedMongoTestSupport.assertIsolatedTestDatabase(prodTemplate))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Refusing");
    }

    @Test
    void refusesAtlasFallbackWhenDockerTestcontainersUnavailable() {
        boolean dockerAvailable = org.testcontainers.DockerClientFactory.instance().isDockerAvailable();
        if (!dockerAvailable) {
            DynamicPropertyRegistry registry = mock(DynamicPropertyRegistry.class);
            assertThatThrownBy(() -> IsolatedMongoTestSupport.configureIsolatedMongo(registry))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Refusing to fall back to shared MongoDB Atlas");
        }
    }
}
