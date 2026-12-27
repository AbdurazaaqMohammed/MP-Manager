# MP-Manager

Android Java project (Gradle). Keep commits local; never push.

## Mandatory three-layer architecture

Every new feature, editor, dialog, business rule, and repaired flow must follow the three-layer architecture.
Read `docs/THREE_LAYER_ARCHITECTURE.md` before writing UI, domain, or storage code.
It holds the architecture diagram, wiring patterns, and editor reference implementations.
When delegating tasks, require every subagent to read that document first.
Include its path and the layer ownership rules in each delegated prompt.

Hard rules (enforced by `ArchRulesTest`):

- UI lives under `ui/` (or existing screen packages) and calls only domain interfaces.
- Business interfaces, models, sessions, and pure rules live under `domain/`.
- Storage adapters live under `data/` and implement domain repository interfaces.
- Only `ServiceLocator` and `DefaultReGateway` instantiate `*Impl` classes for callers.
- Outside `re/`, reference only `re.api.*`; bridge `re.apk.*` engines through `ReGateway`.
- Never instantiate `*Impl` in UI code or call `*Rules` methods statically from UI.
- Never add entries to `RULE1_ALLOWED` or `RULE_A_ALLOWED`; prune stale entries after cleanup.
- Never shrink D3 or `EDITOR_DIP_SCOPE_*` scope lists in `ArchRulesTest`.

## Build and verification

Compile and run unit tests with Gradle:

```
./gradlew :app:compileFullDebugJavaWithJavac
./gradlew :app:testFullDebugUnitTest
./gradlew :app:testFullDebugUnitTest --tests 'io.github.abdurazaaqmohammed.arch.ArchRulesTest' --tests 'io.github.abdurazaaqmohammed.rules.DesignRulesComplianceTest' --tests 'io.github.abdurazaaqmohammed.rules.Ste100ProseGateTest'
```

Archived standards for human reference live in `docs/archive/` (historical only, not active rules).
