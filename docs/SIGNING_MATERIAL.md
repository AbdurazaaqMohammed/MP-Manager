# Signing material export and import

Portable certificate/key backup for saved signing profiles. Reachable from
**Signing profiles → Export** on a row and **Signing profiles → Import key** in
the header.

The profile itself (key path, alias, passphrase) lives in the encrypted
credential vault; this feature makes the key material portable so the same
signing identity can be used on another device or restored after a reinstall.

## Export

Reads the profile's key file, unlocks the selected private-key entry, and
writes two files into the app keys directory:

| File | Contents |
| --- | --- |
| `<profile>.p12` | PKCS#12 store with the private key and full certificate chain, protected by the passphrase entered in the dialog (minimum 6 characters). |
| `<profile>-cert.pem` | The public certificate chain as PEM blocks, leaf first. |

- Source formats: JKS, BKS and PKCS#12/PFX. The loader probes all three, so an
  unknown extension still works.
- A blank alias picks the first private-key entry.
- The source store passphrase comes from the saved profile; the export
  passphrase only protects the new PKCS#12 file.
- Existing names get `-1`, `-2` … appended, so repeated exports never overwrite
  each other.
- The private key is exported only inside the protected PKCS#12 file. No
  unencrypted private-key file is written. Import the `.p12` on the receiving
  device to restore the signing identity.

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

Host (`SigningMaterialIOTest`, 11 cases):

- JKS → protected PKCS#12 + public certificate PEM: exactly two files, no
  plaintext PKCS#8 bytes, private-key PEM blocks or Base64 private key in
  either file. The source passphrase, empty passphrase and missing passphrase
  cannot open the exported store; the export passphrase succeeds.
- Protected PKCS#12 export → import: alias, private key and certificate match
  the source; the restored key signs data verified by the source certificate
  (SHA-256/RSA).
- External PKCS#8 and PKCS#1 PEM fixtures → PKCS#12: imported keys retain the
  signing identity and sign data verified by the source certificate.
- JKS imported as PKCS#12 with alias preserved.
- Wrong import passphrase fails.
- BKS source exports.
- Repeated exports get distinct names (`-1` suffix).
- Empty export passphrase is rejected.
- `sanitize` keeps `[A-Za-z0-9._-]`, replaces runs, falls back for junk.
- Blank alias picks the single entry.

Device (`SigningMaterialDeviceTest`, 1 case): the JKS → protected PKCS#12 +
public certificate PEM → PKCS#12 import roundtrip checks the exact file count,
absence of plaintext key material, passphrase protection, restored key and
certificate identity, and signing under the Android runtime and bundled
BouncyCastle provider.

Run the targeted regressions:

```powershell
.\gradlew.bat :app:testFullDebugUnitTest --tests io.github.abdurazaaqmohammed.util.security.SigningMaterialIOTest
.\gradlew.bat :app:connectedFullDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=io.github.abdurazaaqmohammed.util.security.SigningMaterialDeviceTest
```

## Files

- `util/security/SigningMaterialIO.java` — export/import core, no Android types.
- `ui/common/SigningProfilesDialog.java` — header Import button, per-row Export
  action, passphrase prompts, IO executor calls.
- `res/values/strings.xml` — dialog labels and result messages.
- `test/.../SigningMaterialIOTest.java` — 11 JVM cases.
- `androidTest/.../SigningMaterialDeviceTest.java` — device roundtrip.
