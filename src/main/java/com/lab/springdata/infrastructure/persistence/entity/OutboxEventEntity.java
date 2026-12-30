package com.lab.springdata.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Persistent model for an outbox event—the durable, database-side half of the
 * Transactional Outbox Pattern.
 *
 * <h2>Story</h2>
 * <p>Distributed systems often need to publish a domain event (e.g., "transaction created")
 * to a message broker while also persisting the domain entity. Writing to the database and
 * publishing to the broker are two separate I/O operations—a crash between them leaves the
 * system inconsistent.
 *
 * <p>The Outbox Pattern solves this by writing the event into the <em>same</em> database
 * transaction as the domain entity. A separate relay process (the "outbox worker") reads
 * pending events and publishes them to the broker. Because the status transitions from
 * {@code PENDENTE} to {@code PROCESSADO} only after successful publication, the worker can
 * retry on failure without risk of duplication.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li><b>id</b>: a client-generated {@link UUID}, not a database sequence. The caller is
 *       responsible for uniqueness; {@link UUID#randomUUID()} is the recommended strategy.</li>
 *   <li><b>aggregateId</b>: the identifier of the domain entity that triggered the event.
 *       Used by the consumer for correlation and idempotency checks.</li>
 *   <li><b>payload</b>: the full event data as a JSON string. Stored as {@code TEXT} to
 *       accommodate arbitrarily large events.</li>
 *   <li><b>status</b>: lifecycle state. Expected values are {@code "PENDENTE"} (awaiting
 *       dispatch) and {@code "PROCESSADO"} (dispatched). The outbox worker queries by
 *       {@code status = 'PENDENTE'}.</li>
 *   <li><b>criadoEm</b>: insertion timestamp used by the worker to process events in
 *       arrival order ({@code ORDER BY criado_em ASC}).</li>
 *   <li>No {@code @Version} column is present—concurrency is handled at the query level
 *       via {@code FOR UPDATE SKIP LOCKED} instead of optimistic locking.</li>
 * </ul>
 *
 * @see com.lab.springdata.infrastructure.persistence.repository.OutboxRepository
 */
@Entity
@Table(name = "outbox_eventos")
public class OutboxEventEntity {

    @Id
    private UUID id;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    protected OutboxEventEntity() {}

    /**
     * Creates a new outbox event ready to be persisted alongside the triggering domain entity.
     *
     * <p>All parameters are mandatory; {@code null} values will cause a constraint violation
     * at flush time.
     *
     * @param id          client-generated unique identifier; use {@link UUID#randomUUID()}
     * @param aggregateId identifier of the domain entity that caused the event
     * @param payload     event data serialised as a JSON string; must not be blank
     * @param status      initial lifecycle status; use {@code "PENDENTE"} for a new event
     * @param criadoEm   insertion instant; use {@link Instant#now()} at creation time
     */
    public OutboxEventEntity(UUID id, UUID aggregateId, String payload, String status, Instant criadoEm) {
        this.id = id;
        this.aggregateId = aggregateId;
        this.payload = payload;
        this.status = status;
        this.criadoEm = criadoEm;
    }

    /**
     * @return client-assigned unique event identifier; never {@code null}
     */
    public UUID getId() { return id; }

    /**
     * @return identifier of the domain entity that triggered this event
     */
    public UUID getAggregateId() { return aggregateId; }

    /**
     * @return event data as a JSON string; never {@code null}
     */
    public String getPayload() { return payload; }

    /**
     * @return current lifecycle status ({@code "PENDENTE"} or {@code "PROCESSADO"})
     */
    public String getStatus() { return status; }

    /**
     * @return zone-aware instant ({@code TIMESTAMPTZ}) the event was recorded
     */
    public Instant getCriadoEm() { return criadoEm; }
}
