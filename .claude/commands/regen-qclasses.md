Regenerate QueryDSL Q-classes after modifying any `@Entity` class.

```bash
mvn generate-sources
```

**Output location:**
`target/generated-sources/annotations/com/lab/springdata/infrastructure/persistence/entity/QTransacaoEntity.java`

**When to run:** Any time you add, rename, or remove a field in `TransacaoEntity` or `OutboxEventEntity`. The Q-class will be stale otherwise and QueryDSL expressions will not compile.

**IDE setup (IntelliJ IDEA):**
Right-click `target/generated-sources/annotations` → Mark Directory As → Generated Sources Root.

**IDE setup (Eclipse/VS Code):** Add `target/generated-sources/annotations` as a source folder in the build path.

**Note:** These generated files must NOT be committed to version control — they are build artifacts.
