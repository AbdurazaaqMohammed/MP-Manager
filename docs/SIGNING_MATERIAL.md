# Signing material export and import

Portable certificate/key backup for saved signing profiles. Reachable from
**Signing profiles → Export** on a row and **Signing profiles → Import key** in the
header. The profile itself lives in the encrypted credential vault. This feature
makes the key material portable. The same signing identity can then be used on
another device or restored after a reinstall.

## Export

Read the profile's key file, unlock the selected private-key entry, and write two
files into the app keys directory:

| File | Contents |
| --- | --- |
| `<profile>.p12` | PKCS#12 store with the private key and full certificate chain, protected by the passphrase entered in the dialog (minimum 6 characters). |
| `<profile>-cert.pem` | The public certificate chain as PEM blocks, leaf first. |

- Source formats: JKS, BKS and PKCS#12/PFX. The loader probes all three, so an
  unknown extension still works.
- A blank alias picks the first private-key entry.
- The source store passphrase comes from the saved profile; the export passphrase
  only protects the new PKCS#12 file.
- Append `-1`, `-2` … to existing names so repeated exports never overwrite each
  other.
- Export the private key only inside the protected PKCS#12 file. Never write an
  unencrypted private-key file. Import the `.p12` on the receiving device to
  restore the signing identity.

Surface errors as plain messages: wrong password, missing key entry, unreadable
store.

## Import

Accept a PKCS#12/PFX/JKS/BKS file from anywhere the file picker can reach. Rewrite
it as a local PKCS#12 file in the app keys directory. Verify the copy by re-opening
it and unlocking the private key. Then save a signing profile with the same
passphrase so it is immediately selectable. Preserve aliases from the source store.
The profile label is the source file name plus the alias. Verify before saving; a
failed verify leaves no profile behind.

PEM import (`importPem`) builds the PKCS#12 container from a certificate PEM. The
key is a PKCS#8 (`PRIVATE KEY`) or PKCS#1 (`RSA PRIVATE KEY`) key. Reject encrypted
PKCS#8 with a message that points at the PKCS#12 route.

## Tests

Host `SigningMaterialIOTest` (11 cases): JKS → protected PKCS#12 + public
certificate PEM with exactly two files and no plaintext key material. The source
passphrase, empty passphrase and missing passphrase cannot open the exported store
while the export passphrase succeeds. Protected PKCS#12 export → import round trip
restores alias, private key and certificate. The restored key signs data verified
by the source certificate (SHA-256/RSA). External PKCS#8 and PKCS#1 PEM fixtures →
PKCS#12 keep the signing identity. JKS imports as PKCS#12 with alias preserved.
Wrong import passphrase fails. BKS source exports. Repeated exports get distinct
names. Empty export passphrase is rejected. `sanitize` keeps `[A-Za-z0-9._-]`.
Blank alias picks the single entry.

Device `SigningMaterialDeviceTest` (1 case): the JKS → protected PKCS#12 + public
certificate PEM → PKCS#12 import round trip under ART. It checks the exact file
count, absence of plaintext key material, and passphrase protection. It also checks
the restored key, certificate identity, and signing.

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
