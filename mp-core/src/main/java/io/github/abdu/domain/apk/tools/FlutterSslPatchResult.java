package io.github.abdu.domain.apk.tools;

import io.github.abdu.domain.apk.flutter.FlutterSslPatcher;

/**
 * Outcome of patching one libflutter.so image.
 *
 * <p>Carries machine fields only. UI layers assemble user-visible prose.
 */
public record FlutterSslPatchResult(
        FlutterSslPatcher.Outcome outcome,
        long offset,
        String architecture,
        int machine,
        int matchCount) {
    public FlutterSslPatchResult {
        architecture = architecture == null ? "" : architecture;
    }

    public boolean success() {
        return outcome == FlutterSslPatcher.Outcome.PATCHED
                || outcome == FlutterSslPatcher.Outcome.ALREADY_PATCHED;
    }
}