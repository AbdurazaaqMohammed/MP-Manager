# Credential vault

Foundation for the password/signing-key features in the MT parity roadmap
(Phase 0, credential vault). The classes live in
`io.github.abdurazaaqmohammed.util.security`:

- `SecretCodec` — seal/open contract.
- `AesGcmSecretCodec` — AES-256-GCM, `v1:iv:ciphertext`, 12-byte IV per seal,
  128-bit tag, fixed AAD.
- `KeystoreSecretCodec` — builds the codec over a non-exportable Android
  Keystore key (AES-256, GCM, no padding).
- `CredentialVault` — encrypted file store with add/update/remove/list/find.
- `Credential` — `kind` / `label` / `username` / `secret` / `note` record plus
  `KIND_ARCHIVE`, `KIND_SIGNING`, `KIND_NETWORK`.
- `AndroidCredentialVault` — opens the production vault at
  `files/vault/credentials.bin`.

## Threat model

At rest, the vault is one AES-GCM blob. The key is generated on first use and
kept inside the Android Keystore, so the key material is not exportable and
does not live in the APK or the app data directory. An attacker with read
access to the file gets ciphertext only; a modified file fails
authentication instead of decrypting to partial data.

Out of scope: a rooted device with a live app process, screen capture, and
backup of the Keystore-protected key (Android handles that per device). The
vault never writes secrets to logs and `Credential.toString()` omits them.

## Storage format

```
MPVAULT1\n
v1:<base64 iv>:<base64 ciphertext+tag>
```

The plaintext inside the seal is a Gson list of `Credential` objects. Files
over 8 MiB are rejected before reading, so a damaged or hostile file cannot
exhaust the heap. A missing file means an empty vault; an unreadable file
throws and is never silently reset.

Writes go to `<file>.tmp`, are flushed with `fsync`, and then renamed over the
live file. A crash leaves either the old vault or the new one, never a
half-written one.

## API

```java
CredentialVault vault = AndroidCredentialVault.open(context);

Credential entry = vault.put(Credential.KIND_ARCHIVE, "backup.zip",
        "", "password", "old archive");
List<Credential> archives = vault.list(Credential.KIND_ARCHIVE);
Credential same = vault.find(entry.id);
vault.remove(entry.id);
```

`put` without an id creates one with `UUID.randomUUID()` and timestamps.
`put` with an existing id keeps `createdAt`, refreshes `updatedAt`, and
replaces the fields. A blank label falls back to the username; both blank is
rejected. All operations are synchronised and re-read the file, so two
features cannot interleave a read-modify-write.

## Why not SQLCipher

The roadmap sketch mentioned SQLCipher for the vault, but the payload is
already one authenticated ciphertext and the record count is small. In this
tree SQLCipher's native library is intentionally not packaged; it is
downloaded on first use (`SqlCipherLibraries`) and can be unavailable offline
or on an unsupported ABI. Putting the core credential store behind that
runtime provisioning would make password autofill fail on a fresh install with
no network. The dependency table in the parity audit also settles on Android
Keystore + `androidx.security` with "no third-party vault needed". If a later
feature needs queryable secrets at scale, a SQLCipher backend can be added
behind `CredentialVault` without changing the file format.

## Tests

`AesGcmSecretCodecTest` (7): UTF-8 round trip, empty payload, unique IVs,
wrong key, tampered payload, malformed inputs, null rejection.

`CredentialVaultTest` (9): add/find/remove, persistence across instances,
on-disk plaintext absence, update identity/timestamps, label fallback and
validation, sorted/filtered lists, wrong-key open failure, corrupt-file
rejection without overwrite, no temp file after save.

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.security.*"
```

## Next consumers

- Archive password manager: store per-archive passwords, autofill the existing
  zip/7z prompt, optionally gate with biometrics.
- Signing-key manager: store key aliases and passphrases, later encrypted
  export for cloud backup.
- Network profiles: migrate `NetworkProfileStore` passwords onto the vault
  when the protocol registry lands (one key, one storage path).
