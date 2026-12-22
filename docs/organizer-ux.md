# File Organizer: lean UX pass

Scope: the existing File Organizer feature. This change adds no permission,
no dependency and no build or manifest change. It refines the UI and the
behaviour of rules that already shipped.

## What changed

**Cards** (`item_organizer_rule.xml`, `OrganizerActivity`)
- Each rule card shows the rule name first. A one-line summary below it shows
  the source, target and conditions.
- The per-card actions moved into an overflow menu (`menu_organizer_card.xml`):
  edit, duplicate, delete.
- There is no enable/disable switch. A rule runs only when the user taps Run.
  A switch would be dead state.

**Run**
- `Run` starts a rule and shows progress in place. It shows `Running… 3 / 12`.
  Then it shows `Finished · 11 done, 0 skipped, 1 failed`.
- `organizer_finished_skipped` and `organizer_stopped_skipped` report skips as
  a first-class count. Skips are no longer buried in the log.
- `Stop` finishes the current file and stops. It does not abort a copy midway.
- `Run all rules` opens a confirmation sheet
  (`dialog_organizer_batch_confirm.xml`). The sheet lists every affected rule.
  It has select all and clear all. It shows a live `Run N` count.

**Live match count**
- The editor shows how many files a rule matches now. It uses `org_hit_idle`,
  `org_hit_scanning`, `org_hit_count` and `org_hit_error`. Thus you see a
  too-broad rule before anything moves.

**Conditions** (`RuleEditorActivity`)
- File types, keywords and excluded keywords split on commas or whitespace.
  Thus `*.apk *.zip` and `*.apk,*.zip` behave the same.
- `keyword`: every word must appear in the file name.
- `excludeKeyword`: any hit skips the file.
- Chips show what is active: `"word"` for include, `-word` for exclude.
- Size and age use preset selects. The old free-form number fields are gone.

**Delete**
- `trashOnDelete` moves files into a `.trash` folder next to the original.
  It does not unlink them, so you can undo a mistaken run. The default delete
  path does not change when the option is off.
- `uniquePath()` gives up after 10,000 collisions and returns `null`. It does
  not silently overwrite. The caller reports `organizer_log_conflict_limit`.

**Storage** (`OrganizerStore`)
- Rules are still one JSON blob under `file_organizer_rules` (`rules_v1`).
- A failed parse keeps the original text as `rules_v1_backup`. The screen
  shows `organizer_rules_backup_notice` instead of starting empty.
- The loader drops null elements. Thus one bad entry no longer breaks the list.

## Actions

The action set is `{ MOVE, COPY, RENAME, DELETE }`.

## Localisation

English strings live in `values/strings.xml`. The Chinese translation lives in
`translations/zh-rCN/strings.xml`, not in a `res/values-<locale>` directory.
Per `docs/LANGUAGE_PACKS.md` the APK ships English only. Every other locale is
a downloadable language pack. That document also requires that the APK
contains no `res/values-<locale>` entries. Regenerate
`language-packs/zh-rCN.json` with `python tools/build_language_packs.py`.
Thus the pack and the XML source stay in sync.

`StringGovernanceTest` covers the keys added here. It checks three points.
Every default key is referenced from code or XML. Every `translations/` key
still exists in the default resources. The zh-rCN format-argument sets match
the English ones.

## Testing

`OrganizerRuleTest` covers pattern parsing, including the space-separated case
(`patternAcceptsSpacesToo`), keyword and exclude-keyword splitting, and the size
and age predicates. Run the Lite debug unit tests:

```powershell
.\gradlew.bat :app:testLiteDebugUnitTest --tests "io.github.abdurazaaqmohammed.feature.organizer.OrganizerRuleTest"
```

Nothing here needs a device.

## Review notes

- A rule with no conditions still matches everything in the source folder.
- Preview mode does not change. It writes nothing.
