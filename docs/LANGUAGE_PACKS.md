# Downloadable language packs

The APK contains English resources only. Other translated strings are data files.
The app downloads a pack for the active language and keeps English as the fallback
for every missing key. Users can import a custom pack to override a downloaded one.

## Supported locales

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
| `uk` | `uk` | Ukrainian |
| `vi` | `vi` | Vietnamese |
| `zh-CN` | `zh-rCN` | Simplified Chinese |

The pack name matches the translation source directory under `translations/`.
Traditional Chinese tags also use the zh-rCN pack.

## Source layout

- `translations/<pack>/*.xml` holds the translated Android string resources.
- `language-packs/<pack>.json` holds the generated downloadable pack.
- `tools/build_language_packs.py` builds the JSON packs from the XML sources.
- `tools/translate_missing.py` translates missing keys and appends them to the XML
  sources.

The `translations/` directory is outside `app/src/main/res`, so Gradle does not
compile these files into the APK.

## Pack format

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

- `format` must equal `1`; `locale` must equal the pack name.
- `appVersionCode` records the app version that built the pack.
- `strings` maps resource entry names to runtime text. `plurals` maps entry names
  to quantity forms. `arrays` maps display array names to item lists.
- Packs contain data only; the app parses them as JSON and never runs code from
  them.

## Download and storage

The app tries these fixed HTTPS URLs in order:

1. `https://raw.githubusercontent.com/AbdurazaaqMohammed/MP-Manager/main/language-packs/<pack>.json`
2. `https://cdn.jsdelivr.net/gh/AbdurazaaqMohammed/MP-Manager@main/language-packs/<pack>.json`

Store installed packs in `files/language-packs/<pack>.json`. Write a temporary file
first and replace the old file only after validation succeeds. Reject a pack larger
than 2 MiB or with a different `format` or `locale`.

To import a custom pack: open Settings → Language → **Import language pack** and
pick a JSON pack file. The app validates format, locale, size and entry count. A
valid pack is stored in `files/language-packs/<pack>.json` with a `<pack>.custom`
marker. Automatic download is skipped for it. Accept `zh-CN` as an alias for
`zh-rCN` and `id` as an alias for `in`. **Remove imported pack** deletes the custom
pack; after removal the app uses the published pack or English.

The language picker downloads the pack before it applies a new language. The first
activity starts a background download when the active pack is missing. It also
refreshes a pack whose `appVersionCode` is older than the app. Check an installed
pack against the published file at most once a day. Send the stored ETag in that
check; an unchanged pack then costs one conditional request. If a download fails,
stay in English and show a message; the picker can retry.

## Runtime lookup

`LocalizedResources` wraps the base `Resources` object. It serves translated values
for `getString` (with and without format arguments), `getText`,
`getQuantityString`, `getQuantityText`, `getStringArray` and `getTextArray`. All
other methods delegate to the base object, which stays English. Android layout
inflation resolves `@string` references in native code. Therefore
`LocalizingLayoutInflater` translates the inflated view tree after inflation
(text, hints, content descriptions, tooltips, toolbar titles).
`LocalizingMenuInflater` and the panel menu hook translate XML menus.
`TranslationViews` maps English text back to translated text through the pack.

RTL layout direction comes from the AppCompat locale setting. Keep
`android:supportsRtl="true"` and `res/xml/locales_config.xml`.

## Build configuration

`app/build.gradle` sets `resourceConfigurations += ['en']`. This keeps English
resources in the APK and removes app and library locale resources.

## Update translations

1. Edit files under `translations/<pack>/`.
2. Run `python tools/build_language_packs.py`.
3. Check the warnings from the pack builder.
4. Commit the XML sources and the JSON packs.

To fill missing keys automatically, run `python tools/translate_missing.py`. The
script skips `zh-rCN` by default. It protects URLs, XML tags, newlines and the
product name with tokens. It validates format specifier parity before it writes a
key.
Review machine translations before a release.

## Known limits

Android resolves some labels outside the app process (recents label, app info
labels, accessibility service metadata); these stay English. Some service contexts
can also use base resources; add a localized context wrapper there when a service
string needs translation.

## Verification

```powershell
.\gradlew.bat :app:testLiteDebugUnitTest --tests "io.github.abdurazaaqmohammed.res.StringGovernanceTest" --tests "io.github.abdurazaaqmohammed.i18n.LanguagePackTest" --tests "io.github.abdurazaaqmohammed.i18n.LanguagePackFilesTest" --tests "io.github.abdurazaaqmohammed.i18n.LanguagePacksTagTest"
.\gradlew.bat :app:assembleLiteDebug
```

Check that `aapt2 dump resources` lists no translated locale configurations and the
APK contains no `res/values-<locale>` entries.
