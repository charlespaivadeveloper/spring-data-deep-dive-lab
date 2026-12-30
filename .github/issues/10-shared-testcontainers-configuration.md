---
title: "Extract Testcontainers setup into shared @TestConfiguration to avoid per-test container startup"
labels: enhancement, educational, testing, developer-experience
---

## Problem

`ScrollingComparisonIT` declares its own `PostgreSQLContainer` as a static field. As the test suite
grows (from Issues #1–#9), each new IT class will declare its own container, causing multiple
sequential container starts and significant test suite latency.

Spring Boot 3.1+ supports a reusable test container approach via `@TestConfiguration` and
Spring's application context cache.

## Educational Value

- `@TestConfiguration` with a `@Bean` returning a `PostgreSQLContainer` and `@ServiceConnection`
- How multiple `@SpringBootTest` classes share a single container lifecycle via Spring's context cache
- `spring.testcontainers.reuse.enable=true` in `.testcontainers.properties` for even faster local
  iteration (container not stopped between Maven runs if already running)
- Trade-off: shared state means `@BeforeEach` data cleanup is essential (already practiced)

## Acceptance Criteria

- [ ] New class `src/test/java/com/lab/springdata/config/PostgresTestContainerConfig.java` annotated `@TestConfiguration`
- [ ] `PostgresTestContainerConfig` declares a `@Bean @ServiceConnection PostgreSQLContainer<?>`
- [ ] `ScrollingComparisonIT` removes its own static container field and imports `PostgresTestContainerConfig` via `@Import`
- [ ] Any new IT tests from other issues also import `PostgresTestContainerConfig` rather than declaring their own containers
- [ ] `src/test/resources/.testcontainers.properties` created with `testcontainers.reuse.enable=true` and explanatory comment
- [ ] CLAUDE.md "Testing Strategy" section updated to describe the shared container setup

## Notes

The Spring context cache key includes the `@Import`-ed configurations. All IT tests that import
`PostgresTestContainerConfig` share the same Spring context (and container), provided they also
share the same `@SpringBootTest` configuration. Any test that customizes the context (e.g., with
`@TestPropertySource`) gets a separate context and a separate container.
