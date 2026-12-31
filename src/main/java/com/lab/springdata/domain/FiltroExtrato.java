package com.lab.springdata.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Value Object that encapsulates the filter criteria for a transaction history query.
 *
 * <h2>Story</h2>
 * <p>A query over transaction history has two distinct concerns: <em>what to find</em>
 * (the filter criteria captured here) and <em>how to page through results</em>
 * (captured by {@link com.lab.springdata.application.ConfiguracaoScroll}).
 * Separating them makes each object smaller, testable in isolation, and reusable
 * across different scrolling strategies.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li>{@code contaId} is the only mandatory field — it is the primary predicate
 *       and is always added to the {@code WHERE} clause regardless of other filters.</li>
 *   <li>All other fields are optional. A {@code null} value means "no filter on this
 *       dimension"; the corresponding predicate is simply omitted from the query.</li>
 *   <li>This record lives in the {@code domain} layer: it has zero framework
 *       dependencies and no annotations.</li>
 * </ul>
 *
 * @param contaId          the account to query; must not be {@code null}
 * @param categoria        optional case-insensitive category filter (e.g., {@code "PIX"});
 *                         blank strings are treated as {@code null} by the service
 * @param valorMinimoCents optional inclusive lower bound on the transaction amount in cents
 * @param dataInicio       optional inclusive lower bound on {@code criadoEm}
 *
 * @see com.lab.springdata.application.ConfiguracaoScroll
 * @see com.lab.springdata.application.ExtratoQuerydslService
 */
public record FiltroExtrato(UUID contaId, String categoria, Long valorMinimoCents, Instant dataInicio) {
    public FiltroExtrato {
        Objects.requireNonNull(contaId, "contaId é obrigatório");
    }
}
