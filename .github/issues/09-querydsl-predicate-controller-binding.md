---
title: "Demonstrate @QuerydslPredicate auto-binding with QuerydslBinderCustomizer whitelist"
labels: enhancement, educational, querydsl
---

## Problem

`ExtratoQuerydslService` manually constructs a `BooleanBuilder` from individual request parameters.
Spring MVC supports `@QuerydslPredicate` on controller method parameters to auto-bind request params
to a `Predicate`, eliminating boilerplate. This feature exists in Spring Data Web Support but is
unknown to most developers — and comes with a security implication worth teaching explicitly.

## Educational Value

- `@EnableSpringDataWebSupport` and `QuerydslPredicateArgumentResolver` auto-configuration
- `@QuerydslPredicate(root = TransacaoEntity.class)` on a controller parameter
- Why auto-binding exposes every entity field as a filterable parameter (security concern)
- `QuerydslBinderCustomizer.customize()` to whitelist only allowed filter fields
- Comparison: auto-binding (concise) vs. explicit `BooleanBuilder` (explicit, safer by default)

## Acceptance Criteria

- [ ] `@EnableSpringDataWebSupport` added to main application class or a dedicated config class
- [ ] New endpoint `GET /v1/contas/{contaId}/transacoes/scroll/querydsl/auto` using `@QuerydslPredicate`
- [ ] `TransacaoRepository` implements `QuerydslBinderCustomizer<QTransacaoEntity>` whitelisting `categoria`, `valorCents`, `dataInicio`
- [ ] Integration test: `categoria=PIX` returns only PIX transactions
- [ ] Integration test: an un-whitelisted field (e.g., `versao=0`) is ignored — no filtering applied
- [ ] Comment in controller explaining the security implication of NOT implementing `QuerydslBinderCustomizer`

## Notes

`QuerydslBinderCustomizer` is implemented directly on `TransacaoRepository` per Spring Data convention.
The ArchUnit rule that the `api` layer must not depend on `entity` will need a targeted exception for
the `@QuerydslPredicate` parameter type, or the binding logic lives in a dedicated type in `domain/`.
