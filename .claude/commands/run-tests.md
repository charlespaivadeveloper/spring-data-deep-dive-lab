Run all tests for the lab (ArchUnit + Testcontainers integration tests). Docker must be running.

```bash
mvn clean test
```

**Prerequisites:** Docker daemon must be running — Testcontainers will pull and start a PostgreSQL 16 container automatically. The `docker compose` database is NOT needed for tests.

**Expected result:** Both `ScrollingComparisonIT` (4 tests) and `ArchitectureGovernanceTest` (2 rules) pass.

**If Testcontainers fails:** Check that Docker is running with `docker ps`. On Windows, ensure Docker Desktop is started.

**Run a single test class:**
```bash
mvn test -Dtest=ScrollingComparisonIT
mvn test -Dtest=ArchitectureGovernanceTest
```
