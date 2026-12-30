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
2. **Wave E2.** Port the `JadxDecompileHelper` and `FridaGadgetPatcher` UI
   flows through `re.api` ports. The dialogs leave `re/` for `ui/`.
3. **Build logic.** Add `build-logic/` convention plugins: `android-application`,
   `android-library`, `jvm-library`. Move the app module onto them.
4. **Compile enforcement.** Lower `re/impl` class visibility to
   package-private. Add the `ReBinder` entry. Route the 23 data files through
   domain ports. Lower the data impl visibility. Fix the red call sites.
5. **Violation store.** Replace the manual stale prune with an automatic
   shrinking violation store.
6. **W6.** Extract `:feature-re-tools` as one module. Verify the F3 recursive
   zero count. Split `ApkInfoDialogs` (2635 lines). Then run the full unit
   suite and the full instrumented suite once.
7. **Deferred zero burn.** Lower RULE_A and RULE_B from the frozen values to
   zero after W6.

## 9. Evidence and gates

- Record the exact command, the exit status, and the test count. See
  AGENTS.md section 6.
- Run the arch and ratchet tests after each wave.
- Run `DesignRulesComplianceTest` before each merge.
- Run `tools/check-ste100.py` on every changed document.

Allowlist cap targets:

- RULE1: 1 to 0 during W6.
- RULE2: 1 to 0 during W6.
- RULE_A: freeze at 33 after Wave E. Block new entries. Burn to zero after W6.
- RULE_B: freeze at 26 after Wave E. Block new entries. Burn to zero after W6.

## 10. Cadence

- Run one wave at a time: dispatch cards, verify them on disk, reconcile,
  run the focused gates, then commit.
- Give line-level mechanical cards to the local models. Give design cards to
  GLM 5.3-flash. The integrator model only reconciles and owns the gates.
- Record the exact command, the exit status, and the test count per wave.
- Run the full unit and instrumented suites once, after W6 lands.
