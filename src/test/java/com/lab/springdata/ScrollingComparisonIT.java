package com.lab.springdata;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.springdata.application.ConfiguracaoScroll;
import com.lab.springdata.application.ExtratoQuerydslService;
import com.lab.springdata.application.ExtratoScrollingService;
import com.lab.springdata.domain.FiltroExtrato;
import com.lab.springdata.domain.TransacaoResumoDto;
import com.lab.springdata.infrastructure.persistence.entity.TransacaoEntity;
import com.lab.springdata.infrastructure.persistence.repository.TransacaoRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.KeysetScrollPosition;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.ScrollPosition;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Window;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class ScrollingComparisonIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    TransacaoRepository repository;

    @Autowired
    ExtratoScrollingService scrollingService;

    @Autowired
    ExtratoQuerydslService querydslService;

    private UUID contaId;
    private Instant base;

    /**
     * Dataset padrao: 25 transacoes para contaId.
     *
     * indice i | categoria | valorCents        | criadoEm
     * ---------|-----------|-------------------|-----------------
     * par      | PIX       | 1000 + i*100      | base - (25-i) s
     * impar    | TED       | 1000 + i*100      | base - (25-i) s
     *
     * Destaques uteis em varios testes:
     *   - PIX com valorCents >= 1500 → i par e i >= 5 → i=6,8,10,12,14,16,18,20,22,24 (10 linhas)
     *   - valorCents >= 2000 → i >= 10 → 15 linhas
     *   - criadoEm >= base-10 → i >= 15 → 10 linhas
     *   - PIX e valorCents >= 2000 e criadoEm >= base-10 → i par, i>=10, i>=15 → i=16,18,20,22,24 (5 linhas)
     */
    @BeforeEach
    void setup() {
        repository.deleteAll();
        contaId = UUID.randomUUID();
        base = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        for (int i = 0; i < 25; i++) {
            String categoria = (i % 2 == 0) ? "PIX" : "TED";
            repository.save(new TransacaoEntity(contaId, categoria, 1000L + (i * 100L), base.minusSeconds(25 - i)));
        }
    }

    // --- offset scrolling ---

    @Test
    void offsetInicialVsOffsetZeroDevemDiferirEmUmElemento() {
        Window<TransacaoEntity> inicio = repository.findFirst10ByContaIdOrderByCriadoEmDesc(
            contaId, ScrollPosition.offset()
        );
        Window<TransacaoEntity> pulandoPrimeiro = repository.findFirst10ByContaIdOrderByCriadoEmDesc(
            contaId, ScrollPosition.offset(0L)
        );

        assertThat(inicio.getContent()).hasSize(10);
        assertThat(pulandoPrimeiro.getContent()).hasSize(10);
        assertThat(pulandoPrimeiro.getContent().getFirst().getId())
            .isEqualTo(inicio.getContent().get(1).getId());
    }

    // --- keyset traversal ---

    @Test
    void windowIteratorComKeysetDevePercorrerTodosOs25Registros() {
        List<Long> ids = scrollingService.percorrerTudoComKeyset(contaId, 7);
        assertThat(ids).hasSize(25);
        assertThat(ids).doesNotHaveDuplicates();
    }

    @Test
    void keysetManualDeveContarTodosOs25Registros() {
        int total = scrollingService.contarPorKeysetManual(contaId);
        assertThat(total).isEqualTo(25);
    }

    // --- QueryDSL + keyset: cenario base ---

    @Test
    void querydslComKeysetDeveFiltrarEPercorrerEmLotes() {
        FiltroExtrato filtro = new FiltroExtrato(contaId, "PIX", 1500L, null);

        Window<TransacaoResumoDto> primeira = querydslService.buscarComFiltrosDinamicos(
            filtro, ConfiguracaoScroll.inicial(5)
        );
        assertThat(primeira.getContent()).hasSize(5);
        assertThat(primeira.getContent())
            .allSatisfy(tx -> {
                assertThat(tx.categoria()).isEqualTo("PIX");
                assertThat(tx.valorCents()).isGreaterThanOrEqualTo(1500L);
            });

        ScrollPosition nextPos = primeira.positionAt(primeira.size() - 1);
        Window<TransacaoResumoDto> segunda = querydslService.buscarComFiltrosDinamicos(
            filtro, new ConfiguracaoScroll(nextPos, 5)
        );
        assertThat(segunda.getContent()).isNotEmpty();
        assertThat(segunda.getContent())
            .extracting(TransacaoResumoDto::id)
            .doesNotContainAnyElementsOf(primeira.getContent().stream().map(TransacaoResumoDto::id).toList());
    }

    // --- issue #2: tiebreaker id DESC com criadoEm identico ---

    @Test
    void querydslComMesmoCriadoEmDeveDesempatarPorIdDesc() {
        // Sobrescreve o dataset padrao: 5 linhas com exactamente o mesmo criadoEm
        repository.deleteAll();
        Instant mesmoCriadoEm = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        for (int i = 0; i < 5; i++) {
            repository.save(new TransacaoEntity(contaId, "PIX", 1000L, mesmoCriadoEm));
        }

        FiltroExtrato filtro = new FiltroExtrato(contaId, null, null, null);

        Window<TransacaoResumoDto> primeira = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(2));
        assertThat(primeira.getContent()).hasSize(2);
        // dentro da mesma criadoEm, a ordem deve ser id DESC (BIGSERIAL garante insercao crescente)
        assertThat(primeira.getContent().get(0).id()).isGreaterThan(primeira.getContent().get(1).id());

        ScrollPosition nextPos = primeira.positionAt(primeira.size() - 1);
        Window<TransacaoResumoDto> segunda = querydslService.buscarComFiltrosDinamicos(filtro, new ConfiguracaoScroll(nextPos, 2));
        assertThat(segunda.getContent()).hasSize(2);
        // cursor avancou pelo id: menor id da pag 1 ainda maior que maior id da pag 2
        assertThat(primeira.getContent().getLast().id()).isGreaterThan(segunda.getContent().getFirst().id());
        assertThat(segunda.getContent())
            .extracting(TransacaoResumoDto::id)
            .doesNotContainAnyElementsOf(primeira.getContent().stream().map(TransacaoResumoDto::id).toList());
    }

    // --- issue #4: isLast() na ultima pagina ---

    @Test
    void querydslUltimaPaginaDeveIndicarIsLastVerdadeiro() {
        // dataset: 25 linhas → PIX com valor >= 1500 → i par e i >= 5 → 10 linhas exatas
        // tamanhoLote 5 → pag 1 tem proxima, pag 2 e a ultima
        FiltroExtrato filtro = new FiltroExtrato(contaId, "PIX", 1500L, null);

        Window<TransacaoResumoDto> primeira = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(5));
        assertThat(primeira.getContent()).hasSize(5);
        assertThat(primeira.isLast()).isFalse();

        ScrollPosition nextPos = primeira.positionAt(primeira.size() - 1);
        Window<TransacaoResumoDto> segunda = querydslService.buscarComFiltrosDinamicos(filtro, new ConfiguracaoScroll(nextPos, 5));
        assertThat(segunda.getContent()).hasSize(5);
        assertThat(segunda.isLast()).isTrue();
        assertThat(segunda.hasNext()).isFalse();
    }

    // --- issue #5: janela vazia quando filtro nao combina ---

    @Test
    void querydslComFiltroSemCorrespondenciaDeveRetornarJanelaVazia() {
        // "BOLETO" nao existe no dataset — apenas "PIX" e "TED"
        FiltroExtrato filtro = new FiltroExtrato(contaId, "BOLETO", null, null);
        Window<TransacaoResumoDto> janela = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(10));

        assertThat(janela.getContent()).isEmpty();
        assertThat(janela.isLast()).isTrue();
    }

    // --- issue #6: isolamento entre contas distintas ---

    @Test
    void querydslDeveRetornarApenasTransacoesDaContaSolicitada() {
        UUID outraContaId = UUID.randomUUID();
        Instant agora = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        for (int i = 0; i < 5; i++) {
            repository.save(new TransacaoEntity(outraContaId, "PIX", 1000L + (i * 100L), agora.minusSeconds(i)));
        }

        FiltroExtrato filtro = new FiltroExtrato(contaId, null, null, null);
        Window<TransacaoResumoDto> janela = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(50));

        assertThat(janela.getContent()).hasSize(25);
        assertThat(
            janela.getContent().stream()
                .map(dto -> repository.findById(dto.id()).orElseThrow().getContaId())
                .toList()
        ).containsOnly(contaId);
    }

    // --- issue #7: todos os filtros null deve retornar tudo da conta ---

    @Test
    void querydslSemFiltroDeveRetornarTodosOsRegistrosDaConta() {
        FiltroExtrato filtro = new FiltroExtrato(contaId, null, null, null);

        Window<TransacaoResumoDto> primeira = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(10));
        assertThat(primeira.getContent()).hasSize(10);
        assertThat(primeira.isLast()).isFalse();

        // Percorre todas as paginas acumulando o total — demonstra o padrao de cursor manual
        int total = primeira.getContent().size();
        Window<TransacaoResumoDto> atual = primeira;
        while (!atual.isLast()) {
            ScrollPosition nextPos = atual.positionAt(atual.size() - 1);
            atual = querydslService.buscarComFiltrosDinamicos(filtro, new ConfiguracaoScroll(nextPos, 10));
            total += atual.getContent().size();
        }
        assertThat(total).isEqualTo(25);
    }

    // --- issue #8: filtros opcionais isolados ---

    @Test
    void querydslComApenasValorMinimoDeveFiltrarCorretamente() {
        // valorCents = 1000 + i*100; >= 2000 significa i >= 10 → 15 linhas
        FiltroExtrato filtro = new FiltroExtrato(contaId, null, 2000L, null);
        Window<TransacaoResumoDto> janela = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(10));

        assertThat(janela.getContent()).hasSize(10);
        assertThat(janela.isLast()).isFalse();
        assertThat(janela.getContent())
            .allSatisfy(tx -> assertThat(tx.valorCents()).isGreaterThanOrEqualTo(2000L));
    }

    @Test
    void querydslComApenasDataInicioDeveFiltrarPorData() {
        // base.minusSeconds(25-i): i=15 → criadoEm = base-10 = corte (inclusive) → i=15..24 = 10 linhas
        Instant corte = base.minusSeconds(10);
        FiltroExtrato filtro = new FiltroExtrato(contaId, null, null, corte);
        Window<TransacaoResumoDto> janela = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(25));

        assertThat(janela.getContent()).hasSize(10);
        assertThat(janela.getContent())
            .allSatisfy(tx -> assertThat(tx.criadoEm()).isAfterOrEqualTo(corte));
    }

    // --- issue #9: combinacao tripla dos tres filtros opcionais ---

    @Test
    void querydslComTodosFiltrosAtivosDeveCombinarCorretamente() {
        // PIX (i par) + valorCents >= 2000 (i >= 10) + criadoEm >= base-10 (i >= 15)
        // → i par e i >= 15: i=16,18,20,22,24 → 5 linhas
        Instant corte = base.minusSeconds(10);
        FiltroExtrato filtro = new FiltroExtrato(contaId, "PIX", 2000L, corte);
        Window<TransacaoResumoDto> janela = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(25));

        assertThat(janela.getContent()).hasSize(5);
        assertThat(janela.isLast()).isTrue();
        assertThat(janela.getContent()).allSatisfy(tx -> {
            assertThat(tx.categoria()).isEqualTo("PIX");
            assertThat(tx.valorCents()).isGreaterThanOrEqualTo(2000L);
            assertThat(tx.criadoEm()).isAfterOrEqualTo(corte);
        });
    }

    // --- issue #10: categoria em branco deve ser ignorada ---

    @Test
    void querydslComCategoriaEmBrancoDeveIgnorarFiltroDeCategoria() {
        FiltroExtrato filtroNull = new FiltroExtrato(contaId, null, null, null);
        FiltroExtrato filtroBranco = new FiltroExtrato(contaId, "   ", null, null);

        Window<TransacaoResumoDto> comNull = querydslService.buscarComFiltrosDinamicos(filtroNull, ConfiguracaoScroll.inicial(25));
        Window<TransacaoResumoDto> comBranco = querydslService.buscarComFiltrosDinamicos(filtroBranco, ConfiguracaoScroll.inicial(25));

        assertThat(comBranco.getContent())
            .extracting(TransacaoResumoDto::id)
            .containsExactlyInAnyOrderElementsOf(
                comNull.getContent().stream().map(TransacaoResumoDto::id).toList()
            );
    }

    // --- issue #1: backward keyset scrolling ---

    @Test
    void keysetBackwardDeveRetornarPaginaAnteriorNaOrdemCerta() {
        // Dataset: 25 rows ordered criado_em DESC, id DESC
        // Forward page 1 (5 rows): i=24..20 (most recent)
        // Forward page 2 (5 rows): i=19..15
        // Backward from positionAt(0) of page 2 → should reproduce page 1 in forward order
        Sort sort = Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id"));
        Limit limit = Limit.of(5);

        Window<TransacaoEntity> page1 = repository.findByContaId(contaId, sort, limit, (KeysetScrollPosition) ScrollPosition.keyset());
        assertThat(page1.getContent()).hasSize(5);

        KeysetScrollPosition cursorFinalPag1 = (KeysetScrollPosition) page1.positionAt(page1.size() - 1);
        Window<TransacaoEntity> page2 = repository.findByContaId(contaId, sort, limit, cursorFinalPag1);
        assertThat(page2.getContent()).hasSize(5);

        List<Long> idsPage1 = page1.getContent().stream().map(TransacaoEntity::getId).toList();

        // Backward from first element of page 2 → reproduces page 1 newest-first
        KeysetScrollPosition primeiroDaPag2 = (KeysetScrollPosition) page2.positionAt(0);
        List<TransacaoResumoDto> backward = scrollingService.buscarLoteKeysetBackward(contaId, primeiroDaPag2);

        assertThat(backward).hasSize(5);
        assertThat(backward.stream().map(TransacaoResumoDto::id).toList()).containsExactlyElementsOf(idsPage1);
        // confirm newest-first order: each id is greater than the next
        assertThat(backward.get(0).id()).isGreaterThan(backward.get(1).id());
    }

    @Test
    void keysetBackwardDaPrimeiraPaginaDeveRetornarListaVazia() {
        // Scroll backward from the very first row of the entire dataset → no prior rows
        Sort sort = Sort.by(Sort.Order.desc("criadoEm"), Sort.Order.desc("id"));
        Limit limit = Limit.of(5);

        Window<TransacaoEntity> page1 = repository.findByContaId(contaId, sort, limit, (KeysetScrollPosition) ScrollPosition.keyset());
        assertThat(page1.getContent()).hasSize(5);

        KeysetScrollPosition primeiraDaPage1 = (KeysetScrollPosition) page1.positionAt(0);
        List<TransacaoResumoDto> backward = scrollingService.buscarLoteKeysetBackward(contaId, primeiraDaPage1);

        assertThat(backward).isEmpty();
    }

    // --- issue #13: tamanhoLote = 1 avanca um registro por vez ---

    @Test
    void querydslComLoteDeUmDeveAvancarUmRegistroPorVez() {
        // 3 paginas consecutivas de 1 linha PIX cada
        // PIX mais recentes por criadoEm DESC: i=24 (base-1s), i=22 (base-3s), i=20 (base-5s)
        // IDs: i=24 tem id mais alto pois foi inserido por ultimo no loop do @BeforeEach
        FiltroExtrato filtro = new FiltroExtrato(contaId, "PIX", null, null);

        Window<TransacaoResumoDto> pag1 = querydslService.buscarComFiltrosDinamicos(filtro, ConfiguracaoScroll.inicial(1));
        ScrollPosition pos2 = pag1.positionAt(0);
        Window<TransacaoResumoDto> pag2 = querydslService.buscarComFiltrosDinamicos(filtro, new ConfiguracaoScroll(pos2, 1));
        ScrollPosition pos3 = pag2.positionAt(0);
        Window<TransacaoResumoDto> pag3 = querydslService.buscarComFiltrosDinamicos(filtro, new ConfiguracaoScroll(pos3, 1));

        assertThat(pag1.getContent()).hasSize(1);
        assertThat(pag2.getContent()).hasSize(1);
        assertThat(pag3.getContent()).hasSize(1);

        List<Long> ids = List.of(
            pag1.getContent().get(0).id(),
            pag2.getContent().get(0).id(),
            pag3.getContent().get(0).id()
        );
        assertThat(ids).doesNotHaveDuplicates();
        // criadoEm distintos → ordem e determinada por criadoEm DESC, que coincide com id DESC (insercao crescente)
        assertThat(ids.get(0)).isGreaterThan(ids.get(1));
        assertThat(ids.get(1)).isGreaterThan(ids.get(2));
    }
}
