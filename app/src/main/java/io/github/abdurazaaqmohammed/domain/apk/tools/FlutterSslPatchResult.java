package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Outcome of patching one libflutter.so image.
 */
public record FlutterSslPatchResult(
        boolean success,
        long offset,
        String architecture,
        String message) {
    public FlutterSslPatchResult {
        architecture = architecture == null ? "" : architecture;
        message = message == null ? "" : message;
    }

}
