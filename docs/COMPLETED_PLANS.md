# Completed plans

This file replaces the plan and record documents named below. Each entry
states the plan and its result. Do not add new work to this file.
Read `docs/PROJECT_STRUCTURE.md` for the current module map.
Run `git log --all -- docs/<file-name>` to read a deleted document.

## Architecture

- `ARCH_DESIGN_2026-12-22.md`: the target architecture design. It defined the
  domain map, the legal ports, and the layer rule for the module split.
- `ARCH_ROLLOUT_PLAN.md`: the rollout order W0 to W6 with one gate per wave.
  Waves W1 to W5 landed. `AGENTS.md` §9 records the module split as complete.
- `MODULE_SPLIT_PLAN.md`: the module targets `:app`, `:mp-ui`, `:mp-core`, and
  `:mp-data`. The split is complete. Keep the package names stable.
- `DOMAIN_BOUNDARIES_PLAN.md`: the cross-domain import rules for `re/` and
  the other domains. `ArchRulesTest` enforces these rules.
  See `docs/THREE_LAYER_ARCHITECTURE.md` for the current standard.

## UI theme

- `UI_THEME_CONSISTENCY_PLAN.md`: the UI theme migration plan. It was
  archived on 2026-12-15. `docs/UI_STANDARD.md` holds the standard.
  `docs/UI_THEME_REMAINING_WORK.md` holds the open checklist.
- `UI_THEME_CONSISTENCY_HISTORY.md`: the audit log of that plan through
  §8.188 (2026-12-10). The shared control library and the gallery gate were
  accepted.

## Plugins

- `plugin_plan.md`: the plugin system implementation tracks. All tracks were
  in the tree on 2026-12-20. `docs/THIRD_PARTY_PLUGINS.md` is the authoring
  guide.

## Pull request records

- `PR_362_FOLLOW_UP_FIXES.md`: the repairs after the PR #362 review. The
  repairs merged. Device acceptance continued.
- `PR_362_REPAIR_RESULTS.md`: the results of those repairs. The limits are
  in the merged PR text.
- `PR_363_REVIEW.md`: the review of PR #363. The PR changed the terminal
  shell. It added one shell per activity, a bounded transcript, and
  domain-layer history rules.
- `PR_364_REVIEW.md`: the review and verification of PR #364. The expanded
  scope covered Cortex removal ownership and the remote catalog.
- `PR_365_367_REVIEW.md`: the review of PRs #365, #366, and #367. PR #368 is
  the integration PR.
- `PR_380_REVIEW.md`: the review of PR #380. It covered DEX class export,
  compression choices, merge compression, and Smali syntax colors.
