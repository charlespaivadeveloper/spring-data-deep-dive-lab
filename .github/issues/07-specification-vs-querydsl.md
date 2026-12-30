---
title: "Implement JpaSpecificationExecutor filtering to contrast with QueryDSL approach"
labels: enhancement, educational, comparison
---

## Problem

The lab teaches QueryDSL as the type-safe dynamic filter mechanism. The other widely-used Spring
Data approach is `JpaSpecificationExecutor<T>` with `Specification<T>` composites. Without a
side-by-side comparison, learners cannot evaluate the trade-offs between the two approaches for
their own projects.

The key lesson is intentionally about a *limitation*: `JpaSpecificationExecutor` does NOT support
`Scrollable` queries natively in Spring Data 3.x (as of Boot 3.4), making QueryDSL with
`findBy(predicate, query -> query.scroll(pos))` necessary for keyset pagination.

## Educational Value

- `Specification<TransacaoEntity>` as a composable, testable predicate object
- `Specification.where(…).and(…)` composition mirroring the `BooleanBuilder` chain
- Why Specifications fall back to offset `Pageable` instead of keyset scrolling
- This limitation itself is the primary educational point of the comparison

## Acceptance Criteria

- [ ] New service `ExtratoSpecificationService` in `application/` implementing the same filters (categoria, valorMinimoCents, dataInicio)
- [ ] `TransacaoRepository` adds `JpaSpecificationExecutor<TransacaoEntity>`
- [ ] New endpoint `GET /v1/contas/{contaId}/transacoes/spec?categoria=&valorMinimoCents=&size=` using offset `Pageable`
- [ ] Integration test comparing results of `ExtratoSpecificationService` and `ExtratoQuerydslService` for identical filter inputs
- [ ] Comment block in `ExtratoSpecificationService` explaining exactly why this approach falls back to offset pagination
- [ ] CLAUDE.md updated with a comparison table: QueryDSL vs. Specification
