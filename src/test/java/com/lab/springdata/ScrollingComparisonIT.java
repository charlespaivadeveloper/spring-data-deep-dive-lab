package com.lab.springdata;

import static org.assertj.core.api.Assertions.assertThat;

import com.lab.springdata.application.ExtratoQuerydslService;
import com.lab.springdata.application.ExtratoScrollingService;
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
import org.springframework.data.domain.ScrollPosition;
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

    @BeforeEach
    void setup() {
        repository.deleteAll();
        contaId = UUID.randomUUID();
        Instant base = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        for (int i = 0; i < 25; i++) {
            String categoria = (i % 2 == 0) ? "PIX" : "TED";
            repository.save(new TransacaoEntity(
                contaId,
                categoria,
                1000L + (i * 100L),
                base.minusSeconds(25 - i)
            ));
        }
    }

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

    @Test
    void querydslComKeysetDeveFiltrarEPercorrerEmLotes() {
        Window<TransacaoResumoDto> primeira = querydslService.buscarComFiltrosDinamicos(
            contaId, "PIX", 1500L, null, ScrollPosition.keyset(), 5
        );
        assertThat(primeira.getContent()).hasSize(5);
        assertThat(primeira.getContent())
            .allSatisfy(tx -> {
                assertThat(tx.categoria()).isEqualTo("PIX");
                assertThat(tx.valorCents()).isGreaterThanOrEqualTo(1500L);
            });

        KeysetScrollPosition nextPos = (KeysetScrollPosition) primeira.positionAt(primeira.size() - 1);
        Window<TransacaoResumoDto> segunda = querydslService.buscarComFiltrosDinamicos(
            contaId, "PIX", 1500L, null, nextPos, 5
        );
        assertThat(segunda.getContent()).isNotEmpty();
        assertThat(segunda.getContent())
            .extracting(TransacaoResumoDto::id)
            .doesNotContainAnyElementsOf(primeira.getContent().stream().map(TransacaoResumoDto::id).toList());
    }
}
