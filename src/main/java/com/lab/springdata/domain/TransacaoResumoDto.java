package com.lab.springdata.domain;

import java.time.Instant;

/**
 * Immutable summary of a financial transaction, used as the scrolling page element
 * returned by the application layer.
 *
 * <h2>Story</h2>
 * <p>The architecture rule states that JPA entities must never cross the persistence layer
 * boundary. When the API needs to return a page of transactions,
 * {@link com.lab.springdata.infrastructure.persistence.entity.TransacaoEntity} is mapped
 * to this record inside the application layer. The record then travels safely to the HTTP
 * response without exposing any JPA machinery.
 *
 * <h2>Specification — keyset constraint</h2>
 * <p>Both {@code id} and {@code criadoEm} <strong>must</strong> be present in this record.
 * The Spring Data keyset engine inspects the last element of a returned
 * {@link org.springframework.data.domain.Window} to reconstruct the next
 * {@link org.springframework.data.domain.KeysetScrollPosition}: it reads the sort key values
 * directly from that element via reflection. If either field is absent,
 * {@link org.springframework.data.domain.Window#positionAt} throws at runtime.
 *
 * <p>The sort used throughout this lab is {@code ORDER BY criado_em DESC, id DESC},
 * which requires both fields to be declared here.
 *
 * @param id         surrogate key; also the keyset tiebreaker (BIGSERIAL, always ascending
 *                   within {@code criadoEm} ties); never {@code null}
 * @param categoria  event category label (e.g., {@code "PIX"}, {@code "TED"})
 * @param valorCents transaction amount in integer cents; callers divide by 100 for display
 * @param criadoEm  zone-aware instant ({@code TIMESTAMPTZ}) the event was recorded;
 *                   required for keyset position extraction; never {@code null}
 *
 * @see com.lab.springdata.infrastructure.persistence.projection.TransacaoResumoView
 * @see com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository
 */
public record TransacaoResumoDto(
    Long id,
    String categoria,
    Long valorCents,
    Instant criadoEm
) {}
