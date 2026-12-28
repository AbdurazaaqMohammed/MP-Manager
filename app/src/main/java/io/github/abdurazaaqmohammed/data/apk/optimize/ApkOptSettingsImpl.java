package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSettings;
import io.github.abdurazaaqmohammed.feature.apk.ApkOptimizeDialog;
import io.github.abdurazaaqmohammed.feature.apk.ApkOptimizer;

/** SharedPreferences-backed settings adapter using the legacy key names and defaults. */
public final class ApkOptSettingsImpl implements ApkOptSettings {
    private final SharedPreferences prefs;

    public ApkOptSettingsImpl(Context context) {
        Context app = context.getApplicationContext();
        this.prefs = PreferenceManager.getDefaultSharedPreferences(app != null ? app : context);
    }

    private boolean getBool(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    private void putBool(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    @Override
    public boolean isAutosign() {
        return getBool("autosign", true);
    }

    @Override
    public void setAutosign(boolean value) {
        putBool("autosign", value);
    }

    @Override
    public boolean isDeleteFilesEnabled() {
        return getBool("delFiles", true);
    }

    @Override
    public void setDeleteFilesEnabled(boolean value) {
        putBool("delFiles", value);
    }

    @Override
    public boolean isDeepOptimizeEnabled() {
        return getBool("deep_optimize", false);
    }

    @Override
    public void setDeepOptimizeEnabled(boolean value) {
        putBool("deep_optimize", value);
    }

    @Override
    public boolean isDeepOptRemoveResources() {
        return getBool("deep_opt_remove_resources", false);
    }

    @Override
    public void setDeepOptRemoveResources(boolean value) {
        putBool("deep_opt_remove_resources", value);
    }

    @Override
    public boolean isDeepOptSafeMode() {
        return getBool("deep_opt_safe_mode", true);
    }

    @Override
    public void setDeepOptSafeMode(boolean value) {
        putBool("deep_opt_safe_mode", value);
    }

    @Override
    public boolean isDeepOptPreserveDebug() {
        return getBool("deep_opt_preserve_debug", true);
    }

    @Override
    public void setDeepOptPreserveDebug(boolean value) {
        putBool("deep_opt_preserve_debug", value);
    }

    @Override
    public boolean isDeepOptRemoveClasses() {
        return getBool("deep_opt_remove_classes", true);
    }

    @Override
    public void setDeepOptRemoveClasses(boolean value) {
        putBool("deep_opt_remove_classes", value);
    }

    @Override
    public boolean isDeepOptRemoveMethods() {
        return getBool("deep_opt_remove_methods", true);
    }

    @Override
    public void setDeepOptRemoveMethods(boolean value) {
        putBool("deep_opt_remove_methods", value);
    }

    @Override
    public boolean isDeepOptRemoveFields() {
        return getBool("deep_opt_remove_fields", true);
    }

    @Override
    public void setDeepOptRemoveFields(boolean value) {
        putBool("deep_opt_remove_fields", value);
    }

    @Override
    public int getDeepOptMaxPasses() {
        return clampDeepOptMaxPasses(prefs.getInt("deep_opt_max_passes", 0));
    }

    @Override
    public void setDeepOptMaxPasses(int value) {
        prefs.edit().putInt("deep_opt_max_passes", clampDeepOptMaxPasses(value)).apply();
    }

    @Override
    public int clampDeepOptMaxPasses(int value) {
        return Math.max(0, Math.min(MAX_PASSES_LIMIT, value));
    }

    @Override
    public List<String> getFilesToDelete() {
        Set<String> resolved = ApkOptimizer.resolveFilesToDelete(prefs);
        List<String> list = new ArrayList<>(resolved);
        Collections.sort(list);
        return list;
    }

    @Override
    public void setFilesToDelete(List<String> values) {
        Set<String> set = values == null ? new HashSet<String>() : new HashSet<>(values);
        prefs.edit().putStringSet("filesToDelete", set).apply();
    }

    @Override
    public List<String> defaultFilesToDelete() {
        return new ArrayList<>(Arrays.asList(ApkOptimizer.DEFAULT_FILES_TO_DELETE));
    }

    @Override
    public String regexRuleBody(String entry) {
        try {
            Method method = ApkOptimizeDialog.class.getDeclaredMethod("regexRuleBody", String.class);
            method.setAccessible(true);
            return (String) method.invoke(null, entry);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IllegalStateException("regexRuleBody failed", e);
        }
    }

    @Override
    public void validateFilesToDeleteEntry(String entry) throws PatternSyntaxException {
        String body = regexRuleBody(entry);
        if (body != null) Pattern.compile(body);
    }

    @Override
    public boolean isProtectSkipManifest() {
        return getBool("skipManifest", false);
    }

    @Override
    public void setProtectSkipManifest(boolean value) {
        putBool("skipManifest", value);
    }

    @Override
    public boolean isProtectConfuseZip() {
        return getBool("confuseZip", false);
    }

    @Override
    public void setProtectConfuseZip(boolean value) {
        putBool("confuseZip", value);
    }

    @Override
    public int getProtectDexLevel() {
        return prefs.getInt("dexLevel", 0);
    }

    @Override
    public void setProtectDexLevel(int value) {
        prefs.edit().putInt("dexLevel", value).apply();
    }

    @Override
    public boolean isForceOutput() {
        return getBool("flagForce", false);
    }

    @Override
    public void setForceOutput(boolean value) {
        putBool("flagForce", value);
    }

    @Override
    public boolean isDptSign() {
        return getBool("dptSign", true);
    }

    @Override
    public void setDptSign(boolean value) {
        putBool("dptSign", value);
    }

    @Override
    public boolean isDptKeepClasses() {
        return getBool("dptKeepClasses", false);
    }

    @Override
    public void setDptKeepClasses(boolean value) {
        putBool("dptKeepClasses", value);
    }

    @Override
    public boolean isDptSmaller() {
        return getBool("dptSmaller", false);
    }

    @Override
    public void setDptSmaller(boolean value) {
        putBool("dptSmaller", value);
    }

    @Override
    public boolean isDptDebuggable() {
        return getBool("dptDebuggable", false);
    }

    @Override
    public void setDptDebuggable(boolean value) {
        putBool("dptDebuggable", value);
    }
}
