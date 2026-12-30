---
title: "Instrument scrolling services with Micrometer timers and counters"
labels: enhancement, observability, educational
---

## Problem

The lab has no observability instrumentation. In production, keyset vs. offset performance differences
are invisible without metrics. Adding Micrometer timers makes latency differences between strategies
tangible and teaches how to instrument service-layer operations in Spring Boot.

## Educational Value

- `MeterRegistry` injection and `Timer.Sample` usage
- Custom metric tags (`scrolling.strategy=keyset`, `scrolling.strategy=offset`)
- Programmatic `Timer.record()` vs `@Timed` annotation trade-offs
- Viewing metrics at `/actuator/metrics` and querying in Prometheus format at `/actuator/prometheus`

## Acceptance Criteria

- [ ] `spring-boot-starter-actuator` and `micrometer-registry-prometheus` added to `pom.xml`
- [ ] `ExtratoScrollingService` records a `Timer` named `scrolling.window.duration` with tags `strategy=offset|keyset|iterator`
- [ ] `ExtratoQuerydslService` records a `Timer` named `scrolling.querydsl.duration`
- [ ] Counter `scrolling.window.rows` incremented by `window.size()` on each fetch
- [ ] `application.yml` exposes `/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`
- [ ] Integration test: after calling the service, `scrolling.window.duration` has at least one registered measurement
- [ ] CLAUDE.md updated with an "Observability" section showing how to query metrics via curl

## Technical Notes

Use `MeterRegistry` constructor injection (consistent with existing constructor injection convention).
Do not use `@Timed` AOP as it requires a separate AOP starter and obscures the instrumentation point.
