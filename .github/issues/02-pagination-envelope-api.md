---
title: "Return scrolling metadata (hasMore, nextCursor) in API responses instead of bare lists"
labels: enhancement, api-design, educational
---

## Problem

All three endpoints return `List<T>`, discarding the `Window` metadata (`isLast()`, `positionAt()`).
A real-world client using keyset pagination needs to know whether more pages exist and what cursor to
use for the next request. Without a pagination envelope, the lab does not show how to bridge Spring
Data's `Window` to an HTTP API contract.

## Educational Value

- Designing a stable cursor-based API contract (`{ content, hasMore, nextCursor }`)
- Serializing a `KeysetScrollPosition` as an opaque Base64 token or as explicit field values
- Why returning the raw `Window` object directly from a controller is problematic (exposes Spring internals)
- The difference between cursor-based and page-number–based API contracts for clients

## Acceptance Criteria

- [ ] New record `ScrollPageResponse<T>` in `domain/` with fields: `content`, `hasMore`, `nextCursor` (nullable String)
- [ ] `nextCursor` encodes `criadoEm` and `id` as a URL-safe Base64 JSON token
- [ ] Controller updated to return `ScrollPageResponse<TransacaoResumoDto>` instead of `List<>`
- [ ] `GET /scroll/keyset/ids` updated to also return `ScrollPageResponse<Long>`
- [ ] Integration test: `nextCursor` from page N can be decoded and passed to page N+1 as request param
- [ ] ArchUnit rule added: `ScrollPageResponse` must not contain any `@Entity` type fields
