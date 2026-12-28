package io.github.abdurazaaqmohammed.re.api;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Boundary contract for binary APK XML translation scan indices exposed
 * through {@link ReGateway} so UI screens never import {@code re.translation.*}.
 */
public interface ApkXmlTranslationDoc {

    /** Progress hook for APK XML entry rewriting. */
    interface ProgressCallback {
        void onProgress(int done, int total, String entryName);
    }

    /** Summary returned after rebuilding an APK with translated binary XML entries. */
    final class SaveResult {
        public final int modifiedEntries;
        public final int replacedOccurrences;

        public SaveResult(int modifiedEntries, int replacedOccurrences) {
            this.modifiedEntries = modifiedEntries;
            this.replacedOccurrences = replacedOccurrences;
        }
    }

    List<String> getUniqueStrings();

    Map<String, String> getSectionByString();

    SaveResult applyToApk(File outputApk,
                          Map<String, String> changes,
                          TransferControl control,
                          ProgressCallback progress) throws IOException;
}
