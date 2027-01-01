package io.github.abdurazaaqmohammed.domain.apk.tools;

/** Log text for the toast injection and removal tools. */
public interface ToastToolTextPort {

    /** Resolves {@code logger_patching} for one dex entry name. */
    String patching(String entryName);

    /** Resolves {@code logger_saved_to} for one output file name. */
    String savedTo(String fileName);

    /** Resolves {@code logger_injected_toast} for one class descriptor. */
    String injectedToast(String classDescriptor);

    /** Resolves {@code logger_removed_toast} for one smali file name. */
    String removedToast(String smaliFileName);

    /** Resolves {@code logger_modified_dex} for the modified dex count. */
    String modifiedDex(int count);

    /** Resolves {@code logger_target_dex} for the matching dex count. */
    String targetDex(int count);
}
