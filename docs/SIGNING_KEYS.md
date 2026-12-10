# Signing keys: saved profiles and alias selection

Signing already worked, but it always used the first private-key entry in the
keystore and remembered only one key path plus one password. This feature adds:

- saved signing profiles in the encrypted credential vault (Phase 5.18, first
  half: no cloud export yet);
- a keystore alias picker, so a store with several key entries can be used
  without guessing which entry gets picked;
- alias-aware signing, so the alias chosen in the dialog is the key that
  actually signs the APK.

## Profile model

Profiles are ordinary `Credential` records with `kind = KIND_SIGNING` in the
shared vault (`AndroidCredentialVault`, `files/vault/credentials.bin`):

| Credential field | Meaning |
| --- | --- |
| `label` | profile name shown in the dropdown |
| `target` | absolute path of the key file (JKS/BKS/PKCS12 or PK8/PEM) |
| `username` | keystore alias; empty for PK8/PEM |
| `secret` | store/key passphrase; empty when the key needs none |
| `note` | reserved, unused |

`Credential.target` is a new optional field; existing vault entries decode
with an empty target and keep working. `CredentialVault.put` now persists the
field for both new and updated entries.

`SigningKeyStore` (`util/security`) owns the signing-specific rules and never
touches the file format:

- `save(label, keyPath, alias, passphrase)` creates or updates. The identity is
  key path + alias, compared case-insensitively after trimming, so re-saving
  the same key updates the label and passphrase instead of duplicating it.
- A blank label falls back to the file name, plus `(<alias>)` when an alias is
  set.
- `saved()` returns newest-updated first; `find(keyPath, alias)` is the lookup
  used before saving.
- `MAX_SAVED = 32`; the least recently updated signing profile is evicted.
- `delete(id)` removes one profile.

Encryption, atomic writes, size limits and corruption handling are the vault's
job (see `docs/CREDENTIAL_VAULT.md`); a profile is never written outside it.

## Alias discovery

`KeystoreInspector` (`feature/apk`) reads a keystore on a background thread and
lists its private-key entries, with the certificate subject and expiry
available for display:

- Store type comes from the extension: `.jks` → JKS, `.bks` → BKS,
  `.p12`/`.pfx`/`.pkcs12` → PKCS12.
- `.keystore` and unknown extensions are probed in the order JKS → PKCS12 →
  BKS, the same priority `SignWrapper` already used.
- Trusted-certificate entries are skipped; each key entry must unlock with the
  entered passphrase, otherwise it cannot sign and is not offered.
- `.pk8`/`.pem` keys have no aliases; the inspector returns an empty list and
  the dialog hides the picker.
- A wrong passphrase fails loudly; it is never treated as "no aliases".

The dialog debounces path/password changes (700 ms), then refreshes the alias
dropdown. A single entry is selected automatically; stale probe results are
dropped when the path or passphrase changed while loading.

## Alias-aware signing

- The chosen alias is persisted in the non-secret `keyAlias` preference, next
  to `keyPath` and the encrypted `keyPass`.
- `SignWrapper` gained an optional `keyAlias` (new 9-argument constructor; the
  8-argument constructor still exists and passes `null`).
- `BouncyCastleKeystoreGenerator.readPrivateKeyEntry(store, password, alias)`
  reads exactly that entry. An unknown alias throws instead of falling back to
  another key, because signing with the wrong key is worse than failing.
- Blank alias keeps the previous behaviour: first private-key entry found.
- The two dialog signing paths (stored-password and prompt/biometric) now pass
  the saved alias, so the profile that fills the form is the profile used to
  sign.

## UI

`SignatureKeyDialog` gained, above the existing shared field block:

- a **Saved signing profile** dropdown filled from the vault, plus a
  **Manage** button opening `SigningProfilesDialog` (list, Use, Delete);
- an **alias** dropdown under the key path, filled by the inspector;
- **Save current key as profile**, which asks for a name and stores the current
  path, alias and passphrase.

`view_signature_fields.xml` is shared with the settings signing card, so the
new controls live only in `dialog_signature_key.xml`; the settings card keeps
its v1–v4/zipalign/password/biometric controls unchanged.

Passphrases are only shown in the dialog's password field when a profile is
applied and are never listed in the manager screen. Profile deletion asks for
confirmation. When the manager closes, the profile dropdown re-reads the
vault; a selected label whose profile was deleted is cleared, so the dialog
never shows a profile that no longer exists.

## Remaining work

- Encrypted certificate/key export and cloud backup (WebDAV/S3), with integrity
  check on import: still missing, so the parity row stays Partial.
- Showing certificate expiry in the manager list: the inspector already
  collects `notAfterMillis` and `subject`; the manager currently prints file
  name plus alias.
- Auto-saving a profile right after `KeyStoreMakerDialog` generates a keystore:
  deferred until the generator UI is touched next.

## Tests

`SigningKeyStoreTest` (9, JVM): field round trip, update instead of duplicate,
case-insensitive identity, label fallback, cap eviction, delete, persistence
across vault reopen, blank path rejection, and no plaintext path/passphrase in
the vault file.

`KeystoreInspectorTest` (8, JVM): JKS key entry listing, alias sorting with
trusted certificates skipped, BKS reading, unknown-extension probing, wrong
password failure, PK8/PEM empty result, extension mapping, and explicit-alias
selection with unknown-alias failure.

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.security.SigningKeyStoreTest" ^
  --tests "io.github.abdurazaaqmohammed.feature.apk.KeystoreInspectorTest"
```

Both suites run on the JVM because they use the bundled JKS provider and
BouncyCastle PKCS12/BKS; the Keystore-backed vault path is covered by
`AndroidCredentialVaultInstrumentedTest`.

## Manual check

1. Create or import a keystore with at least two key entries.
2. Signing dialog → pick the key, enter the passphrase, wait for the alias
   dropdown, choose the second alias.
3. Save as profile; reopen the dialog and pick the profile; confirm path,
   alias and password are restored.
4. Sign an APK; verify with `apksigner verify --print-certs` that the
   certificate matches the selected alias, not the first entry.
5. Manage → delete the profile; confirm it disappears and signing still works
   with the plain fields.
