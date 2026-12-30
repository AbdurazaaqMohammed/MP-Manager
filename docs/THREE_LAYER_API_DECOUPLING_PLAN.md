# Three-Layer API Decoupling Plan

Status: **plan only, not an active change.** Land each slice as its own
revertible commit with tests. See AGENTS.md section 4.

Related documents:

- `docs/THREE_LAYER_ARCHITECTURE.md` — layer ownership rules.
- `docs/MODULE_SPLIT_PLAN.md` — module boundaries and target form.
- `docs/PUBLIC_APIS.md` — registry for every cross-domain api.
- `docs/DOMAIN_BOUNDARIES_PLAN.md` — the `re/` boundary rules.

## 1. Goal

Separate the file manager, the reverse-engineering part, and the data part.
Make each part reachable only through its api contracts.
Keep domain logic testable on the JVM alone.

## 2. Target shape

```
:app                    one Gradle module
  ui/  feature/         screens, workflows, composition root
  domain/               pure JVM logic
  data/                 storage and IO implementations
:feature-re-tools       W6 extraction, one Gradle module
  re/api/               public contracts (ReGateway, ApkSigningApi, ...)
  re/impl/              package-private engine code
  ReBinder              the single public factory for re/impl
packs                   plugin packs, each with its own api
```

## 3. Layer access matrix

| From \ To | domain | data | re |
| --- | --- | --- | --- |
| ui, feature | allowed | blocked | `re/api` only |
| domain | — | inverted: data implements domain ports | blocked |
| data | blocked | — | blocked |

Access rules:

- Access the domain through public pure classes and ports.
- Access `re` through `re/api` only. Never import `re/impl`.
- Never import `data` from `ui` or `feature`.
- Bind implementations in the composition root only.
- Keep the dependency direction one way. Lower layers never import higher layers.

## 4. Api placement

- Do not create one global api folder.
- Each provider owns its contract package: `re/api`, pack apis, domain ports.
- The domain is public by design. Hide nothing there.
- Define a port in the domain. Implement the port in `data`.
- Register every cross-domain api in `docs/PUBLIC_APIS.md`.
- Treat `docs/PUBLIC_APIS.md` as the single discovery list.

## 5. Enforcement

| Boundary | Mechanism | Failure mode |
| --- | --- | --- |
| ui/feature to re/impl | package-private impl plus `ReBinder` | javac error |
| ui/feature to data | ArchRulesTest edge scan | test failure |
| domain purity | zero Android-import scan | test failure |
| all edges | RULE1 and RULE2 prefix scan | test failure |

- Lower `re/impl` class visibility to package-private during W6.
- Publish one binder class per hidden package.
- Never grow an allowlist entry. Shrink or freeze it.
- Keep ArchRulesTest as the second gate behind the compiler gate.

## 6. Approved decisions

| Date | Decision |
| --- | --- |
| 2026-12-30 | Keep all UI in `:app`. One product shell. |
| 2026-12-30 | Organize modules like Now in Android. Keep project names. |
| 2026-12-30 | No api/impl Gradle module split. `:app` binds the impl, so a split cannot block access inside `:app`. |
| 2026-12-30 | Compile blocking uses package-private impl plus one binder class. |
| 2026-12-30 | No global api folder. Contract packages follow their provider. |

## 7. Official guidance alignment

Sources:

- `https://developer.android.com/topic/modularization`
- `https://developer.android.com/topic/modularization/patterns`
- `https://github.com/android/nowinandroid` — `docs/ModularizationLearningJourney.md`

Adopted from the guidance:

- Low coupling and high cohesion.
- Data modules must not know UI.
- api/impl discipline at the contract level.
- Gradle `api` versus `implementation` exposure.
- Convention plugins in `build-logic/` during W6.

Intentional deviations:

- Centralize all UI inside `:app`. The official guidance accepts more than one
  structure.
- Skip per-feature UI modules.
- Skip the Now in Android `:core:*` naming.
- Skip the feature api/impl module pair. See section 6.

## 8. Roadmap

The order is fixed. Do not skip a gate.

1. **Wave E (in progress).** Remove the `requireSigningAuth` edge. Split the
   UI parts from `JadxDecompileHelper`, `FridaGadgetPatcher`, and
   `FileOperationsHelper`.
2. **Wave F.** Remove the ui and feature imports from the 23 data files
   (26 apk, 17 network, 10 viewer edges). Remove the one `data` to `re` edge.
   Counts dated 2026-12-30.
3. **F3 gate.** Run a recursive scan over `feature/apk`. The non-api `re`
   import count must equal zero. CAUTION: a top-level only scan undercounts.
4. **F4.** Split `ApkInfoDialogs` (2635 lines) into family helpers.
5. **W6.** Create `:feature-re-tools`. Lower impl visibility. Add `ReBinder`.
   Extend the ArchRulesTest scan roots. Add `build-logic` convention plugins.

## 9. Evidence and gates

- Record the exact command, the exit status, and the test count. See
  AGENTS.md section 6.
- Run the arch and ratchet tests after each wave.
- Run `DesignRulesComplianceTest` before each merge.
- Run `tools/check-ste100.py` on every changed document.

Allowlist cap targets, shrink only:

- RULE1: 1 to 0.
- RULE2: 1 to 0.
- RULE_A: 33 to 0 (35 before Wave E).
- RULE_B: 27 to 0.
