package com.lab.springdata.infrastructure.persistence.repository;

import com.lab.springdata.infrastructure.persistence.entity.OutboxEventEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data gateway for the {@code outbox_eventos} table, providing the
 * concurrency-safe event dispatch query at the core of the Transactional Outbox Pattern.
 *
 * <h2>Story</h2>
 * <p>In production, multiple outbox worker instances compete to dispatch pending events.
 * Without a locking strategy, two workers could pick the same event and publish it twice.
 * {@code FOR UPDATE SKIP LOCKED} solves this:
 * <ul>
 *   <li>{@code FOR UPDATE} acquires a row-level write lock on each selected row for the
 *       duration of the calling transaction.</li>
 *   <li>{@code SKIP LOCKED} causes any row already locked by another transaction to be
 *       silently skipped rather than blocking the caller.</li>
 * </ul>
 * <p>The result is that each pending event is dispatched by exactly one worker, with no
 * contention and no blocking between workers.
 *
 * @see com.lab.springdata.infrastructure.persistence.entity.OutboxEventEntity
 */
public interface OutboxRepository extends JpaRepository<OutboxEventEntity, UUID> {

    /**
     * Selects up to {@code limit} pending events, locking each selected row against
     * concurrent workers for the duration of the calling transaction.
     *
     * <h3>Story</h3>
     * <p>The outbox worker calls this method inside a transaction. While the transaction
     * is open, no other worker can select the same rows. After processing each event
     * (publishing to the broker and updating {@code status} to {@code "PROCESSADO"}),
     * the transaction commits and the locks are released automatically.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Returns only rows where {@code status = 'PENDENTE'}.</li>
     *   <li>Results are ordered by {@code criado_em ASC}, ensuring events are dispatched
     *       in arrival order (FIFO within a worker batch).</li>
     *   <li>Rows already locked by another worker's open transaction are silently excluded
     *       ({@code SKIP LOCKED}), so this method never blocks.</li>
     *   <li><strong>Must be called inside an active transaction.</strong> The row-level
     *       locks are held until that transaction commits or rolls back. Calling this
     *       method outside a transaction causes the locks to be released immediately,
     *       defeating the concurrency guarantee.</li>
     *   <li>This is a native SQL query. The column names ({@code status}, {@code criado_em})
     *       must match the DDL in {@code V1__schema_and_indexes.sql}; Hibernate does not
     *       rewrite native queries.</li>
     * </ul>
     *
     * @param limit the maximum number of events to lock and return in one batch;
     *              must be positive; tune to match the downstream broker's throughput
     * @return a list of at most {@code limit} pending {@link OutboxEventEntity} instances,
     *         ordered oldest-first; never {@code null}; may be empty when no events are
     *         pending or all pending rows are locked by concurrent workers
     */
    @Query(
        value = "SELECT * FROM outbox_eventos WHERE status = 'PENDENTE' ORDER BY criado_em ASC LIMIT :limit FOR UPDATE SKIP LOCKED",
        nativeQuery = true
    )
    List<OutboxEventEntity> findPendentesComLock(@Param("limit") int limit);
}
