# MP-Manager

Android Java project (Gradle). Keep commits local; never push.

## Mandatory three-layer architecture

Every new feature, editor, reader, viewer, player, dialog, and business rule must follow the three-layer architecture.
Read `docs/THREE_LAYER_ARCHITECTURE.md` before writing UI, domain, or storage code.
It holds the architecture diagram, folder rules, wiring patterns, and editor references.
When delegating tasks, require every subagent to read that document first.
Include its path and the layer ownership rules in each delegated prompt.

Hard rules (enforced by `ArchRulesTest`):

- Editors use `ui/editor/<family>/`, `domain/editor/<family>/`, and `data/editor/<family>/`.
- Readers use `ui/reader/<family>/`, `domain/reader/<family>/`, and `data/reader/<family>/`.
- Viewers use `ui/viewer/<family>/`, `domain/viewer/<family>/`, and `data/viewer/<family>/`.
- Players use `ui/player/<family>/`, `domain/player/<family>/`, and `data/player/<family>/`.
- Reuse existing engines and helpers via delegation; never copy or rewrite working algorithms.
- Consumer code only touches interfaces; never mention `*Impl` or concrete engine classes anywhere.
- No bypass via FQCN, casts, reflection strings, static rule calls, or cross-Activity static state calls.
- Instantiate `*Impl` only inside `ServiceLocator`, `DefaultReGateway`, or domain `defaultInstance()` factories.
- Outside `re/`, reference only `re.api.*`; bridge `re.apk.*` engines through `ReGateway`.
- Never add entries to `RULE1_ALLOWED` or `RULE_A_ALLOWED`; prune stale entries after cleanup.
- Never shrink D3, `EDITOR_DIP_SCOPE_*`, or grow `KNOWN_UI_ENGINE_IMPL_FILES` in `ArchRulesTest`.

## Build and verification

Compile and run unit tests with Gradle:

```
./gradlew :app:compileFullDebugJavaWithJavac
./gradlew :app:testFullDebugUnitTest
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.rules.Ste100ProseGateTest'
```

Archived standards for human reference live in `docs/archive/` (historical only, not active rules).
