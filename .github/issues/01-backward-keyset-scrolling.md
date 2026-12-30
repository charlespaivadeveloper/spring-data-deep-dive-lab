---
title: "Add backward keyset scrolling to demonstrate ScrollPosition.backward()"
labels: enhancement, educational, scrolling-api
---

## Problem

The lab demonstrates forward-only keyset scrolling. Spring Data Commons 3.x also supports backward
scrolling via `ScrollPosition.backward()` and `KeysetScrollPosition.getDirection()`. This is a
non-obvious feature with an important subtlety: the result set returned when scrolling backward
arrives in reversed order and must be manually reversed in the caller, because the query internally
inverts the sort direction.

## Educational Value

- `KeysetScrollPosition.backward(Map<String, Object> keys)` construction from a previous Window
- How Spring Data reverses the SQL sort direction internally when going backward
- Why the result list from a backward scroll must be `.reversed()` before display
- `Window.getScrollPosition()` to extract the current keyset for passing to the next backward call

## Acceptance Criteria

- [ ] New service method `buscarLoteKeysetBackward(UUID contaId, KeysetScrollPosition forwardPosition)` in `ExtratoScrollingService`
- [ ] New endpoint `GET /v1/contas/{contaId}/transacoes/scroll/keyset/backward` accepting keyset cursor params (`criadoEm`, `id`)
- [ ] Integration test: scroll forward N pages, then scroll backward — assert same rows returned in reverse order
- [ ] Inline comment explaining the result-reversal requirement
- [ ] CLAUDE.md "Keyset Scrolling — Critical Rules" updated with Rule 6 about backward direction

## References

- Spring Data Commons `KeysetScrollPosition.backward(Map)`
- `Window.isLast()` / direction semantics
