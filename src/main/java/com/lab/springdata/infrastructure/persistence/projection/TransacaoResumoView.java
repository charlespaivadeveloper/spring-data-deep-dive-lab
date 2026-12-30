package com.lab.springdata.infrastructure.persistence.projection;

import java.time.Instant;

/**
 * Interface projection for keyset scrolling—the Spring Data proxy-based alternative to
 * the record DTO {@link com.lab.springdata.domain.TransacaoResumoDto}.
 *
 * <h2>Story</h2>
 * <p>Spring Data can populate this interface at query time by generating a JDK dynamic
 * proxy. No explicit mapping code is required: the framework matches each getter name to
 * the corresponding entity field via naming convention. This is useful when the entity
 * has many columns but only a subset is needed in the scroll response.
 *
 * <h2>Specification — keyset constraint</h2>
 * <p>The same rule that governs {@link com.lab.springdata.domain.TransacaoResumoDto}
 * applies here: {@link #getId()} and {@link #getCriadoEm()} are mandatory because the
 * sort is {@code ORDER BY criado_em DESC, id DESC}. The Spring Data keyset engine reads
 * the sort key values from the last element of the returned
 * {@link org.springframework.data.domain.Window}; removing either getter causes
 * {@link org.springframework.data.domain.Window#positionAt} to throw at runtime.
 *
 * <h2>Trade-offs vs. record DTO</h2>
 * <ul>
 *   <li><b>Pros:</b> zero mapping code; works as a drop-in return type for derived
 *       query methods without any {@code .map()} call.</li>
 *   <li><b>Cons:</b> JDK proxy overhead per row; requires a Jackson mixin or
 *       {@code @JsonProperty} annotations for JSON serialisation, since proxy getter
 *       names may not map cleanly to desired JSON field names.</li>
 * </ul>
 *
 * @see com.lab.springdata.domain.TransacaoResumoDto
 * @see com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository
 */
public interface TransacaoResumoView {

    /**
     * @return surrogate key; required for keyset tiebreaker ({@code ORDER BY id DESC})
     */
    Long getId();

    /**
     * @return event category label (e.g., {@code "PIX"}, {@code "TED"})
     */
    String getCategoria();

    /**
     * @return transaction amount in integer cents
     */
    Long getValorCents();

    /**
     * @return zone-aware instant ({@code TIMESTAMPTZ}) the event was recorded;
     *         required for keyset position extraction ({@code ORDER BY criado_em DESC})
     */
    Instant getCriadoEm();
}
