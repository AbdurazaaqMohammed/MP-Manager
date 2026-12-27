package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.List;
import java.util.regex.PatternSyntaxException;

/** Typed preferences for APK optimize and protect screens (same backing keys as legacy dialogs). */
public interface ApkOptSettings {
    int MAX_PASSES_LIMIT = 5;

    boolean isAutosign();

    void setAutosign(boolean value);

    boolean isDeleteFilesEnabled();

    void setDeleteFilesEnabled(boolean value);

    boolean isDeepOptimizeEnabled();

    void setDeepOptimizeEnabled(boolean value);

    boolean isDeepOptRemoveResources();

    void setDeepOptRemoveResources(boolean value);

    boolean isDeepOptSafeMode();

    void setDeepOptSafeMode(boolean value);

    boolean isDeepOptPreserveDebug();

    void setDeepOptPreserveDebug(boolean value);

    boolean isDeepOptRemoveClasses();

    void setDeepOptRemoveClasses(boolean value);

    boolean isDeepOptRemoveMethods();

    void setDeepOptRemoveMethods(boolean value);

    boolean isDeepOptRemoveFields();

    void setDeepOptRemoveFields(boolean value);

    int getDeepOptMaxPasses();

    void setDeepOptMaxPasses(int value);

    int clampDeepOptMaxPasses(int value);

    /** Sorted files-to-delete rules currently configured. */
    List<String> getFilesToDelete();

    void setFilesToDelete(List<String> values);

    List<String> defaultFilesToDelete();

    /** Returns the regex body for regex-like rules, or null for plain literal rules. */
    String regexRuleBody(String entry);

    /** Compiles the regex body when present; throws PatternSyntaxException on invalid rules. */
    void validateFilesToDeleteEntry(String entry) throws PatternSyntaxException;

    boolean isProtectSkipManifest();

    void setProtectSkipManifest(boolean value);

    boolean isProtectConfuseZip();

    void setProtectConfuseZip(boolean value);

    int getProtectDexLevel();

    void setProtectDexLevel(int value);

    boolean isForceOutput();

    void setForceOutput(boolean value);

    boolean isDptSign();

    void setDptSign(boolean value);

    boolean isDptKeepClasses();

    void setDptKeepClasses(boolean value);

    boolean isDptSmaller();

    void setDptSmaller(boolean value);

    boolean isDptDebuggable();

    void setDptDebuggable(boolean value);
}
