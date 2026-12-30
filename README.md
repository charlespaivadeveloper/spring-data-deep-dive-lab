# Spring Data Deep Dive Lab (Scrolling API + QueryDSL)

Laboratório prático em **Java 21 + Spring Boot 3.4 + PostgreSQL 16 + Flyway + QueryDSL + Testcontainers + ArchUnit** focado em estudar a fundo o **Spring Data**, com ênfase na **Scrolling API** (`Window`, `ScrollPosition`, `OffsetScrollPosition`, `KeysetScrollPosition` e `WindowIterator`) e filtros dinâmicos type-safe com **`QuerydslPredicateExecutor`**.

## Como Executar

1. Subir o PostgreSQL:
   ```bash
   docker compose up -d
   ```

2. Compilar (gera `QTransacaoEntity` via `querydsl-apt` em `target/generated-sources/annotations`) e rodar testes:
   ```bash
   mvn test
   ```

3. Subir a aplicação:
   ```bash
   mvn spring-boot:run
   ```

## Endpoints de Estudo

- `GET /v1/contas/{contaId}/transacoes/scroll/offset?afterOffset=`
- `GET /v1/contas/{contaId}/transacoes/scroll/keyset/ids?batchSize=10`
- `GET /v1/contas/{contaId}/transacoes/scroll/querydsl?categoria=PIX&valorMinimoCents=1500&size=20`
