package com.lab.springdata.infrastructure.api;

import com.lab.springdata.application.ConfiguracaoScroll;
import com.lab.springdata.application.ExtratoQuerydslService;
import com.lab.springdata.application.ExtratoScrollingService;
import com.lab.springdata.domain.FiltroExtrato;
import com.lab.springdata.domain.TransacaoResumoDto;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller that exposes the three scrolling strategies as HTTP endpoints under
 * {@code /v1/contas/{contaId}/transacoes}.
 *
 * <h2>Story</h2>
 * <p>This controller is a thin HTTP adapter: it receives query parameters, delegates to
 * the appropriate application service, and serialises the result to JSON. No business
 * logic lives here; all scrolling, filtering, and mapping decisions are made in
 * {@link ExtratoScrollingService} and {@link ExtratoQuerydslService}.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li>No JPA entity objects are ever returned or referenced in this class (architecture
 *       rule enforced by {@code ArchitectureGovernanceTest}: the {@code api} layer must not
 *       import anything from {@code persistence.entity}).</li>
 *   <li>All endpoints are stateless and read-only—they carry no session state and produce
 *       no side effects.</li>
 *   <li>Path variable {@code contaId} is a {@link UUID}, validated implicitly by Spring's
 *       type conversion; a malformed UUID yields {@code 400 Bad Request}.</li>
 *   <li>All endpoints inject their dependencies through constructor parameters (ArchUnit
 *       rule: no {@code @Autowired} on fields).</li>
 * </ul>
 *
 * @see ExtratoScrollingService
 * @see ExtratoQuerydslService
 */
@Validated
@RestController
@RequestMapping("/v1/contas/{contaId}/transacoes")
public class TransacaoController {

    private final ExtratoScrollingService scrollingService;
    private final ExtratoQuerydslService querydslService;

    public TransacaoController(ExtratoScrollingService scrollingService, ExtratoQuerydslService querydslService) {
        this.scrollingService = scrollingService;
        this.querydslService = querydslService;
    }

    /**
     * {@code GET /v1/contas/{contaId}/transacoes/scroll/offset}
     *
     * <p>Returns one page of at most 10 transactions using <b>offset-based scrolling</b>.
     *
     * <h3>Story</h3>
     * <p>Demonstrates the simplest pagination strategy. The first request omits
     * {@code afterOffset}; subsequent requests pass the offset received in the previous
     * response. Useful for illustrating the phantom-read hazard documented in
     * {@link ExtratoScrollingService#buscarLoteOffsetComoDto}.
     *
     * <h3>Specification</h3>
     * <p>Omitting {@code afterOffset} and passing {@code afterOffset=0} produce different
     * results: the former starts at row 1; the latter skips row 1 and starts at row 2.
     * See {@link ExtratoScrollingService#buscarLoteOffsetComoDto} for the full explanation.
     *
     * @param contaId     the account identifier from the URL path
     * @param afterOffset optional row-offset to skip; omit for the first page;
     *                    pass {@code 0} to observe the off-by-one behaviour relative
     *                    to omitting it entirely
     * @return a JSON array of at most 10 {@link TransacaoResumoDto} objects, ordered
     *         {@code criado_em DESC}; may be empty
     */
    @GetMapping("/scroll/offset")
    public List<TransacaoResumoDto> scrollOffset(
            @PathVariable UUID contaId,
            @RequestParam(required = false) Long afterOffset) {
        return scrollingService.buscarLoteOffsetComoDto(contaId, afterOffset).getContent();
    }

    /**
     * {@code GET /v1/contas/{contaId}/transacoes/scroll/keyset/ids}
     *
     * <p>Traverses <em>all</em> transactions for the account using
     * {@link org.springframework.data.support.WindowIterator} and returns every
     * transaction ID in a single response.
     *
     * <h3>Story</h3>
     * <p>Demonstrates the full-traversal pattern driven by {@code WindowIterator}.
     * The {@code batchSize} parameter controls how many rows are fetched per database
     * round-trip, not how many IDs are returned—the response always contains all IDs.
     * Large accounts will produce large responses; this endpoint is intentionally unbounded
     * to show how {@code WindowIterator} handles arbitrarily deep traversal without
     * loading all rows at once.
     *
     * @param contaId   the account identifier from the URL path
     * @param batchSize the number of rows to load per database round-trip;
     *                  defaults to {@code 10}; must be positive
     * @return a JSON array of every transaction {@code id} for the account, ordered
     *         {@code criado_em DESC, id DESC}; may be empty
     */
    @GetMapping("/scroll/keyset/ids")
    public List<Long> percorrerTodosIdsKeyset(
            @PathVariable UUID contaId,
            @RequestParam(defaultValue = "10") int batchSize) {
        return scrollingService.percorrerTudoComKeyset(contaId, batchSize);
    }

    /**
     * {@code GET /v1/contas/{contaId}/transacoes/scroll/querydsl}
     *
     * <p>Returns one filtered page of transactions using QueryDSL dynamic predicates
     * combined with keyset scrolling.
     *
     * <h3>Story</h3>
     * <p>Provides the most flexible query surface: any combination of {@code categoria},
     * {@code valorMinimoCents}, and {@code dataInicio} can be supplied; absent parameters
     * are silently ignored. This endpoint always starts at page 1 (fresh keyset position).
     * To implement client-side continuation, the caller would need to persist the keyset
     * token between requests—see {@link ExtratoQuerydslService#buscarComFiltrosDinamicos}
     * for the cursor contract.
     *
     * @param contaId the account identifier from the URL path
     * @param request query parameters bound via {@link FiltroExtratoRequest};
     *                all filter fields are optional; {@code size} defaults to {@code 20}
     *                and is rejected above {@code 100} with {@code 400 Bad Request}
     * @return a JSON array of {@link TransacaoResumoDto} objects matching all active filters,
     *         ordered {@code criado_em DESC, id DESC}; may be empty
     */
    /**
     * {@code GET /v1/contas/{contaId}/transacoes/scroll/keyset/backward}
     *
     * <p>Returns the previous page of transactions by scrolling backward from a keyset
     * cursor, using {@link KeysetScrollPosition.Direction#BACKWARD}.
     *
     * <h3>Story</h3>
     * <p>Demonstrates backward keyset navigation—the complement to forward scrolling.
     * Pass the {@code criadoEm} and {@code id} values of the <em>first</em> row on the
     * current forward page; this endpoint returns the page that immediately precedes it.
     *
     * <h3>Specification</h3>
     * <p>Spring Data internally inverts the sort to {@code criado_em ASC, id ASC} when
     * the direction is backward. The result is therefore delivered with the oldest row
     * first; {@link ExtratoScrollingService#buscarLoteKeysetBackward} reverses it before
     * returning, so this endpoint always produces rows in newest-first order.
     *
     * @param contaId   the account identifier from the URL path
     * @param criadoEm  {@code criado_em} value of the first row on the current page
     *                  (ISO-8601 instant, e.g. {@code 2024-01-15T10:00:00Z})
     * @param id        {@code id} of the first row on the current page
     * @return a JSON array of at most 10 {@link TransacaoResumoDto} objects preceding the
     *         cursor, ordered {@code criado_em DESC, id DESC}; empty when the current page
     *         is the first page
     */
    @GetMapping("/scroll/keyset/backward")
    public List<TransacaoResumoDto> scrollKeysetBackward(@PathVariable UUID contaId, @RequestParam Instant criadoEm, @RequestParam Long id) {
        return scrollingService.buscarLoteKeysetBackward(contaId, (KeysetScrollPosition) ScrollPosition.forward(Map.<String, Object>of("criadoEm", criadoEm, "id", id)));
    }

    @GetMapping("/scroll/querydsl")
    public List<TransacaoResumoDto> pesquisarComQuerydsl(
            @PathVariable UUID contaId,
            @Valid @ModelAttribute FiltroExtratoRequest request) {
        return querydslService.buscarComFiltrosDinamicos(
            new FiltroExtrato(contaId, request.categoria(), request.valorMinimoCents(), request.dataInicio()),
            ConfiguracaoScroll.inicial(request.size())
        ).getContent();
    }
}
