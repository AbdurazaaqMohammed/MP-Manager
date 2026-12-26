# Credential vault

Foundation for the password/signing-key features. The classes live in
`io.github.abdurazaaqmohammed.util.security`:

- `SecretCodec` — seal/open contract.
- `AesGcmSecretCodec` — AES-256-GCM, `v1:iv:ciphertext`, 12-byte cipher-generated
  IV per seal, 128-bit tag, one fixed global AAD for the sealed blob.
- `KeystoreSecretCodec` — builds the codec over a non-exportable Android Keystore
  key (AES-256, GCM, no padding).
- `CredentialVault` — encrypted file store with add/update/remove/list/find.
- `Credential` — `kind` / `label` / `username` / `secret` / `note` record plus
  `KIND_ARCHIVE`, `KIND_SIGNING`, `KIND_NETWORK`.
- `AndroidCredentialVault` — opens the production vault at
  `files/vault/credentials.bin`.

## Threat model

At rest the vault is one AES-GCM blob. Generate the key on first use and keep it
inside the Android Keystore. The key material is then not exportable and does not
live in the APK or the app data directory. An attacker with read access to the file
gets ciphertext only. A modified file fails authentication instead of decrypting
to partial data. Out of scope: a rooted device with a live app process, screen capture, and
Keystore backup. Android handles that per device. The vault never
writes secrets to logs and `Credential.toString()` omits them.

## Storage format

```
MPVAULT1\n
v1:<base64 iv>:<base64 ciphertext+tag>
```

The plaintext inside the seal is a Gson list of `Credential` objects. Reject files
over 8 MiB before reading. Then a damaged or hostile file cannot exhaust the heap.
Also reject a sealed payload over 8 MiB before writing. Then the vault never writes
a file its repeated `load` path would refuse. A missing file means an empty vault;
an unreadable file throws and is never silently reset.

Writes go to `<file>.tmp` and are flushed with `fsync`. Then the write moves over
the live file with `ATOMIC_MOVE`, falling back to a plain replacing move. Never
delete the target first. A crash leaves either the old vault or the new one, never
a half-written one.

## API

```java
CredentialVault vault = AndroidCredentialVault.open(context);

Credential entry = vault.put(Credential.KIND_ARCHIVE, "backup.zip",
        "", "password", "old archive");
List<Credential> archives = vault.list(Credential.KIND_ARCHIVE);
Credential same = vault.find(entry.id);
vault.remove(entry.id);
```

`put` without an id creates one with `UUID.randomUUID()` and timestamps. `put`
with an existing id keeps `createdAt`, refreshes `updatedAt`, and replaces the
fields. A blank label falls back to the username; reject both blank. Guard all
operations with the static lock shared by every `CredentialVault` instance in the
process, like `NetworkProfileStore`. Re-read the file under that lock. Then multiple
instances cannot interleave a read-modify-write or collide on the fixed temp file.
This includes the fresh instance `AndroidCredentialVault.open()` returns per call.
Multi-process safety is not claimed.

## Why not SQLCipher

The roadmap sketch mentioned SQLCipher, but the payload is already one
authenticated ciphertext and the record count is small. In this tree SQLCipher's
native library is intentionally not packaged. It is downloaded on first use and
can be unavailable offline or on an unsupported ABI. Putting the core credential
store behind runtime provisioning would make password autofill fail on a fresh
install with no network. If a later feature needs queryable secrets at scale, add
a SQLCipher backend behind `CredentialVault` without changing the file format.

## Tests

`AesGcmSecretCodecTest` (8): UTF-8 round trip, empty payload, unique IVs, wrong
key, tampered payload, malformed inputs, null rejection.
`CredentialVaultTest` (12) covers these cases: add/find/remove; persistence;
on-disk plaintext absence. It also covers update identity/timestamps, label
fallback and validation. Further cases: sorted/filtered lists and wrong-key open
failure. It also covers: corrupt-file rejection without overwrite; no temp file
after save; oversize save/load rejection.
`AndroidCredentialVaultInstrumentedTest` (1, instrumented): production
Keystore-backed round trip; JVM tests cannot prove the Keystore path.

```bat
gradlew.bat :app:testFullDebugUnitTest ^
  --tests "io.github.abdurazaaqmohammed.util.security.*"
```

Next consumers: the archive password manager and the signing-key manager. Also
network profiles that will migrate `NetworkProfileStore` passwords onto the vault
when the protocol registry lands.
