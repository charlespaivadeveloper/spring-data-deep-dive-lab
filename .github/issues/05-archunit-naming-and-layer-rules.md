---
title: "Extend ArchitectureGovernanceTest with layer dependency and naming convention rules"
labels: enhancement, educational, architecture, testing
---

## Problem

The existing ArchUnit test has only two rules: no field injection and no entity exposure in the API.
There are many more architectural properties worth enforcing and teaching as the codebase grows.

## Educational Value

Shows that architecture tests are living documentation of intended design. Each rule carries a
`.because()` rationale that explains the design intention, making the rules self-explaining for
developers new to the codebase.

## Acceptance Criteria

- [ ] Rule: no class in `application` or `domain` depends on `infrastructure.api`
- [ ] Rule: all classes named `*Service` reside in `application` package and are `@Service`-annotated
- [ ] Rule: all classes named `*Controller` reside in `infrastructure.api` and are `@RestController`-annotated
- [ ] Rule: all classes named `*Repository` are interfaces (not concrete classes)
- [ ] Rule: `@Entity` classes must not appear as return types of `public` methods in the `application` layer
- [ ] Each rule has a descriptive `.because("…")` clause explaining the design motivation
- [ ] CLAUDE.md "Architecture" section updated listing all enforced rules

## Technical Notes

The entity-return-type rule requires ArchUnit's method return type checking:
`ArchRuleDefinition.methods().that().areDeclaredInClassesThat().resideInAPackage("..application..")`
