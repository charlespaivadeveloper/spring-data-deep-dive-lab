# Spring Data Deep Dive Lab

Educational lab exploring Spring Data JPA's Scrolling API, QueryDSL dynamic filtering, and the
Outbox Pattern. Stack: Java 21, Spring Boot 3.4.1, PostgreSQL 16, Flyway, QueryDSL 5.1.0,
Testcontainers, ArchUnit.

---

## Purpose

This lab demonstrates — with working, testable code — the nuanced differences between cursor
strategies available in Spring Data Commons 3.x:

| Strategy | API surface | SQL behaviour |
|---|---|---|
| Offset scrolling | `OffsetScrollPosition` | `OFFSET n` — simple but drifts on concurrent inserts |
| Keyset scrolling | `KeysetScrollPosition` | Stable cursor via `WHERE (criado_em, id) < (?, ?)` |
| WindowIterator | `WindowIterator<T>` | Convenience wrapper that drives keyset pages automatically |
| QueryDSL + Keyset | `QuerydslPredicateExecutor.findBy(…)` | Type-safe dynamic `WHERE` + keyset in one call |

The Outbox pattern entity (`OutboxEventEntity`) and its repository with `FOR UPDATE SKIP LOCKED`
demonstrate reliable event dispatch alongside the read-heavy scrolling use-cases.

---

## Quick Start

### Prerequisites
- Java 21
- Docker (for local dev and integration tests via Testcontainers)
- Maven 3.9+

### 1. Start the development database
```bash
docker compose up -d
```
Container name: `springdata-postgres`. Credentials: `lab/lab`, database: `springdatalab`, port 5432.
Flyway runs on startup and applies `V1__schema_and_indexes.sql`.

### 2. Compile and run all tests
```bash
mvn test
```
Integration tests (`*IT.java`) spin up their own PostgreSQL container automatically via Testcontainers.
The `docker compose` database is NOT used during tests — only for running the application manually.

### 3. Run Q-class generation only (no tests)
```bash
mvn generate-sources
```
Runs `querydsl-apt` via the Maven compiler plugin annotation processor. Generated sources land in
`target/generated-sources/annotations/`. Do NOT commit these files — they are generated artifacts.

### 4. Run the application
```bash
# Default — no seed data
mvn spring-boot:run

# With seed data (dev profile loads R__seed_dev_data.sql via classpath:db/seed)
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```
Requires the Docker Compose database to be up. Hibernate validates the schema (`ddl-auto: validate`).
SQL is logged at DEBUG level and bind parameters at TRACE level.

### 5. Explore the API (after running with the dev profile)

The dev seed inserts 1 000 rows across three fixed accounts:

| Conta | UUID | Rows | Period |
|---|---|---|---|
| Alfa | `a0000001-0000-0000-0000-000000000001` | 334 | last ~30 days |
| Beta | `b0000002-0000-0000-0000-000000000002` | 333 | last ~60 days |
| Gama | `c0000003-0000-0000-0000-000000000003` | 333 | last ~7 days |

```bash
# Offset scrolling — page 1
curl "http://localhost:8080/v1/contas/a0000001-0000-0000-0000-000000000001/transacoes/scroll/offset"

# Keyset traversal — all IDs in one response
curl "http://localhost:8080/v1/contas/a0000001-0000-0000-0000-000000000001/transacoes/scroll/keyset/ids?batchSize=20"

# QueryDSL filtered — PIX above 2 000 cents
curl "http://localhost:8080/v1/contas/a0000001-0000-0000-0000-000000000001/transacoes/scroll/querydsl?categoria=PIX&valorMinimoCents=2000&size=10"

# Backward keyset — replace criadoEm and id with values from the first row of your current page
curl "http://localhost:8080/v1/contas/a0000001-0000-0000-0000-000000000001/transacoes/scroll/keyset/backward?criadoEm=2024-12-15T10:00:00Z&id=42"
```

---

## Architecture

```
com.lab.springdata/
├── application/        — Use-case services; orchestrate repositories; @Transactional lives here
├── domain/             — Pure Java records/value objects; zero framework annotations
└── infrastructure/
    ├── api/            — @RestController; receives HTTP, delegates to services, returns DTOs
    └── persistence/
        ├── entity/     — @Entity classes; never cross the api boundary
        ├── projection/ — Interface projections for keyset scrolling
        └── repository/ — Spring Data interfaces; JpaRepository + QuerydslPredicateExecutor
```

### Layer dependency rules (enforced by ArchUnit)

All rules live in `ArchitectureGovernanceTest` and run on every `mvn test` with zero Docker dependency.

| Rule | What it enforces |
|---|---|
| `semFieldInjection` | No `@Autowired` on fields — constructor injection only |
| `apiNaoDeveExporEntidades` | `api` layer must not import `persistence.entity` — return DTOs only |
| `applicationEDomainNaoDependemDeApi` | `application` and `domain` must not depend on `infrastructure.api` |
| `servicosDevemEstarNaApplicationLayer` | Classes named `*Service` must be in `application` and annotated `@Service` |
| `controladoresDevemEstarNaApiLayer` | Classes named `*Controller` must be in `infrastructure.api` and annotated `@RestController` |
| `repositoriosDevemSerInterfaces` | Classes named `*Repository` must be interfaces — no concrete implementations |
| `applicationNaoRetornaEntidades` | Public methods in `application` must not return `@Entity` types |

---

## Coding Conventions

### Constructor injection only
Every `@Service` and `@RestController` accepts its dependencies through a single constructor with
`private final` fields. The `ArchitectureGovernanceTest` will fail the build if `@Autowired` appears
on any field.

### Entities never leave the persistence layer
Controllers return `TransacaoResumoDto` (a Java record) or `List<Long>`. `TransacaoEntity` is
mapped inside the application layer before the response is built.

### Monetary values as `Long` cents
`valorCents` is stored and transmitted as a `Long` representing integer cents. No floating-point
arithmetic anywhere.

### Timestamps as `Instant`
`criadoEm` is `TIMESTAMPTZ` in Postgres and `Instant` in Java. Always zone-aware.

### Entity optimistic locking
`TransacaoEntity` carries a `@Version Long versao` column. This prevents lost updates and also
demonstrates how `@Version` interacts with batch operations.

### Parameter lists always on a single line
Never break constructor declarations, record component lists, or `new ClassName(...)` calls across
multiple lines — regardless of the number of parameters. This applies to every class and record in
the project.

```java
// WRONG
public record FiltroExtrato(
    UUID contaId,
    String categoria
) {}

// CORRECT
public record FiltroExtrato(UUID contaId, String categoria) {}
```

### Functional programming style
Prefer `Optional`, `Stream`, and method references over imperative `if`/null checks.

- Null guards → `Optional.ofNullable(x).map(...).orElse(...)`
- Negation → `Predicate.not(String::isBlank)` instead of `!x.isBlank()`
- Accumulating predicates → `Stream.of(...).filter(Objects::nonNull).reduce(identity, accumulator, combiner)`
- Iterator traversal → `StreamSupport.stream(Spliterators.spliteratorUnknownSize(iterator, ORDERED), false)`
- Default values in compact constructors → `Optional.ofNullable(field).orElse(default)` instead of `if (field == null) field = default`

---

## Keyset Scrolling — Critical Rules

**Rule 1: The DTO or projection must include every field used in the Sort.**
`TransacaoResumoDto` contains both `id` and `criadoEm` because the sort is
`ORDER BY criado_em DESC, id DESC`. If either field were absent, Spring Data cannot reconstruct the
`KeysetScrollPosition` from the `Window` and will throw a runtime error.

**Rule 2: The sort must be deterministic (stable).**
`criado_em` alone is not stable — multiple rows can share the same timestamp. `id` (BIGSERIAL) is
the tiebreaker. The composite index `idx_transacoes_conta_keyset (conta_id, criado_em DESC, id DESC)`
was designed exactly for this order.

**Rule 3: `ScrollPosition.offset()` and `ScrollPosition.offset(0L)` behave differently.**
`offset()` (no argument) returns the initial position and fetches rows 1–10. `offset(0L)` skips the
first row, fetching rows 2–11. This is demonstrated and asserted in `ScrollingComparisonIT`.

**Rule 4: Offset scrolling drifts on concurrent inserts.**
If a new row is inserted while a client is paginating with offset, it may see a row twice or miss one.
Keyset scrolling is immune to this because it anchors on column values, not a row count.

**Rule 5: QueryDSL dynamic filters are applied before the keyset WHERE clause.**
The `BooleanBuilder` predicates (categoria, valorMinimoCents, dataInicio) are added first, then the
keyset engine appends its own `AND (criado_em, id) < (?, ?)` clause. The composite index covers the
`conta_id` filter; additional filter columns are not indexed by default.

**Rule 6: To advance a QueryDSL keyset page, no cast is needed.**
`Window#positionAt(int)` returns `ScrollPosition`. Pass it directly to `new ConfiguracaoScroll(nextPos, size)` —
`ConfiguracaoScroll.position` is typed as `ScrollPosition`, not `KeysetScrollPosition`. Casting is only
needed inside `ExtratoScrollingService` where `WindowIterator` requires the concrete type.

**Rule 7: The categoria filter uses a functional index — do not revert to `equalsIgnoreCase`.**
The predicate is `UPPER(categoria) = ?` (constant uppercase parameter), which is sargable against
`idx_transacoes_conta_categoria_upper (conta_id, UPPER(categoria))` created in migration `V2`.
Using `equalsIgnoreCase` would generate `UPPER(categoria) = UPPER(?)` (function on both sides),
preventing index use.

**Rule 8: Backward keyset scrolling is direction-transparent in Spring Data Commons 3.4.x.**
`ScrollPosition.backward(keys)` causes Spring Data to invert the `ORDER BY` internally
(`criado_em ASC, id ASC`) and then re-reverse the fetched rows before exposing them in the
`Window`. `Window.getContent()` therefore always delivers elements in the declared forward order
(newest-first) regardless of scroll direction — no manual `.reversed()` is needed in the caller.
To navigate to the previous page, pass the cursor of the **first** element of the current page
(`window.positionAt(0)` cast to `KeysetScrollPosition`), not the last.

---

## QueryDSL Q-Class Generation

The `QTransacaoEntity` class is generated by `querydsl-apt` during the `generate-sources` Maven phase.

- **Source:** `TransacaoEntity` annotated with `@Entity`
- **Output:** `target/generated-sources/annotations/com/lab/springdata/infrastructure/persistence/entity/QTransacaoEntity.java`
- **Trigger:** `mvn generate-sources` or any phase that includes it (`compile`, `test`)
- **IDE setup:** Mark `target/generated-sources/annotations` as a generated sources root

If your IDE shows "Cannot resolve symbol QTransacaoEntity", run `mvn generate-sources` from the terminal.
The class is NOT in `src/` — it lives only in `target/` and must not be committed.

---

## Testing Strategy

### Integration tests (`*IT.java`) — Testcontainers
IT classes use `@SpringBootTest` + `@Import(PostgresTestContainerConfig.class)`. The shared
`@TestConfiguration` declares a single `@Bean @ServiceConnection PostgreSQLContainer<?>` that
Spring Boot auto-configures as the datasource. Flyway runs inside the container. Each test method
resets data in `@BeforeEach`.

**Shared container via Spring context cache:** all IT classes that import only
`PostgresTestContainerConfig` share the same Spring application context — and therefore the same
running container — across test classes in a single Maven run. Adding a new IT class costs zero
extra container startups as long as it uses `@Import(PostgresTestContainerConfig.class)`.

**Reuse across Maven runs (local only):** copy `src/test/resources/.testcontainers.properties`
to `~/.testcontainers.properties` to prevent Testcontainers from stopping the container between
`mvn test` invocations. The next run reuses the already-running container.

```bash
# Run only integration tests
mvn test -Dtest=ScrollingComparisonIT

# Run all tests
mvn clean test
```

### Architecture tests — ArchUnit
`ArchitectureGovernanceTest` uses `@AnalyzeClasses` + `@ArchTest` to enforce:
- No `@Autowired` on fields
- `api` layer does not depend on `entity` layer

```bash
mvn test -Dtest=ArchitectureGovernanceTest
```

---

## REST Endpoints

Base path: `/v1/contas/{contaId}/transacoes`

| Method | Path | Key parameter | Concept demonstrated |
|---|---|---|---|
| GET | `/scroll/offset` | `afterOffset` (optional Long) | OffsetScrollPosition initial vs. skipped |
| GET | `/scroll/keyset/ids` | `batchSize` (default 10) | WindowIterator traversal returning all IDs |
| GET | `/scroll/keyset/backward` | `criadoEm`, `id` (cursor of first row on current page) | Backward KeysetScrollPosition + result reversal |
| GET | `/scroll/querydsl` | `categoria`, `valorMinimoCents`, `dataInicio`, `size` | QueryDSL + KeysetScrollPosition |

---

## Key Files Reference

| File | Role |
|---|---|
| `src/main/java/…/application/ExtratoScrollingService.java` | Offset + keyset + WindowIterator patterns |
| `src/main/java/…/application/ExtratoQuerydslService.java` | QueryDSL BooleanBuilder + keyset |
| `src/main/java/…/infrastructure/api/TransacaoController.java` | REST endpoints, DTO mapping |
| `src/main/java/…/infrastructure/persistence/repository/TransacaoRepository.java` | All scrolling method signatures |
| `src/main/java/…/domain/TransacaoResumoDto.java` | Record DTO — keyset sort fields requirement |
| `src/main/java/…/infrastructure/persistence/projection/TransacaoResumoView.java` | Interface projection alternative |
| `src/main/java/…/infrastructure/persistence/entity/OutboxEventEntity.java` | Outbox pattern entity |
| `src/main/java/…/infrastructure/persistence/repository/OutboxRepository.java` | FOR UPDATE SKIP LOCKED query |
| `src/main/resources/db/migration/V1__schema_and_indexes.sql` | Schema + composite keyset index |
| `src/main/resources/db/migration/V2__functional_index_categoria_upper.sql` | Functional index for sargable UPPER(categoria) filter |
| `src/main/resources/db/seed/R__seed_dev_data.sql` | Repeatable dev seed — 1 000 rows via generate_series(); activated by `dev` profile |
| `src/main/resources/application.yml` | Datasource, Hibernate SQL logging config |
| `src/test/java/…/ScrollingComparisonIT.java` | Testcontainers integration tests |
| `src/test/java/…/ArchitectureGovernanceTest.java` | ArchUnit layer rules |
| `docker-compose.yml` | Local PostgreSQL 16 container |
| `pom.xml` | QueryDSL APT annotation processor wiring |
