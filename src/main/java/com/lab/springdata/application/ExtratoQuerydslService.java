package com.lab.springdata.application;

import com.lab.springdata.domain.TransacaoResumoDto;
import com.lab.springdata.infrastructure.persistence.entity.QTransacaoEntity;
import com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository;
import com.querydsl.core.BooleanBuilder;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service that combines QueryDSL dynamic predicate building with keyset
 * scrolling to support type-safe, filterable transaction queries.
 *
 * <h2>Story</h2>
 * <p>{@link ExtratoScrollingService} handles the case where the caller wants
 * <em>all</em> transactions for an account. This service handles the complementary
 * case: a caller wants a <em>filtered subset</em>—only PIX transactions above a minimum
 * value since a given date—while still benefiting from stable keyset pagination.
 *
 * <p>QueryDSL's {@link BooleanBuilder} accumulates filter predicates at runtime.
 * Any combination of filter parameters is valid; callers do not need a separate
 * repository method per combination.
 *
 * <h2>Specification</h2>
 * <ul>
 *   <li>All filter parameters are optional. When all are {@code null}, the query returns
 *       all transactions for {@code contaId}, ordered and paginated by keyset.</li>
 *   <li>Filter predicates are applied <em>before</em> the keyset {@code WHERE} clause.
 *       The effective SQL shape is:
 *       <pre>
 *       WHERE conta_id = ?
 *         [AND UPPER(categoria) = UPPER(?)]
 *         [AND valor_cents &gt;= ?]
 *         [AND criado_em &gt;= ?]
 *         AND (criado_em, id) &lt; (?, ?)
 *       </pre>
 *   </li>
 *   <li>The {@code contaId} predicate is always mandatory—cross-account queries are
 *       not possible through this service.</li>
 *   <li>The returned {@link Window} elements are {@link TransacaoResumoDto} records.
 *       Entity-to-DTO mapping happens inside this service; callers never receive
 *       {@link com.lab.springdata.infrastructure.persistence.entity.TransacaoEntity}
 *       instances.</li>
 * </ul>
 *
 * @see ExtratoScrollingService
 * @see com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository
 */
@Service
public class ExtratoQuerydslService {

    private final TransacaoRepository repository;

    public ExtratoQuerydslService(TransacaoRepository repository) {
        this.repository = repository;
    }

    /**
     * Executes a filtered, keyset-paginated query over an account's transactions,
     * returning one page as a {@link Window} of DTOs.
     *
     * <h3>Story</h3>
     * <p>A financial dashboard lets users filter their history by payment type, minimum
     * amount, and date range—and still scroll through results without offset drift.
     * This method satisfies that requirement by composing dynamic predicates with the
     * Spring Data keyset engine in a single repository call.
     *
     * <h3>Specification</h3>
     * <ul>
     *   <li><b>categoria</b>: when non-null and non-blank, adds
     *       {@code AND UPPER(categoria) = UPPER(:categoria)} (case-insensitive match via
     *       {@link com.querydsl.core.types.dsl.StringExpression#equalsIgnoreCase}).</li>
     *   <li><b>valorMinimoCents</b>: when non-null, adds
     *       {@code AND valor_cents >= :min} (inclusive lower bound).</li>
     *   <li><b>dataInicio</b>: when non-null, adds
     *       {@code AND criado_em >= :inicio} (inclusive lower bound).</li>
     *   <li>Sort is always {@code ORDER BY criado_em DESC, id DESC}, which is deterministic
     *       across timestamp ties and matches the composite keyset index
     *       {@code idx_transacoes_conta_keyset}.</li>
     *   <li>To advance to the next page: call {@link Window#positionAt(int)} on the last
     *       index, cast to {@link KeysetScrollPosition}, and pass to the next invocation.</li>
     *   <li>The entity-to-DTO mapping ({@code .map(e -> new TransacaoResumoDto(...))})
     *       happens after the keyset positions are materialised inside the entity
     *       {@link Window}. Keyset extraction is therefore unaffected by the DTO
     *       projection.</li>
     * </ul>
     *
     * @param contaId          the account to query; must not be {@code null}
     * @param categoria        optional case-insensitive category filter (e.g., {@code "PIX"});
     *                         {@code null} or blank disables this filter
     * @param valorMinimoCents optional minimum transaction amount in cents (inclusive);
     *                         {@code null} disables this filter
     * @param dataInicio       optional lower bound on {@code criado_em} (inclusive);
     *                         {@code null} disables this filter
     * @param position         the current keyset cursor; use {@link ScrollPosition#keyset()}
     *                         to start at the first page; must not be {@code null}
     * @param tamanhoLote      maximum number of results to return; must be positive
     * @return a {@link Window} of at most {@code tamanhoLote} DTOs matching all active
     *         filters, ordered {@code criado_em DESC, id DESC}; never {@code null};
     *         may be empty
     */
    @Transactional(readOnly = true)
    public Window<TransacaoResumoDto> buscarComFiltrosDinamicos(
            UUID contaId,
            String categoria,
            Long valorMinimoCents,
            Instant dataInicio,
            KeysetScrollPosition position,
            int tamanhoLote
    ) {
        QTransacaoEntity tx = QTransacaoEntity.transacaoEntity;
        BooleanBuilder predicate = new BooleanBuilder();

        // Filtro obrigatório (coberto pelo índice idx_transacoes_conta_keyset)
        predicate.and(tx.contaId.eq(contaId));

        // Filtros opcionais: só entram no WHERE se informados
        if (categoria != null && !categoria.isBlank()) {
            predicate.and(tx.categoria.equalsIgnoreCase(categoria));
        }
        if (valorMinimoCents != null) {
            predicate.and(tx.valorCents.goe(valorMinimoCents));
        }
        if (dataInicio != null) {
            predicate.and(tx.criadoEm.goe(dataInicio));
        }

        Sort sort = Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id"));
        KeysetScrollPosition pos = (position != null) ? position : ScrollPosition.keyset();

        return repository.findBy(predicate, query -> query
                .sortBy(sort)
                .limit(tamanhoLote)
                .scroll(pos)
        ).map(e -> new TransacaoResumoDto(e.getId(), e.getCategoria(), e.getValorCents(), e.getCriadoEm()));
    }
}
