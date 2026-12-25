# Signing keys: saved profiles and alias selection

Signing already worked, but it always used the first private-key entry in the
keystore. It remembered only one key path plus one password. This adds saved
signing profiles in the encrypted credential vault, a keystore alias picker, and
alias-aware signing. The chosen alias is the key that actually signs.

## Profile model

Profiles are ordinary `Credential` records with `kind = KIND_SIGNING` in the shared
vault (`AndroidCredentialVault`, `files/vault/credentials.bin`):

| Credential field | Meaning |
| --- | --- |
| `label` | profile name shown in the dropdown |
| `target` | absolute path of the key file (JKS/BKS/PKCS12 or PK8/PEM) |
| `username` | keystore alias; empty for PK8/PEM |
| `secret` | store/key passphrase; empty when the key needs none |
| `note` | reserved, unused |

`Credential.target` is a new optional field; existing vault entries decode with an
empty target and keep working. `SigningKeyStore` (`util/security`) owns the
signing-specific rules and never touches the file format:

- `save(label, keyPath, alias, passphrase)` creates or updates. The identity is key
  path + alias, compared case-insensitively after trimming. Re-saving the same
  key updates the label and passphrase instead of duplicating it.
- A blank label falls back to the file name, plus `(<alias>)` when an alias is set.
- `saved()` returns newest-updated first; `find(keyPath, alias)` is the lookup used
  before saving.
- `MAX_SAVED = 32`; the least recently updated signing profile is evicted.
- `delete(id)` removes one profile.

Encryption, atomic writes, size limits and corruption handling are the vault's job
(see `docs/CREDENTIAL_VAULT.md`). A profile is never written outside it.

## Alias discovery

`KeystoreInspector` (`feature/apk`) reads a keystore on a background thread. It
lists its private-key entries, with certificate subject and expiry for display:

- Store type comes from the extension: `.jks` → JKS, `.bks` → BKS,
  `.p12`/`.pfx`/`.pkcs12` → PKCS12.
- Probe `.keystore` and unknown extensions in the order JKS → PKCS12 → BKS, the
  same priority `SignWrapper` already used.
- Skip trusted-certificate entries; each key entry must unlock with the entered
  passphrase, otherwise it cannot sign and is not offered.
- `.pk8`/`.pem` keys have no aliases; the inspector returns an empty list and the
  dialog hides the picker.
- A wrong passphrase fails loudly; it is never treated as "no aliases".

The dialog debounces path/password changes (700 ms), then refreshes the alias
dropdown. Select a single entry automatically; drop stale probe results when the
path or passphrase changed while loading.

## Alias-aware signing

- Persist the chosen alias in the non-secret `keyAlias` preference, next to
  `keyPath` and the encrypted `keyPass`.
- `SignWrapper` gained an optional `keyAlias` (new 9-argument constructor; the
  8-argument constructor still exists and passes `null`).
- `BouncyCastleKeystoreGenerator.readPrivateKeyEntry(store, password, alias)` reads
  exactly that entry. An unknown alias throws instead of falling back to another
  key. Signing with the wrong key is worse than failing.
- A blank alias keeps the previous behaviour: first private-key entry found.
- Both dialog signing paths (stored-password and prompt/biometric) pass the saved
  alias. The profile that fills the form is the profile used to sign.

## UI

`SignatureKeyDialog` gained these controls above the existing shared field block.
First, a **Saved signing profile** dropdown. It comes with a **Manage** button
opening `SigningProfilesDialog` (list, Use, Delete). Second, an **alias** dropdown
under the key path, filled by
the inspector. Third, **Save current key as profile**, which asks for a name
and stores the current path, alias and passphrase. The new controls live only in
`dialog_signature_key.xml`. The settings card keeps its v1–v4/zipalign/password/
biometric controls unchanged. Passphrases are only shown when a profile is applied
and never listed in the manager. Profile deletion asks for confirmation, and a
deleted selection is cleared when the manager closes.

## Remaining work

- Encrypted certificate/key export and cloud backup (WebDAV/S3) with integrity
  check on import: still missing. The parity row stays Partial (see
  `docs/SIGNING_MATERIAL.md` for portable export/import).
- Show certificate expiry in the manager list (the inspector already collects
  `notAfterMillis` and `subject`).
- Auto-save a profile right after `KeyStoreMakerDialog` generates a keystore.

## Tests

`SigningKeyStoreTest` (9, JVM) checks: field round trip, update instead of
duplicate, case-insensitive identity, label fallback, cap eviction, delete. It also
checks persistence across
vault reopen and blank path rejection. It also checks no plaintext path/passphrase in
the vault file. `KeystoreInspectorTest` (8, JVM) checks: JKS key entry listing, alias
sorting with trusted certificates skipped, BKS reading, unknown-extension probing.
It also checks wrong
password failure, PK8/PEM empty result, extension mapping. It also checks
explicit-alias selection with unknown-alias failure.

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.security.SigningKeyStoreTest" ^
  --tests "io.github.abdurazaaqmohammed.feature.apk.KeystoreInspectorTest"
```

Both suites run on the JVM because they use the bundled JKS provider and
BouncyCastle PKCS12/BKS. The Keystore-backed vault path is covered by
`AndroidCredentialVaultInstrumentedTest`.

## Manual check

1. Create or import a keystore with at least two key entries.
2. Signing dialog → pick the key, enter the passphrase, wait for the alias dropdown,
   choose the second alias.
3. Save as profile; reopen the dialog and pick the profile; confirm path, alias and
   password are restored.
4. Sign an APK; verify with `apksigner verify --print-certs` that the certificate
   matches the selected alias, not the first entry.
5. Manage → delete the profile; confirm it disappears and signing still works with
   the plain fields.
