package com.lab.springdata.application;

import com.lab.springdata.domain.FiltroExtrato;
import com.lab.springdata.domain.TransacaoResumoDto;
import com.lab.springdata.infrastructure.persistence.entity.QTransacaoEntity;
import com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository;
import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.dsl.BooleanExpression;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;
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
 *   <li>All filter fields in {@link FiltroExtrato} are optional. When all are
 *       {@code null}, the query returns all transactions for {@code contaId}.</li>
 *   <li>Filter predicates are applied <em>before</em> the keyset {@code WHERE} clause.
 *       The effective SQL shape is:
 *       <pre>
 *       WHERE conta_id = ?
 *         [AND UPPER(categoria) = ?]
 *         [AND valor_cents &gt;= ?]
 *         [AND criado_em &gt;= ?]
 *         AND (criado_em, id) &lt; (?, ?)
 *       </pre>
 *   </li>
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
     *   <li>The sort is always {@code ORDER BY criado_em DESC, id DESC}, which is
     *       deterministic across timestamp ties and matches the composite keyset index
     *       {@code idx_transacoes_conta_keyset}.</li>
     *   <li>To advance to the next page: call {@link Window#positionAt(int)} on the last
     *       index and pass the resulting {@link org.springframework.data.domain.ScrollPosition}
     *       directly to {@code new ConfiguracaoScroll(nextPos, size)} — no cast required.</li>
     *   <li>The categoria filter is applied as {@code UPPER(categoria) = ?}, which is
     *       sargable against the functional index
     *       {@code idx_transacoes_conta_categoria_upper (conta_id, UPPER(categoria))}
     *       created by migration {@code V2}. The uppercase conversion happens on the Java
     *       side before binding, so the right-hand side is a constant from the planner's
     *       perspective.</li>
     *   <li>The entity-to-DTO mapping ({@code .map(e -> new TransacaoResumoDto(...))})
     *       happens after the keyset positions are materialised inside the entity
     *       {@link Window}. Keyset extraction is therefore unaffected by the DTO
     *       projection.</li>
     *   <li><b>Known limitation:</b> {@code QuerydslPredicateExecutor.findBy} returns
     *       {@code Window<TransacaoEntity>}, which causes Hibernate to load all entity
     *       columns (including {@code versao}) before the {@code .map()} discards the
     *       object. This is a constraint of the {@code QuerydslPredicateExecutor} API;
     *       avoiding it would require abandoning the dynamic {@link BooleanBuilder} in
     *       favour of a static {@code @Query} projection.</li>
     *   <li>The batch size limit ({@value ConfiguracaoScroll#TAMANHO_MAXIMO}) is enforced
     *       by {@link ConfiguracaoScroll}'s compact constructor, not here.</li>
     * </ul>
     *
     * @param filtro    the filter criteria; must not be {@code null}; individual fields
     *                  may be {@code null} to disable that filter dimension
     * @param paginacao the scroll configuration (cursor + batch size); must not be
     *                  {@code null}; use {@link ConfiguracaoScroll#inicial(int)} for
     *                  the first page
     * @return a {@link Window} of at most {@code paginacao.tamanhoLote()} DTOs matching
     *         all active filters, ordered {@code criado_em DESC, id DESC};
     *         never {@code null}; may be empty
     */
    @Transactional(readOnly = true)
    public Window<TransacaoResumoDto> buscarComFiltrosDinamicos(FiltroExtrato filtro, ConfiguracaoScroll paginacao) {
        QTransacaoEntity tx = QTransacaoEntity.transacaoEntity;

        BooleanBuilder predicate = Stream.<BooleanExpression>of(
            tx.contaId.eq(filtro.contaId()),
            Optional.ofNullable(filtro.categoria())
                    .filter(Predicate.not(String::isBlank))
                    .map(c -> tx.categoria.upper().eq(c.toUpperCase()))
                    .orElse(null),
            Optional.ofNullable(filtro.valorMinimoCents())
                    .map(tx.valorCents::goe)
                    .orElse(null),
            Optional.ofNullable(filtro.dataInicio())
                    .map(tx.criadoEm::goe)
                    .orElse(null)
        ).filter(Objects::nonNull)
         .reduce(new BooleanBuilder(), BooleanBuilder::and, (a, b) -> a);

        Sort sort = Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id"));

        return repository.findBy(predicate, query -> query
                .sortBy(sort)
                .limit(paginacao.tamanhoLote())
                .scroll(paginacao.position())
        ).map(e -> new TransacaoResumoDto(e.getId(), e.getCategoria(), e.getValorCents(), e.getCriadoEm()));
    }
}
