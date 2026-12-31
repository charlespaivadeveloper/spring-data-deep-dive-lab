package com.lab.springdata.application;

import com.lab.springdata.domain.TransacaoResumoDto;
import com.lab.springdata.infrastructure.persistence.entity.TransacaoEntity;
import com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository;
import java.util.List;
import java.util.Optional;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.UUID;
import java.util.stream.StreamSupport;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.data.support.WindowIterator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service that demonstrates and compares three scrolling strategies available
 * in Spring Data Commons 3.x: offset scrolling, {@link WindowIterator}-driven keyset
 * traversal, and a manual keyset loop.
 *
 * <h2>Story</h2>
 * <p>A common requirement in fintech systems is to expose a customer's transaction history
 * as a paginated stream that remains stable even under concurrent write load. This service
 * exists to show—with runnable, testable code—the trade-offs between three strategies:
 *
 * <ol>
 *   <li><b>Offset scrolling</b> ({@link #buscarLoteOffsetComoDto}): simplest to implement;
 *       drifts when rows are inserted between pages (phantom read).</li>
 *   <li><b>WindowIterator traversal</b> ({@link #percorrerTudoComKeyset}): convenience
 *       wrapper that drives keyset pages automatically; ideal for batch processing jobs.</li>
 *   <li><b>Manual keyset loop</b> ({@link #contarPorKeysetManual}): explicit page-by-page
 *       traversal; educational—it exposes the cursor-advancement mechanics that
 *       {@code WindowIterator} hides.</li>
 *   <li><b>Backward keyset scrolling</b> ({@link #buscarLoteKeysetBackward}): given the
 *       cursor of the first item on the current page, returns the previous page in
 *       forward (newest-first) order.</li>
 * </ol>
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li>All methods are {@code @Transactional(readOnly = true)}—they never mutate data.</li>
 *   <li>All methods filter strictly by {@code contaId}—a caller cannot observe data
 *       belonging to a different account.</li>
 * </ul>
 *
 * @see ExtratoQuerydslService
 * @see com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository
 */
@Service
public class ExtratoScrollingService {

    private final TransacaoRepository repository;

    public ExtratoScrollingService(TransacaoRepository repository) {
        this.repository = repository;
    }

    /**
     * Returns a single page of at most 10 transactions using <b>offset-based scrolling</b>,
     * mapped to the read-only DTO.
     *
     * <h3>Story</h3>
     * <p>A simple list endpoint lets a UI fetch page 1 ({@code ultimoOffset = null}) or any
     * subsequent page by passing the offset of the last item seen. Easy to implement and
     * reason about, but subject to phantom-read drift: if a new transaction is inserted
     * between two requests, the offset shifts and the client may receive a duplicate row
     * or miss one.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>When {@code ultimoOffset} is {@code null}, delegates to
     *       {@link ScrollPosition#offset()} (no argument), which starts at the beginning
     *       and returns rows 1–10.</li>
     *   <li>When {@code ultimoOffset} is {@code 0L}, delegates to
     *       {@link ScrollPosition#offset(long) ScrollPosition.offset(0L)}, which skips
     *       the first row and returns rows 2–11.
     *       <strong>These two initial positions are not equivalent.</strong>
     *       Demonstrated in {@code ScrollingComparisonIT#offsetInicialVsOffsetZeroDevemDiferirEmUmElemento}.</li>
     *   <li>Returns at most 10 elements. Sort is {@code ORDER BY criado_em DESC}.</li>
     * </ul>
     *
     * @param contaId      the account whose transactions to retrieve; must not be {@code null}
     * @param ultimoOffset {@code null} to start from the first row; any non-null value to
     *                     skip that many rows from the beginning
     * @return a {@link Window} of at most 10 DTOs, ordered newest-first;
     *         {@link Window#isLast()} is {@code true} when no further rows exist
     */
    @Transactional(readOnly = true)
    public Window<TransacaoResumoDto> buscarLoteOffsetComoDto(UUID contaId, Long ultimoOffset) {
        return repository.findFirst10ByContaIdOrderByCriadoEmDesc(
            contaId,
            Optional.ofNullable(ultimoOffset).map(ScrollPosition::offset).orElseGet(ScrollPosition::offset)
        ).map(e -> new TransacaoResumoDto(e.getId(), e.getCategoria(), e.getValorCents(), e.getCriadoEm()));
    }

    /**
     * Traverses <em>all</em> transactions for an account using
     * {@link WindowIterator} driven by keyset pagination, collecting every transaction ID.
     *
     * <h3>Story</h3>
     * <p>Batch jobs—reconciliation, report generation, data export—often need to process
     * every row in a large table without loading it all into memory at once.
     * {@code WindowIterator} wraps the page-by-page keyset traversal behind a standard
     * {@link java.util.Iterator} contract; the caller simply iterates until exhausted,
     * unaware of page boundaries.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Pages are fetched lazily; each {@link java.util.Iterator#next()} call may
     *       trigger a database round-trip when the current window is exhausted.</li>
     *   <li>Sort is {@code ORDER BY criado_em DESC, id DESC}, which is deterministic even
     *       when multiple transactions share the same timestamp.</li>
     *   <li>No duplicates appear even if new transactions are inserted during traversal,
     *       because the keyset cursor anchors on column values, not row counts.</li>
     * </ul>
     *
     * @param contaId     the account to traverse; must not be {@code null}
     * @param tamanhoLote the number of rows to fetch per database round-trip; must be
     *                    positive; tuning this value trades latency for throughput
     * @return a list of every transaction {@code id} for the account, ordered
     *         {@code criado_em DESC, id DESC}; never {@code null}; may be empty
     */
    @Transactional(readOnly = true)
    public List<Long> percorrerTudoComKeyset(UUID contaId, int tamanhoLote) {
        Sort sort = Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id"));
        Limit limit = Limit.of(tamanhoLote);

        return StreamSupport.stream(
            Spliterators.spliteratorUnknownSize(
                WindowIterator.of(pos -> repository.findByContaId(contaId, sort, limit, (KeysetScrollPosition) pos))
                              .startingAt(ScrollPosition.keyset()),
                Spliterator.ORDERED
            ), false
        ).map(TransacaoEntity::getId)
         .toList();
    }

    /**
     * Counts all transactions for an account by manually driving a keyset scrolling loop,
     * without loading all rows into memory.
     *
     * <h3>Story</h3>
     * <p>This method is intentionally written as a "manual keyset loop" to make the
     * cursor-advancement mechanics visible. It is the educational counterpart to
     * {@link #percorrerTudoComKeyset}: both visit every row, but this method exposes the
     * {@link Window#positionAt} / {@link KeysetScrollPosition} machinery that
     * {@code WindowIterator} hides behind the iterator abstraction.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Fetches pages of 10 rows at a time using
     *       {@link com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository#findFirst10ByContaIdOrderByCriadoEmDesc(UUID, KeysetScrollPosition)}.</li>
     *   <li>Loop invariant: each iteration advances the cursor to the last row of the
     *       current window via {@link Window#positionAt(int) window.positionAt(size - 1)}.</li>
     *   <li>Termination: the loop exits when {@link Window#isLast()} is {@code true}
     *       <em>after</em> counting the last window's rows, ensuring the final partial
     *       page is included in the total.</li>
     * </ul>
     *
     * @param contaId the account to count; must not be {@code null}
     * @return the total number of transactions belonging to {@code contaId};
     *         {@code 0} if the account has no transactions
     */
    /**
     * Returns the previous page of transactions by scrolling backward from a given keyset
     * cursor, with results delivered in the expected newest-first order.
     *
     * <h3>Story</h3>
     * <p>A mobile app lets users swipe left to go to the previous page of their statement.
     * This method demonstrates how Spring Data's backward keyset direction enables
     * "previous page" navigation without loading all earlier rows into memory.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Pass the {@link KeysetScrollPosition} of the <em>first</em> element on the
     *       current page (i.e., {@code window.positionAt(0)}). The backward query returns the
     *       {@code LIMIT 10} rows that came just before that cursor in the original forward
     *       order.</li>
     *   <li>Spring Data internally inverts the {@code ORDER BY} to
     *       {@code criado_em ASC, id ASC} when the direction is {@code BACKWARD}, fetches
     *       the rows, and then reverses the result list before exposing it in the
     *       {@link Window}. {@code Window.getContent()} therefore always delivers elements
     *       in the declared forward order (newest-first) — no manual {@code .reversed()} is
     *       needed here.</li>
     *   <li>Returns at most 10 elements. Returns an empty list when the current page is
     *       already the first page (no earlier rows exist).</li>
     * </ul>
     *
     * @param contaId          the account to query; must not be {@code null}
     * @param forwardPosition  keyset position of the first element of the current page;
     *                         obtained via {@code window.positionAt(0)} cast to
     *                         {@link KeysetScrollPosition}; must not be {@code null}
     * @return a list of at most 10 DTOs preceding the cursor, ordered {@code criado_em DESC,
     *         id DESC}; empty when the current page is already the first page
     */
    @Transactional(readOnly = true)
    public List<TransacaoResumoDto> buscarLoteKeysetBackward(UUID contaId, KeysetScrollPosition forwardPosition) {
        Sort sort = Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id"));
        Limit limit = Limit.of(10);

        // Spring Data inverts ORDER BY internally for BACKWARD direction and then re-reverses
        // the result before returning the Window, so getContent() delivers newest-first as usual.
        return repository.findByContaId(
            contaId, sort, limit,
            (KeysetScrollPosition) ScrollPosition.backward(forwardPosition.getKeys())
        ).getContent().stream()
         .map(e -> new TransacaoResumoDto(e.getId(), e.getCategoria(), e.getValorCents(), e.getCriadoEm()))
         .toList();
    }

    /**
     * Counts all transactions for an account by manually driving a keyset scrolling loop,
     * without loading all rows into memory.
     *
     * <h3>Story</h3>
     * <p>This method is intentionally written as a "manual keyset loop" to make the
     * cursor-advancement mechanics visible. It is the educational counterpart to
     * {@link #percorrerTudoComKeyset}: both visit every row, but this method exposes the
     * {@link Window#positionAt} / {@link KeysetScrollPosition} machinery that
     * {@code WindowIterator} hides behind the iterator abstraction.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li>Fetches pages of 10 rows at a time using
     *       {@link com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository#findFirst10ByContaIdOrderByCriadoEmDesc(UUID, KeysetScrollPosition)}.</li>
     *   <li>Loop invariant: each iteration advances the cursor to the last row of the
     *       current window via {@link Window#positionAt(int) window.positionAt(size - 1)}.</li>
     *   <li>Termination: the loop exits when {@link Window#isLast()} is {@code true}
     *       <em>after</em> counting the last window's rows, ensuring the final partial
     *       page is included in the total.</li>
     * </ul>
     *
     * @param contaId the account to count; must not be {@code null}
     * @return the total number of transactions belonging to {@code contaId};
     *         {@code 0} if the account has no transactions
     */
    @Transactional(readOnly = true)
    public int contarPorKeysetManual(UUID contaId) {
        Window<TransacaoEntity> window = repository.findFirst10ByContaIdOrderByCriadoEmDesc(contaId, ScrollPosition.keyset());

        int total = 0;
        while (!window.isEmpty()) {
            total += window.size();
            if (window.isLast()) {
                break;
            }
            KeysetScrollPosition nextPos = (KeysetScrollPosition) window.positionAt(window.size() - 1);
            window = repository.findFirst10ByContaIdOrderByCriadoEmDesc(contaId, nextPos);
        }
        return total;
    }
}
