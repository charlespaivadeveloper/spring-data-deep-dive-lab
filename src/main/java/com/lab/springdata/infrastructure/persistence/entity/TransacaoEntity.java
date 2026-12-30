package com.lab.springdata.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * Persistent model for a financial transaction in an account history.
 *
 * <h2>Story</h2>
 * <p>Every payment event—PIX transfer, TED, fee debit—produces one {@code TransacaoEntity}
 * in the {@code transacoes} table. The entity is write-once: after creation it is never
 * modified, which makes it safe to paginate concurrently without offset drift.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li><b>id</b>: assigned by the database (BIGSERIAL). Always {@code null} before the
 *       first {@code save}; never {@code null} after. Acts as the tiebreaker in the
 *       composite keyset sort {@code ORDER BY criado_em DESC, id DESC}.</li>
 *   <li><b>valorCents</b>: amount in integer cents. No floating-point arithmetic is ever
 *       applied; callers must convert at the presentation boundary (e.g., divide by 100).</li>
 *   <li><b>versao</b>: JPA {@code @Version} column for optimistic locking. A concurrent
 *       attempt to update the same row throws
 *       {@link org.springframework.orm.ObjectOptimisticLockingFailureException}.
 *       Also prevents silent lost updates during batch operations.</li>
 *   <li>The no-arg constructor is {@code protected}—only JPA providers call it. Application
 *       code must use {@link #TransacaoEntity(UUID, String, Long, Instant)}.</li>
 * </ul>
 *
 * <h2>Index contract</h2>
 * <p>The composite index {@code idx_transacoes_conta_keyset (conta_id, criado_em DESC, id DESC)}
 * is the structural counterpart to the {@code WHERE (criado_em, id) &lt; (?, ?)} clause
 * emitted by the Spring Data keyset engine. Any change to the sort order in
 * {@link com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository}
 * must be reflected in a new Flyway migration that recreates this index.
 *
 * @see com.lab.springdata.domain.TransacaoResumoDto
 * @see com.lab.springdata.infrastructure.persistence.projection.TransacaoResumoView
 * @see com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository
 */
@Entity
@Table(name = "transacoes")
public class TransacaoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conta_id", nullable = false)
    private UUID contaId;

    @Column(nullable = false, length = 40)
    private String categoria;

    @Column(name = "valor_cents", nullable = false)
    private Long valorCents;

    @Column(name = "criado_em", nullable = false)
    private Instant criadoEm;

    @Version
    @Column(nullable = false)
    private Long versao;

    protected TransacaoEntity() {}

    /**
     * Creates a new unsaved transaction.
     *
     * <p>{@code id} and {@code versao} are intentionally absent—the database assigns them
     * on first {@code INSERT}. Supplying a hand-crafted id would bypass the BIGSERIAL
     * sequence and break the keyset sort guarantee.
     *
     * @param contaId    the owning account; must not be {@code null}
     * @param categoria  event category (e.g., {@code "PIX"}, {@code "TED"}); max 40 chars;
     *                   must not be blank
     * @param valorCents amount in integer cents; must be positive
     * @param criadoEm  instant the event occurred, stored as {@code TIMESTAMPTZ};
     *                   must not be {@code null}
     */
    public TransacaoEntity(UUID contaId, String categoria, Long valorCents, Instant criadoEm) {
        this.contaId = contaId;
        this.categoria = categoria;
        this.valorCents = valorCents;
        this.criadoEm = criadoEm;
    }

    /**
     * @return database-assigned surrogate key; {@code null} until first {@code save}
     */
    public Long getId() { return id; }

    /**
     * @return the account that owns this transaction; never {@code null} after construction
     */
    public UUID getContaId() { return contaId; }

    /**
     * @return payment category label (e.g., {@code "PIX"}, {@code "TED"})
     */
    public String getCategoria() { return categoria; }

    /**
     * @return transaction amount in integer cents; never negative after construction
     */
    public Long getValorCents() { return valorCents; }

    /**
     * @return zone-aware instant ({@code TIMESTAMPTZ}) the event was recorded; never {@code null}
     */
    public Instant getCriadoEm() { return criadoEm; }

    /**
     * @return current optimistic-lock version; managed exclusively by JPA
     */
    public Long getVersao() { return versao; }
}
