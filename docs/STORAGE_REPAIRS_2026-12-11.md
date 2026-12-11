# Storage repairs — 2026-12-11

Worktree: `.slim/worktrees/fix-storage`, branch `review/fix-storage`. Base is pinned to `45f3851cca5981013e24c3ad652a698f9fed728e`; `origin/main` subsequently moved during other work. All changes are local. Root checkout/UI work and shared components were not edited.

## Commits

| Commit | Purpose |
| --- | --- |
| `19aad9f2483cc932279cdba5b7788e22873e7fb2` | Merge PR 204, head `dfb4eabbd04ce3513163cfa338ce6bc803b2d5f9`. |
| `e1adfaa73b017f019525ba4562974c6f12ce2d29` | Then merge PR 208, head `b1fef27cdb7f91c29b6218ed57fbd82eee3f6d13`. |
| `540b496fa448fb7c4ec412823197d62df8978f6b` | Repair S3 operations, registry regression and configurable region. Includes reviewed designer field/string changes. |
| `95ee9bd0a10986866407ea1c6ec9c23e92cc97e1` | Repair archive creation through the shared add/sign/writeback flow; add transaction helper and focused fixtures. |

The following evidence commit contains this report, `tools/test-storage-host.ps1`, and removal of inherited S3 trailing blank lines.

## Changes by path

Java paths below start at `app/src/main/java/io/github/abdurazaaqmohammed/`.

- `feature/files/network/s3/S3RemoteClient.java`: destination preflight plus signed conditional `PutObject` for upload, marker creation and rename copies; marker/implied-directory stat; normalized, deduplicated and fully paginated listings; strict continuation progress; prefix containment; exact marker inclusion; 1,000-object delete batches and per-object error detection. Folder rename deletes only the collected source-key snapshot after every copy succeeds.
- Rename copies use a bounded disk spool and `If-None-Match: *`, carrying content headers and user metadata. AWS documents destination conditions on `CopyObject`, but R2 documents only source conditions there. Conditional PUT avoids relying on an unsupported copy condition. Rename reads request identity encoding to preserve stored bytes.
- `feature/files/network/NetworkProtocolRegistry.java`: retain S3 in the built-in registry and update its description.
- `feature/files/network/NetworkConnectionsDialog.java` and `app/src/main/res/values/network_strings.xml`: designer's existing domain field is visible as **Region** for S3, with text input. Existing profile read/save uses `domain`, which already feeds `S3NetworkProtocol.connect`. Help explains the default, AWS regions and R2 `auto`. No layout/component redesign.
- `ui/main/FileOperationsHelper.java`: create stages an empty named file/folder and invokes the existing add dialog/flow. Compression, password prompt/retry, `SignWrapper.requireAuth/signApk`, backup routine and `offerOuterUpdate` are shared. Signing authentication occurs before mutation; destination pane is explicit for create versus inter-pane copy. Creation rechecks collisions at write time, verifies encrypted-archive passwords before writing, and restores the password cache for the new archive version.
- `util/archive/ArchiveEntryCreation.java`: suffix allocation recognizes implied directories and both separator spellings; reject occupied targets/file parents. Creation edits/signs a private sibling, observes cancellation, retains existing `.bak`, removes incomplete new backups, detects size/mtime changes, and commits by atomic replacement. APK v4 sidecars follow the committed APK; working files and signing temporaries are cleaned after failure/cancel.
- `ui/main/MainActivity.java`: PR 208's create menu routing retained; no additional edits beyond that merge.
- Tests: `app/src/test/java/io/github/abdurazaaqmohammed/feature/files/network/{NetworkProtocolRegistryTest.java,s3/S3SignerTest.java,s3/S3RemoteClientTest.java}`, `app/src/test/java/io/github/abdurazaaqmohammed/util/archive/ArchiveEntryCreationTest.java`, and `app/src/androidTest/java/io/github/abdurazaaqmohammed/ui/main/ArchiveEntryCreationInstrumentedTest.java`.

## Executed validation

From the storage worktree, using installed OpenJDK **25.0.2**, Java source release **17**:

```powershell
& ./tools/test-storage-host.ps1 |
    Tee-Object -FilePath 'C:/Users/zaqas/AppData/Local/Temp/opencode/mp-storage-host-final.log'
git diff --check 45f3851c HEAD
```

The host script compiles the exact selected production/test Java source with cached dependencies. It extracts OkHttp **5.5.0** from the cached Android AAR and uses cached MockWebServer **5.5.0**, zip4j **2.11.6**, JUnit **4.13.2**, and protocol dependencies; it invokes no Gradle task and downloads nothing. Only generated resource integer IDs and a harness-local `Build.VERSION.SDK_INT=0` are supplied, so Android OkHttp selects its documented JVM fallback. Existing test `android.util.Log` is used. The shared APK-test SDK-35 stub and production sources are not rewritten. Each invocation uses a fresh approved temporary directory.

Result: **47 tests passed, zero failures**:

| Suite | Passed | Coverage |
| --- | ---: | --- |
| `S3SignerTest` | 5 | AWS published SigV4 vector, hash, URI/query encoding and headers. |
| `S3RemoteClientTest` | 15 | Actual signed HTTP with profile-configured nondefault region, Unicode/reserved keys and metadata; markers/implied folders; rename/delete; destination conflicts and races; failures preserve source; paginated listing/copy/delete; new source keys preserved; malformed/repeated tokens; 1,203-key delete batching; authorization/per-object errors. |
| `NetworkProtocolRegistryTest` | 17 | Four built-ins, S3 labels/dispatch/profile region identity, unknown protocol, existing SMB/SFTP/WebDAV validation and custom registry cases. |
| `ArchiveEntryCreationTest` | 10 | Implied/explicit collisions and recheck, empty file/folder placement, AES/ZipCrypto preservation, backups, cancellation, signing/partial-backup failure, concurrent change guard, nested payload reopen, APK sign-step ordering/v4 sidecar. |

The runner also parses four Android integration sources with `JavacTask.parse`: `FileOperationsHelper`, `MainActivity`, `NetworkConnectionsDialog`, and `ArchiveEntryCreationInstrumentedTest`. **Syntax passed**; this is not Android type checking or compilation.

`network_strings.xml` parsed with PowerShell `[xml]`; one S3 Region label is present. Final pinned-base `git diff --check` passed after removing inherited blank lines at the S3 file end. No shared-dialog/layout/drawable paths changed.

Initial standalone HTTP runs failed during Android OkHttp platform bootstrap (missing Android framework classes); the isolated SDK-0 harness resolved this. An initial request assertion also exposed consumption of MockWebServer's recorded body in the fixture; fixture reads now clone it. Neither failure is presented as a passing run.

## Deferred validation and limits

- **No Gradle, device/emulator, GitHub publication or external bucket calls ran.** The parent owns final combined build and runtime validation.
- Four new Android fixtures are **source/syntax checked only, unrun**: actual nested create/outer-update/reopen; implied-folder suffix; encrypted create/password and add cancellation/backup; APK create with configured autosign and `ApkVerifier`. The host APK test exercises transaction/order and a sidecar stand-in, not real authentication or cryptographic signing. The host nested fixture manually replaces the outer entry; actual `offerOuterUpdate` UI is covered only by the unrun Android fixture.
- Parent should include the four listed host suites and `ArchiveEntryCreationInstrumentedTest` in its assigned checks. Normal Android compilation remains required, particularly for the add-flow refactor and NIO desugaring/runtime behavior.
- S3 rename now downloads/reuploads one object at a time and needs temporary disk capacity. It preserves bytes, content headers and user metadata; no ACL/tag/storage-class or multipart parity is claimed. Conditional writes require the provider's standard `PutObject` precondition support. Folder rename is a sequence, not a transaction: a partial copy failure can leave new target copies while retaining source; a partial delete can leave both. Concurrent rewrites of existing source keys are not isolated.
- Archive creation needs a writable sibling and atomic filesystem replacement; unsupported atomic move fails without falling back to truncating the source. Size/mtime checks catch ordinary external changes but are not a filesystem lock. Full SAF/root/large-archive/lifecycle/theme acceptance remains the parent's runtime scope. Backups retain the existing archive-level `.bak` convention.

References used for conditional write semantics: [AWS CopyObject](https://docs.aws.amazon.com/AmazonS3/latest/API/API_CopyObject.html) and [R2 S3 compatibility](https://developers.cloudflare.com/r2/api/s3/api/).
