---
title: "Implement scheduled Outbox poller with retry count and dead-letter status"
labels: enhancement, educational, outbox-pattern
---

## Problem

`OutboxRepository.findPendentesComLock()` demonstrates the `FOR UPDATE SKIP LOCKED` locking pattern,
but there is no poller that actually processes events. The entity has only a `status` field with no
retry count or dead-letter state, so error-handling semantics are undocumented. The lab shows the
data model for the Outbox pattern but not its operational lifecycle.

## Educational Value

- `@Scheduled` with fixed-delay for advisory polling
- Optimistic retry: increment a `tentativas` counter on failure
- Dead-letter promotion: after N failures, set `status = 'MORTO'`
- Why `FOR UPDATE SKIP LOCKED` is essential when multiple poller instances compete
- `@TransactionalEventListener` as an alternative to direct outbox inserts

## Acceptance Criteria

- [ ] `OutboxEventEntity` gains `tentativas INT NOT NULL DEFAULT 0`; status extended to include `MORTO`
- [ ] New Flyway migration `V2__outbox_tentativas_e_status.sql`
- [ ] New `OutboxPollerService` in `application/` with `@Scheduled(fixedDelayString = "${outbox.poller.delay-ms:5000}")`
- [ ] Poller fetches 10 pending events, simulates processing, promotes failures after 3 attempts to `MORTO`
- [ ] Integration test: insert 15 events, run poller method directly, assert 15 become `PROCESSADO`
- [ ] Integration test: inject failure simulation; assert that after 3 invocations failing events become `MORTO`
- [ ] New partial index `idx_outbox_mortos ON outbox_eventos (criado_em) WHERE status = 'MORTO'` in V2 migration
