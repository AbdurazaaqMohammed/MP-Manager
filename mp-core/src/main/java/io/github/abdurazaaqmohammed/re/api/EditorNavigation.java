package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.util.ArrayList;

import androidx.annotation.Nullable;

/** Builds intents for the DEX editor activities and exposes their result keys. */
public interface EditorNavigation {

    /** Result extra keys of the ARSC translation screen. Do not rename. */
    String EXTRA_ARSC_APPLIED_COUNT = "arscAppliedCount";
    String EXTRA_ARSC_SAVED_TO_DISK = "arscSavedToDisk";

    @Nullable
    Intent dexEditorIntent(Context context, int theme, ArrayList<String> dexPaths,
            @Nullable Integer openTab, @Nullable File zipFile, @Nullable String zipEntryPath,
            boolean javaMode);

    @Nullable
    Intent dexTranslationIntent(Context context, int theme, ArrayList<String> dexPaths,
            @Nullable File zipFile, @Nullable String zipEntryPath);

    @Nullable
    Intent arscTranslationModeIntent(Context context, File arscFile, String packageName,
            @Nullable String qualifiers, @Nullable String title, long sessionId,
            @Nullable File apkFile, @Nullable String zipEntryPath);

    @Nullable
    Intent apkXmlTranslationIntent(Context context, File apkFile);

    @Nullable
    Intent dexEditorSwitchIntent(Context context, ArrayList<String> dexPaths,
            @Nullable String scopeKey, @Nullable File zipFile, @Nullable String zipEntryPath);

    // Keep the type inline so re/ does not import android.app.Activity.
    Class<? extends android.app.Activity> dexEditorActivityClass();
}
