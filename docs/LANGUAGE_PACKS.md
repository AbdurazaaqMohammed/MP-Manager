# Downloadable Language Packs

## 1. Purpose

The APK contains English and Simplified Chinese resources.
Other translated strings are data files.
The app downloads a pack for the active language.
The app keeps English as the fallback for every missing key.
Users can import a custom pack to change translations.

## 2. Supported Locales

| App tag | Pack name | Language |
| --- | --- | --- |
| `ar` | `ar` | Arabic |
| `de` | `de` | German |
| `es` | `es` | Spanish |
| `fa` | `fa` | Persian |
| `fr` | `fr` | French |
| `hi` | `hi` | Hindi |
| `id` | `in` | Indonesian |
| `it` | `it` | Italian |
| `ja` | `ja` | Japanese |
| `ko` | `ko` | Korean |
| `pt` | `pt` | Portuguese |
| `ru` | `ru` | Russian |
| `th` | `th` | Thai |
| `tr` | `tr` | Turkish |
| `vi` | `vi` | Vietnamese |
| `zh-CN` | `zh-rCN` | Simplified Chinese |

The pack name matches the translation source directory under `translations/`.
The APK bundles Simplified Chinese resources.
The app does not download the zh-rCN pack during normal use.
Users can import a zh-rCN pack to override the bundled Chinese text.

## 3. Source Layout

- `translations/<pack>/*.xml` holds the translated Android string resources.
- `language-packs/<pack>.json` holds the generated downloadable pack.
- `tools/build_language_packs.py` builds the JSON packs from the XML sources.
- `tools/translate_missing.py` translates missing keys and appends them to the XML sources.

The `translations/` directory is outside `app/src/main/res`.
Gradle does not compile these files into the APK.

## 4. Pack Format

Each pack is one UTF-8 JSON object.

```json
{
  "format": 1,
  "locale": "de",
  "version": 1,
  "appVersionCode": 14,
  "strings": {"save": "Speichern"},
  "plurals": {"files": {"one": "%1$d Datei", "other": "%1$d Dateien"}},
  "arrays": {"font_styles": ["Normal", "Nichtproportional"]}
}
```

- `format` must equal `1`.
- `locale` must equal the pack name.
- `appVersionCode` records the app version that built the pack.
- `strings` maps resource entry names to runtime text.
- `plurals` maps resource entry names to quantity forms.
- `arrays` maps display array names to item lists.

Pack files contain data only.
The app parses them as JSON and never runs code from them.

## 5. Download And Storage

The app uses these fixed HTTPS URLs in order:

1. `https://raw.githubusercontent.com/AbdurazaaqMohammed/MP-Manager/main/language-packs/<pack>.json`
2. `https://cdn.jsdelivr.net/gh/AbdurazaaqMohammed/MP-Manager@main/language-packs/<pack>.json`

The app stores installed packs in `files/language-packs/<pack>.json`.
The app writes a temporary file first.
The app replaces the old file only after validation succeeds.
The app rejects a pack larger than 2 MiB.
The app rejects a pack with a different `format` or `locale`.

## 5.1 Import A Custom Pack

1. Open Settings and find the Language section.
2. Tap Import language pack.
3. Select a JSON pack file from local storage.
4. The app validates the format, locale, size, and entry count.
5. The app stores a valid pack in `files/language-packs/<pack>.json`.
6. The app writes a `<pack>.custom` marker file.
7. The app skips automatic download for a custom pack.
8. Tap Remove imported pack to delete the custom pack.

A custom pack uses the same JSON format as a published pack.
The `locale` field must name a supported pack.
The app accepts `zh-CN` as an alias for `zh-rCN`.
The app accepts `id` as an alias for `in`.
A custom zh-rCN pack overrides the bundled Chinese resources.
After removal, the app uses the published pack or the bundled text.

The language picker downloads the pack before it applies a new language.
The first activity starts a background download when the active pack is missing.
The app also refreshes a pack when its `appVersionCode` is older than the app.

If a download fails, the app stays in English and shows a message.
The language picker can retry the download.

## 6. Runtime Lookup

`LocalizedResources` wraps the base `Resources` object.
It serves translated values for these methods:

- `getString` and `getString` with format arguments
- `getText`
- `getQuantityString` and `getQuantityText`
- `getStringArray` and `getTextArray`

All other resource methods delegate to the base object.
The base object stays English.
Android layout inflation resolves `@string` references in native code.
`LocalizingLayoutInflater` translates the inflated view tree after inflation.
It translates text, hints, content descriptions, tooltips and toolbar titles.
`LocalizingMenuInflater` and the panel menu hook translate XML menus.
`TranslationViews` maps English text back to translated text through the pack.

RTL layout direction comes from the AppCompat locale setting.
The app keeps `android:supportsRtl="true"` and `res/xml/locales_config.xml`.

## 7. Build Configuration

`app/build.gradle` sets `resourceConfigurations += ['en', 'zh-rCN']`.
This keeps English and Simplified Chinese resources in the APK.
This removes other app and library locale resources from the APK.
`tools/sync_zh_resources.py` mirrors `translations/zh-rCN/` into `res/values-zh-rCN/`.

## 8. Update Translations

1. Edit files under `translations/<pack>/`.
2. Run `python tools/sync_zh_resources.py` for the bundled Chinese resources.
3. Run `python tools/build_language_packs.py`.
4. Check the warnings from the pack builder.
5. Commit the XML sources, the bundled Chinese mirror, and the JSON packs.

To fill missing keys automatically, run:

```powershell
python tools/translate_missing.py
```

The script skips `zh-rCN` by default.
Review machine translations before a release.
The script protects URLs, XML tags, newlines and the product name with tokens.
The script validates format specifier parity before it writes a key.

## 9. Known Limits

Android resolves some labels outside the app process.
Examples are the recents label, app info labels and accessibility service metadata.
These labels stay English.
Some service contexts can also use base resources.
Add a localized context wrapper there when a service string needs translation.

## 10. Verification

Run these checks after a change:

```powershell
.\gradlew.bat :app:testLiteDebugUnitTest --tests "io.github.abdurazaaqmohammed.res.StringGovernanceTest" --tests "io.github.abdurazaaqmohammed.i18n.LanguagePackTest" --tests "io.github.abdurazaaqmohammed.i18n.LanguagePackFilesTest" --tests "io.github.abdurazaaqmohammed.i18n.LanguagePacksTagTest"
.\gradlew.bat :app:assembleLiteDebug
```

Check that `aapt2 dump resources` lists no translated locale configurations.
Check that the APK contains no `res/values-<locale>` entries.
