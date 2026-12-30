Tear down and restart the local PostgreSQL container with a clean data volume. Flyway re-applies all migrations on next application start.

```bash
docker compose down -v && docker compose up -d
```

The `-v` flag removes the named data volume, giving a completely clean slate.

**When to use:**
- After a failed or partial Flyway migration
- When you want to test migrations from scratch
- When the database is in an inconsistent state

**Note:** This does NOT affect integration tests — `ScrollingComparisonIT` manages its own Testcontainers PostgreSQL container and is completely independent of the Docker Compose database.

**Verify the container is healthy after restart:**
```bash
docker compose ps
```
