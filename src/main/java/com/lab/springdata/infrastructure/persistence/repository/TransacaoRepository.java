package com.lab.springdata.infrastructure.persistence.repository;

import com.lab.springdata.domain.TransacaoResumoDto;
import com.lab.springdata.infrastructure.persistence.entity.TransacaoEntity;
import com.lab.springdata.infrastructure.persistence.projection.TransacaoResumoView;
import java.util.UUID;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.OffsetScrollPosition;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;

/**
 * Spring Data gateway to the {@code transacoes} table.
 *
 * <h2>Story</h2>
 * <p>This interface is the single access point for all transaction queries in the lab.
 * Its method overloads deliberately present every scrolling strategy side-by-side so the
 * reader can compare their signatures, return types, and SQL behaviour without jumping
 * between files.
 *
 * <h2>Scrolling strategies at a glance</h2>
 * <table border="1" summary="Comparison of scrolling methods">
 *   <tr>
 *     <th>Method variant</th>
 *     <th>Position type</th>
 *     <th>Return element</th>
 *     <th>SQL emitted</th>
 *   </tr>
 *   <tr>
 *     <td>{@link #findFirst10ByContaIdOrderByCriadoEmDesc(UUID, OffsetScrollPosition)}</td>
 *     <td>{@code OffsetScrollPosition}</td>
 *     <td>{@code TransacaoEntity}</td>
 *     <td>{@code OFFSET n LIMIT 10}</td>
 *   </tr>
 *   <tr>
 *     <td>{@link #findFirst10ByContaIdOrderByCriadoEmDesc(UUID, KeysetScrollPosition)}</td>
 *     <td>{@code KeysetScrollPosition}</td>
 *     <td>{@code TransacaoEntity}</td>
 *     <td>{@code WHERE (criado_em, id) &lt; (?, ?) LIMIT 10}</td>
 *   </tr>
 *   <tr>
 *     <td>{@link #findByContaId(UUID, Sort, Limit, KeysetScrollPosition)}</td>
 *     <td>{@code KeysetScrollPosition}</td>
 *     <td>{@code TransacaoEntity}</td>
 *     <td>{@code WHERE (criado_em, id) &lt; (?, ?) LIMIT :n}</td>
 *   </tr>
 *   <tr>
 *     <td>{@link #findByContaId(UUID, KeysetScrollPosition, Sort, Limit)}</td>
 *     <td>{@code KeysetScrollPosition}</td>
 *     <td>{@code TransacaoResumoDto}</td>
 *     <td>{@code WHERE (criado_em, id) &lt; (?, ?) LIMIT :n}</td>
 *   </tr>
 *   <tr>
 *     <td>{@link #findFirst10ByContaIdOrderByCriadoEmDescIdDesc(UUID, KeysetScrollPosition)}</td>
 *     <td>{@code KeysetScrollPosition}</td>
 *     <td>{@code TransacaoResumoView}</td>
 *     <td>{@code WHERE (criado_em, id) &lt; (?, ?) LIMIT 10}</td>
 *   </tr>
 * </table>
 *
 * @see com.lab.springdata.application.ExtratoScrollingService
 * @see com.lab.springdata.application.ExtratoQuerydslService
 */
public interface TransacaoRepository
        extends JpaRepository<TransacaoEntity, Long>,
                QuerydslPredicateExecutor<TransacaoEntity> {

    /**
     * Retrieves the first 10 transactions for an account using <b>offset-based scrolling</b>.
     *
     * <h3>Story</h3>
     * <p>Offset scrolling is the simplest pagination strategy but carries a known hazard:
     * if a new transaction is inserted between two requests, the offset shifts and the
     * client may receive a duplicate row or miss one entirely ("phantom read under offset").
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Pass {@link ScrollPosition#offset()} (no argument) for the <em>first</em> page;
     *       returns rows 1–10.</li>
     *   <li>Pass {@link ScrollPosition#offset(long) ScrollPosition.offset(0L)} to skip the
     *       first row; returns rows 2–11.
     *       <strong>These two initial positions are not equivalent.</strong>
     *       Demonstrated in {@code ScrollingComparisonIT#offsetInicialVsOffsetZeroDevemDiferirEmUmElemento}.</li>
     * </ul>
     *
     * @param contaId  the account to query; must not be {@code null}
     * @param position the starting position; use {@link ScrollPosition#offset()} for page 1
     * @return a {@link Window} of at most 10 entities, ordered {@code criado_em DESC};
     *         {@link Window#isLast()} is {@code true} when no further rows exist
     */
    Window<TransacaoEntity> findFirst10ByContaIdOrderByCriadoEmDesc(
        UUID contaId,
        OffsetScrollPosition position
    );

    /**
     * Retrieves the first 10 transactions for an account using <b>keyset-based scrolling</b>
     * (stable cursor pagination).
     *
     * <h3>Story</h3>
     * <p>Unlike offset scrolling, keyset scrolling anchors each page on the actual column
     * values of the last row fetched. Concurrent inserts do not shift the cursor, so the
     * client sees a consistent, non-repeating stream regardless of write activity.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Emits {@code WHERE conta_id = ? AND (criado_em, id) &lt; (?, ?) LIMIT 10}
     *       for pages after the first.</li>
     *   <li>Sort is implicitly {@code ORDER BY criado_em DESC, id DESC}, matching the
     *       composite index {@code idx_transacoes_conta_keyset}.</li>
     *   <li>To advance: call {@link Window#positionAt(int)} on the last index, cast to
     *       {@link KeysetScrollPosition}, and pass to the next call.</li>
     *   <li>Terminate when {@link Window#isLast()} returns {@code true}.</li>
     * </ul>
     *
     * @param contaId  the account to query; must not be {@code null}
     * @param position the cursor; use {@link ScrollPosition#keyset()} for page 1
     * @return a {@link Window} of at most 10 entities; never {@code null}
     */
    Window<TransacaoEntity> findFirst10ByContaIdOrderByCriadoEmDesc(
        UUID contaId,
        KeysetScrollPosition position
    );

    /**
     * Retrieves a dynamically-sized batch of transactions for use with
     * {@link org.springframework.data.support.WindowIterator}.
     *
     * <h3>Story</h3>
     * <p>When the caller needs to traverse <em>all</em> transactions without knowing the
     * total count, {@link org.springframework.data.support.WindowIterator} drives this method
     * automatically, requesting batch after batch until {@link Window#isLast()} is
     * {@code true}. The batch size is a runtime parameter rather than a compile-time
     * constant in the method name.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Parameter order matters: Spring Data matches parameters by type. {@code Sort},
     *       {@code Limit}, and {@code KeysetScrollPosition} must appear in this exact order.</li>
     *   <li>The sort must be deterministic—always include {@code id} as the final tiebreaker
     *       to avoid ambiguous keyset positions on timestamp ties.</li>
     * </ul>
     *
     * @param contaId  the account to query; must not be {@code null}
     * @param sort     ordering criteria; must include {@code criado_em DESC, id DESC}
     * @param limit    maximum number of rows per batch
     * @param position current keyset cursor; use {@link ScrollPosition#keyset()} to start
     * @return a {@link Window} of at most {@code limit} entities
     */
    Window<TransacaoEntity> findByContaId(
        UUID contaId,
        Sort sort,
        Limit limit,
        KeysetScrollPosition position
    );

    /**
     * Retrieves a dynamically-sized batch of transactions projected directly onto
     * {@link TransacaoResumoDto}, avoiding an explicit entity-to-DTO mapping step.
     *
     * <h3>Story</h3>
     * <p>Spring Data supports DTO projections as return types for scrolling queries: the
     * framework invokes the record constructor via reflection at mapping time. This method
     * demonstrates that keyset scrolling and DTO projection are composable without any
     * manual {@code .map()} call.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Parameter order differs from
     *       {@link #findByContaId(UUID, Sort, Limit, KeysetScrollPosition)} so Spring Data
     *       can distinguish the two overloads—both have {@code UUID} as the first parameter;
     *       the return type element is the differentiator.</li>
     *   <li>The DTO record <em>must</em> declare fields for every column referenced in
     *       {@code sort}; otherwise keyset position extraction fails at runtime.</li>
     * </ul>
     *
     * @param contaId  the account to query; must not be {@code null}
     * @param position current keyset cursor; use {@link ScrollPosition#keyset()} to start
     * @param sort     ordering criteria; must match fields declared in {@link TransacaoResumoDto}
     * @param limit    maximum number of rows per batch
     * @return a {@link Window} of at most {@code limit} DTOs; keyset-ready
     */
    Window<TransacaoResumoDto> findByContaId(
        UUID contaId,
        KeysetScrollPosition position,
        Sort sort,
        Limit limit
    );

    /**
     * Retrieves the first 10 transactions for an account projected onto the interface
     * proxy {@link TransacaoResumoView}.
     *
     * <h3>Story</h3>
     * <p>Demonstrates the interface-projection alternative to the record DTO. Spring Data
     * generates a JDK dynamic proxy at startup that implements {@code TransacaoResumoView}
     * by delegating each getter to the matching column value. No separate mapping record
     * is needed.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>The method name encodes both sort columns ({@code criadoEm} and {@code id}) via
     *       the {@code OrderByCriadoEmDescIdDesc} suffix, making the sort deterministic
     *       without a separate {@link Sort} parameter.</li>
     *   <li>{@link TransacaoResumoView} must expose {@code getId()} and {@code getCriadoEm()}
     *       for keyset extraction; removing either breaks {@link Window#positionAt}.</li>
     * </ul>
     *
     * @param contaId  the account to query; must not be {@code null}
     * @param position current keyset cursor; use {@link ScrollPosition#keyset()} to start
     * @return a {@link Window} of at most 10 interface projections
     */
    Window<TransacaoResumoView> findFirst10ByContaIdOrderByCriadoEmDescIdDesc(
        UUID contaId,
        KeysetScrollPosition position
    );
}
