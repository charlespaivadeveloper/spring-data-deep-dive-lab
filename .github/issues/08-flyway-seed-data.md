---
title: "Add Flyway repeatable migration with seed data for local manual exploration"
labels: enhancement, developer-experience, educational
---

## Problem

After `docker compose up -d` and `mvn spring-boot:run`, the `transacoes` table is empty. A developer
trying to explore the API manually with `curl` or a REST client must insert rows manually. This
friction discourages exploration and defeats the educational purpose of the lab.

## Educational Value

- Flyway repeatable migrations (`R__` prefix) vs. versioned (`V__` prefix): repeatable migrations
  re-run when their checksum changes, making them ideal for dev seed data
- `generate_series()` in PostgreSQL for bulk data generation
- Spring Boot profile-based Flyway locations for separating dev seed from prod migrations

## Acceptance Criteria

- [ ] New migration `src/main/resources/db/migration/R__seed_dev_data.sql` inserting 1,000 rows across 3 fixed `conta_id` UUIDs with varied `categoria` (PIX, TED, DOC) and `valor_cents`
- [ ] Uses `ON CONFLICT DO NOTHING` or equivalent to make the migration idempotent on re-run
- [ ] `spring.flyway.locations` split: `dev` profile loads `classpath:db/migration,classpath:db/seed`; prod loads only `classpath:db/migration`
- [ ] README updated with the 3 fixed `conta_id` values and curl examples for each endpoint
- [ ] CLAUDE.md Quick Start section updated with the fixed UUIDs

## Notes

Repeatable migrations must have a stable filename — changing the name creates a new entry in the
Flyway history table. The `R__` prefix causes Flyway to re-apply the script whenever its checksum
changes. Document this behaviour explicitly in the migration file header comment.
