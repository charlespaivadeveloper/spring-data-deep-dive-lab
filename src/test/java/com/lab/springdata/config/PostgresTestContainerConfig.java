package com.lab.springdata.config;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Shared Testcontainers configuration for all integration tests.
 *
 * <h2>Story</h2>
 * <p>Each {@code @SpringBootTest} class that declares its own {@code PostgreSQLContainer}
 * forces a separate container startup — adding 5–10 seconds per class. By extracting the
 * container into a {@code @TestConfiguration} bean, all IT classes that {@code @Import}
 * this configuration share a single Spring application context (and therefore a single
 * container) via Spring's context cache.
 *
 * <h2>How the cache works</h2>
 * <p>Spring caches application contexts by their configuration key, which includes the set
 * of {@code @Import}-ed configurations. All IT classes that import only
 * {@code PostgresTestContainerConfig} and share the same {@code @SpringBootTest} setup will
 * reuse the same context — and the same container — across test methods and classes.
 *
 * <h2>Reuse across Maven runs</h2>
 * <p>Add {@code testcontainers.reuse.enable=true} to {@code ~/.testcontainers.properties}
 * to prevent Testcontainers from stopping the container between Maven invocations. The
 * container is then reused on the next run if still healthy, cutting startup to near-zero.
 * See {@code src/test/resources/.testcontainers.properties} for the template.
 */
@TestConfiguration
public class PostgresTestContainerConfig {

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgresContainer() {
        return new PostgreSQLContainer<>("postgres:16-alpine");
    }
}
