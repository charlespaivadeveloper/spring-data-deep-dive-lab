package com.lab.springdata.infrastructure.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
import java.util.Optional;

/**
 * HTTP request binding object for the QueryDSL scrolling endpoint.
 *
 * <h2>Story</h2>
 * <p>Spring MVC can bind all query parameters of a {@code GET} request to a single record
 * via {@code @ModelAttribute}, replacing a list of individual {@code @RequestParam}
 * parameters with one expressive type. This record plays that role for
 * {@link TransacaoController#pesquisarComQuerydsl}.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li>{@code contaId} is intentionally absent — it is a path variable, not a query
 *       parameter, so it stays as {@code @PathVariable} in the controller.</li>
 *   <li>{@code size} defaults to {@code 20} when the query parameter is absent (null).
 *       Values outside {@code [1, 100]} are rejected by Bean Validation before the
 *       service is reached.</li>
 *   <li>All filter fields are optional ({@code null} when absent from the request).</li>
 * </ul>
 *
 * @param categoria        optional case-insensitive category filter
 * @param valorMinimoCents optional minimum amount in cents, inclusive
 * @param dataInicio       optional ISO-8601 lower bound on {@code criadoEm}, inclusive
 * @param size             page size; defaults to {@code 20}; must be between 1 and 100
 */
public record FiltroExtratoRequest(String categoria, Long valorMinimoCents, Instant dataInicio, @Positive @Max(100) Integer size) {
    public FiltroExtratoRequest {
        size = Optional.ofNullable(size).orElse(20);
    }
}
