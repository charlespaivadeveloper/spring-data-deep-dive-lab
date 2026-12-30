---
title: "Add EXPLAIN ANALYZE diagnostic endpoint to compare offset vs keyset query plans"
labels: enhancement, educational, observability, database
---

## Problem

The core thesis of this lab — that keyset scrolling is more efficient than offset at large offsets —
is stated in comments but never demonstrated with real query plan output. A developer working through
the lab has no easy way to see the actual execution plans side by side.

## Educational Value

- How `OFFSET n` causes PostgreSQL to scan and discard all preceding rows (cost grows linearly)
- How the keyset `WHERE (criado_em, id) < (?, ?)` hits the composite index directly (constant cost)
- Use of `EntityManager.createNativeQuery()` to run diagnostic SQL from a Spring service
- `EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)` output format and how to interpret it

## Acceptance Criteria

- [ ] New service `QueryPlanService` in `application/` accepting `contaId`, `afterOffset`, `batchSize`
- [ ] Service executes both queries under `EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)` via `EntityManager`
- [ ] New endpoint `GET /v1/contas/{contaId}/transacoes/diagnostic/query-plans?afterOffset=&batchSize=` returning both plans as JSON
- [ ] Endpoint guarded by `@Profile("dev")` or `@ConditionalOnProperty` — cannot be enabled in prod
- [ ] Seed or fixture that inserts ≥10,000 rows to make plan differences visible
- [ ] ArchUnit rule: no class with "Diagnostic" in its name resides outside the `infrastructure` package
