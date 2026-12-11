# Signing material export and import

Portable certificate/key backup for saved signing profiles. Reachable from
**Signing profiles → Export** on a row and **Signing profiles → Import key** in
the header.

The profile itself (key path, alias, passphrase) lives in the encrypted
credential vault; this feature makes the key material portable so the same
signing identity can be used on another device or restored after a reinstall.

## Export

Reads the profile's key file, unlocks the selected private-key entry, and
writes three files into the app keys directory:

| File | Contents |
| --- | --- |
| `<profile>.p12` | PKCS#12 store with the private key and full certificate chain, protected by the passphrase entered in the dialog (minimum 6 characters). |
| `<profile>-cert.pem` | The certificate chain as PEM blocks, leaf first. |
| `<profile>-key.pem` | The private key as unencrypted PKCS#8 PEM (`BEGIN PRIVATE KEY`). |

- Source formats: JKS, BKS and PKCS#12/PFX. The loader probes all three, so an
  unknown extension still works.
- A blank alias (PK8/PEM profiles) picks the first private-key entry.
- The source store passphrase comes from the saved profile; the export
  passphrase only protects the new PKCS#12 file.
- Existing names get `-1`, `-2` … appended, so repeated exports never overwrite
  each other.
- The unencrypted key PEM exists for toolchains that require it (for example
  `apksigner` accepts the PKCS#12 directly). Keep it in app-private storage;
  the PKCS#12 file is the protected copy.

Errors surface as plain messages: wrong password, missing key entry, unreadable
store.

## Import

Accepts a PKCS#12/PFX/JKS/BKS file from anywhere the file picker can reach,
rewrites it as a local PKCS#12 file in the app keys directory, verifies the
copy by re-opening it and unlocking the private key, then saves a signing
profile with the same passphrase so it is immediately selectable.

- Aliases are preserved from the source store.
- The profile label is the source file name plus the alias.
- Verification happens before the profile is saved; a failed verify leaves no
  profile behind.

PEM import (`importPem`) builds the PKCS#12 container from a certificate PEM and
a PKCS#8 (`PRIVATE KEY`) or PKCS#1 (`RSA PRIVATE KEY`) key. Encrypted PKCS#8 is
rejected with a message that points at the PKCS#12 route.

## Tests

Host (`SigningMaterialIOTest`, 9 cases):

- JKS → PKCS#12 + PEM: store opens with the export passphrase, subject and
  serial match, private key PEM header is correct.
- PEM → PKCS#12: imported key signs data that the imported certificate
  verifies (SHA-256/RSA).
- JKS imported as PKCS#12 with alias preserved.
- Wrong import passphrase fails.
- BKS source exports.
- Repeated exports get distinct names (`-1` suffix).
- Empty export passphrase is rejected.
- `sanitize` keeps `[A-Za-z0-9._-]`, replaces runs, falls back for junk.
- Blank alias picks the single entry.

Device (`SigningMaterialDeviceTest`, 1 case, RMX3939 / Android 16): the whole
JKS → PKCS#12 + PEM → import roundtrip runs under the real Android runtime and
BouncyCastle provider, then asserts the imported entry exists.

`:app:assembleFullDebug` green.

## Files

- `util/security/SigningMaterialIO.java` — export/import core, no Android types.
- `ui/common/SigningProfilesDialog.java` — header Import button, per-row Export
  action, passphrase prompts, IO executor calls.
- `res/values/strings.xml` — dialog labels and result messages.
- `test/.../SigningMaterialIOTest.java` — 9 JVM cases.
- `androidTest/.../SigningMaterialDeviceTest.java` — device roundtrip.
