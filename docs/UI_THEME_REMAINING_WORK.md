# UI Theme — Remaining Checklist

Date: 2026-12-25.
This list keeps only open items.
Each item carries a note from the 2026-12-25 tree check.
Remove an item after you run its check and record evidence.

## Closed since 2026-12-15

- The dialog-window feedback route is decided. Dialog-window notices stay on dialog-window `Extensions` by design.
- The `MpFeedback` details and action variants are decided. The plan records the details/action sites as retained.
- The service Toast sites are routed. Commit `8351cecec` added the `MpFeedback` Context overload and replaced the raw service Toast calls.

## Device legs

- [ ] Run the update-check legs with a GitHub releases response. Checked 2026-12-25: helper legs passed 2/2 per the plan summary. The live leg still needs a GitHub releases response.
- [ ] Run the rooted startup leg on a rooted host. Checked 2026-12-25: `StartupPrivileges` helper legs passed 2/2. The live apply leg still needs a rooted startup probe.
- [ ] Run the unavailable-tool leg on an unrooted host. Checked 2026-12-25: `ToolLauncher` helper legs passed. The plan records the real leg as not driven on an unrooted host.
- [ ] Run the network save and connect legs with a reachable server. Checked 2026-12-25: `NetworkConnections` helper legs passed 2/2. The live save/connect legs still need a reachable server.
- [ ] Drive trust, theme, and hook-order dialogs with installed plugin packages. Checked 2026-12-25: the dialogs migrated to `BaseDialog`. The plan records the live legs as needing installed plugin packages.
- [ ] Drive Frida module dialogs with a configured module row. Checked 2026-12-25: `FridaModuleDialog` helper legs passed 2/2. The plan records the live legs as needing a configured module row.
- [ ] Drive shortcut long-press legs with a customized shortcut target. Checked 2026-12-25: `BottomBarShortcutExecutor` helper legs passed 2/2. The plan records the live long-press legs as needing a customized shortcut target.
- [ ] Drive the Smali override prompt with an overriding subclass. Checked 2026-12-25: the prompt routes through shared popups. The plan and its test record the need for an overriding subclass.
- [ ] Drive the peer PIN prompt with mDNS peers. Checked 2026-12-25: `QuickTransfer` dialog legs passed. The plan records the peer PIN prompt as not driven without mDNS peers.
- [ ] Drive the codec download legs with a codec download source. Checked 2026-12-25: the MediaPlayer codec dialogs migrated. The plan records the codec download legs as not device-driven.

## Host gap

- [ ] Declare `SettingsActivity` in the manifest. Checked 2026-12-25: `AndroidManifest.xml` still omits `io.github.ratul.topactivity.ui.SettingsActivity`. The QS-tile launch path stays broken.
- [ ] Run the SettingsActivity feedback and dialog legs. Checked 2026-12-25: `TopActivityPermissionDialogsInstrumentedTest` still skips the instance leg. The activity is not manifest-declared.

## Reviews

- [ ] Review compile-only migrations on a device. Checked 2026-12-25: the plan lists this review as remaining. No device review appears in the history log.
- [ ] Finish the preference rows and remaining settings review. Checked 2026-12-25: commit `a961edc84` rebuilt the pages on section containers. `MainSettingsThemeInstrumentedTest` does not reference the new row templates. No post-rebuild run is recorded.
- [ ] Finish the TranslationMode and editor chrome review. Checked 2026-12-25: partial evidence exists (colors 3/3, title fonts, dialog suites). No record closes the full review.
- [ ] Run broader dialog layout and restoration acceptance. Checked 2026-12-25: the plan lists this acceptance as remaining. No later section records it.
- [ ] Review FileIconSpec light-theme artwork on a device. Checked 2026-12-25: `FileIconSpec.java:127` still holds the deferred light-theme gray FILE branch (F4). No runtime review is recorded.
- [ ] Run a real TalkBack speech and gesture pass. Checked 2026-12-25: scope limits in sections 8.117 through 8.147 record no real TalkBack pass. Only accessibility-node semantics are covered.
- [ ] Run a production RTL locale pass. Checked 2026-12-25: production RTL remains not opted in. RTL ran only through the gallery review fixture.
- [ ] Test comic-viewer gestures with touch input. Checked 2026-12-25: sections 8.117 and 8.118 record zoom-pan interplay with vertical scroll as still open.
- [ ] Run the 100-image comic performance test. Checked 2026-12-25: sections 8.117 and 8.118 record the 100-image scroll performance measurement as still open.
- [ ] Check theme-pack contrast with a real pack. Checked 2026-12-25: sections 8.118 and 8.147 used a synthetic pack. Real-pack contrast is not assessed.

## Blocked — decision or repair first

- [ ] Prove a visible manifest placeholder mismatch, or close item F10. Checked 2026-12-25: the manifest still carries 67 `Theme.Material3.DayNight.NoActionBar` placeholders. The history checklist still gates F10 on visual verification.
- [ ] Repair the activity-monitor manifest and preference defects. Checked 2026-12-25: the manifest gap persists (see the host gap above). Section 8.20 recorded the defects without a fix.
- [ ] Decide the exported-report localization scope. Checked 2026-12-25: the plan lists this scope as a product decision. The history log records no decision.
