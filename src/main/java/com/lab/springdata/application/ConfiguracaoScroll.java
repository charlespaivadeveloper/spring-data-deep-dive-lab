package com.lab.springdata.application;

import java.util.Objects;
import org.springframework.data.domain.ScrollPosition;

/**
 * Value Object that encapsulates scroll configuration for a single page request.
 *
 * <h2>Story</h2>
 * <p>Every paginated query needs to know two things beyond the filter criteria: where
 * to resume (the cursor) and how many rows to fetch (the batch size). Bundling these
 * into a single object makes the service signature expressive—a caller passes
 * <em>what to find</em> ({@link com.lab.springdata.domain.FiltroExtrato}) and
 * <em>how to page</em> ({@code ConfiguracaoScroll})—and owns the responsibility for
 * enforcing the maximum batch size in one place.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li>{@code tamanhoLote} is clamped to {@value #TAMANHO_MAXIMO} in the compact
 *       constructor, regardless of what the caller supplies. This is the defence-in-depth
 *       complement to the HTTP-layer {@code @Max(100)} constraint.</li>
 *   <li>Use {@link #inicial(int)} to start at the first page. To advance, obtain the next
 *       cursor from {@link org.springframework.data.domain.Window#positionAt(int)} and
 *       pass it directly to the full constructor — no cast required.</li>
 *   <li>This record lives in the {@code application} layer because
 *       {@link ScrollPosition} is a Spring Data type that cannot be placed in
 *       the framework-free {@code domain} layer.</li>
 * </ul>
 *
 * @param position    the scroll cursor; must not be {@code null}
 * @param tamanhoLote the number of rows to fetch; clamped to {@value #TAMANHO_MAXIMO}
 *
 * @see com.lab.springdata.domain.FiltroExtrato
 * @see com.lab.springdata.application.ExtratoQuerydslService
 */
public record ConfiguracaoScroll(ScrollPosition position, int tamanhoLote) {
    static final int TAMANHO_MAXIMO = 100;

    public ConfiguracaoScroll {
        Objects.requireNonNull(position, "position é obrigatório");
        tamanhoLote = Math.min(tamanhoLote, TAMANHO_MAXIMO);
    }

    /**
     * Creates a scroll configuration starting at the first page.
     *
     * @param tamanhoLote the number of rows to fetch; clamped to {@value #TAMANHO_MAXIMO}
     * @return a new {@code ConfiguracaoScroll} with a fresh keyset position
     */
    public static ConfiguracaoScroll inicial(int tamanhoLote) {
        return new ConfiguracaoScroll(ScrollPosition.keyset(), tamanhoLote);
    }
}
