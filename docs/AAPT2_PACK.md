# AAPT2 runtime pack

The app downloads the pinned pack after user consent.
The pack contains x86_64 and arm64-v8a binaries with 16 KiB segment alignment.
The app checks each binary size and SHA-256 before installation.
The app clears the PIE flag and checks the resulting SHA-256 before execution.
The app retains the earlier Termux pack for 32-bit devices.

The builder uses [android-sdk-tools](https://github.com/lzhiyong/android-sdk-tools) at `6f4be162f0927e1c454eb5b67979c361d9cc8edd`.
Read `tools/aapt2-sources.json` for the 42 source repository revisions.
The build uses NDK `29.0.14206865`, protoc `33.5`, API 24, and the static C++ runtime.
The build excludes unrelated Rust targets and exports `main` for the existing JNI runner.
The archive contains source pins, the build script, and upstream license notices.

Run the script from an MP-Manager checkout on Linux:

```bash
python3 tools/build-aapt2-pack.py --source /opt/aapt2-source --ndk /opt/android-ndk-r29 --protoc /opt/protoc/bin/protoc --out build/aapt2-dist
```

Use an unchanged source checkout for the first build.
Use `--prepared` only when the checkout already contains the upstream build patches.
The published build reused an audited prepared checkout.
The compiled-input audit checked 2,545 source and header inputs.
The audit found no empty inputs or unexplained compiled-input changes.
The archive does not contain a complete source checkout.
Fetch the pinned repositories to rebuild it.

Read the output JSON for binary sizes, hashes, and exported entry offsets.
Publish new assets with new names in the `tool-packs-v1` release.
Do not replace an existing pinned asset.
Update the corresponding pins in `Aapt2BinaryManager` after verification.

Published archive: `aapt2-16k-v1.tar.xz`.
Archive size: 3,281,432 bytes.
Archive SHA-256: `f7185b1a698a1364bbe46b33ba4041e0976787f5e7c90d17cb3f2f1faa47088b`.

The API 31 and API 37 emulators passed consent cancellation and normal verified download.
Both devices passed all 11 optimization, signing, resource decoding, and resource compilation tests.
API 31 uses 4 KiB pages; API 37 uses 16 KiB pages.
The tests use the isolated `.editorregression` package.
The ARM64 binary passed build and segment checks.
This review did not execute the ARM64 binary on an ARM device.
This review did not establish a byte-identical clean source rebuild.
