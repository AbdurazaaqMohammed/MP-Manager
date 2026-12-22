# File Organizer: lean UX pass

Scope: the existing File Organizer feature. No new permissions, no new
dependencies, no build or manifest changes. Everything below is a UI/behaviour
refinement of rules that already shipped.

## What changed

**Cards** (`item_organizer_rule.xml`, `OrganizerActivity`)
- Each rule card now leads with the rule name and a one-line summary of the
  source, target and conditions, so a list is readable at a glance.
- The per-card action moved into an overflow menu (`menu_organizer_card.xml`):
  edit, duplicate, delete.
- No enable/disable switch. A rule only runs when the user taps Run, so a
  toggle would be dead state.

**Run**
- `Run` executes a rule directly and shows progress in place: `Running… 3 / 12`,
  then `Finished · 11 done, 0 skipped, 1 failed`.
- `organizer_finished_skipped` / `organizer_stopped_skipped` report skips as a
  first-class count instead of burying them in the log.
- `Stop` finishes the current file and stops, rather than aborting mid-copy.
- `Run all rules` now goes through a confirmation sheet
  (`dialog_organizer_batch_confirm.xml`) that lists every affected rule with
  select all / clear all and a live `Run N` count.

**Live match count**
- The editor shows how many files a rule currently matches
  (`org_hit_idle` / `org_hit_scanning` / `org_hit_count` / `org_hit_error`), so a
  too-broad rule is visible before anything moves.

**Conditions** (`RuleEditorActivity`)
- File types, keywords and excluded keywords are all split on commas *or*
  whitespace, so `*.apk *.zip` and `*.apk,*.zip` behave the same.
- `keyword`: every word must appear in the file name.
- `excludeKeyword`: any hit skips the file.
- Matching chips show what is active: `"word"` for include, `-word` for exclude.
- Size and age use preset selects (any size / any time / last N days) instead of
  free-form numeric fields.

**Delete**
- `trashOnDelete` moves files into a `.trash` folder next to the original
  instead of unlinking them, so a mistaken run can be undone. The default delete
  path is unchanged when the option is off.
- `uniquePath()` gives up after 10,000 collisions and returns `null` rather than
  silently overwriting (`organizer_log_conflict_limit`).

**Storage** (`OrganizerStore`)
- Rules are still stored as one JSON blob under `file_organizer_rules`
  (`rules_v1`). A failed parse now preserves the original text as
  `rules_v1_backup` and surfaces `organizer_rules_backup_notice` instead of
  silently starting empty.
- Null elements are dropped on load, so one bad entry no longer breaks the list.

## Actions

`Action { MOVE, COPY, RENAME, DELETE }`. Compression was dropped: it duplicated
the existing archive tooling without adding anything to the organize flow.

## Localisation

English strings live in `values/strings.xml`. The Chinese translation lives in
`translations/zh-rCN/strings.xml`, not in a `res/values-<locale>` directory:
per `docs/LANGUAGE_PACKS.md` the APK ships English only and every other locale
is delivered as a downloadable language pack, and the verification section
there requires that the APK contains no `res/values-<locale>` entries.
`language-packs/zh-rCN.json` was regenerated with
`python tools/build_language_packs.py` so the pack and the XML source stay in
sync.

The keys added here are covered by `StringGovernanceTest`: every default key is
referenced from code or XML, every `translations/` key still exists in the
default resources (no orphans), and the zh-rCN format-argument sets match the
English ones.

## Testing

`OrganizerRuleTest` covers pattern parsing, including the space-separated case
(`patternAcceptsSpacesToo`), keyword and exclude-keyword splitting, and the size
and age predicates. Run `./gradlew testDebugUnitTest`; nothing here needs a
device.

## Review notes

- No behaviour change when a rule has no conditions: it still matches everything
  in the source folder.
- Preview mode is unchanged and still writes nothing.
- I could not build this locally (no JDK/Android SDK in my environment), so the
  code is statically checked only. A CI run is the first real compile.
