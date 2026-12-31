package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;

/** Delegates the UI-prefs port to {@link UiPrefs}; read logic stays unchanged. */
public final class UiPrefsPortImpl implements UiPrefsPort {

    private final Context ctx;

    public UiPrefsPortImpl(Context context) {
        this.ctx = context.getApplicationContext();
    }

    @Override
    public int scale() {
        return UiPrefs.getScale(ctx);
    }

    @Override
    public int maxLines() {
        return UiPrefs.getMaxLines(ctx);
    }

    @Override
    public float nameSize(int scale) {
        return UiPrefs.nameSize(scale);
    }

    @Override
    public float dateSize(int scale) {
        return UiPrefs.dateSize(scale);
    }

    @Override
    public int iconDp(int scale) {
        return UiPrefs.iconDp(ctx, scale);
    }

    @Override
    public int rowPaddingVerticalPx(int scale) {
        return UiPrefs.rowPaddingVerticalPx(ctx, scale);
    }

    @Override
    public int rowMinHeightPx(int scale) {
        return UiPrefs.rowMinHeightPx(ctx, scale);
    }

    @Override
    public String folderAnim() {
        return UiPrefs.folderAnim(ctx);
    }

    @Override
    public int folderSizeMode() {
        return UiPrefs.folderSizeMode(ctx);
    }

    @Override
    public boolean iconTapTogglesSelection() {
        return UiPrefs.iconTapTogglesSelection(ctx);
    }

    @Override
    public String conflictNamingStyle() {
        return UiPrefs.conflictNamingStyle(ctx);
    }

    @Override
    public boolean genBackup() {
        return UiPrefs.genBackup(ctx);
    }

    @Override
    public boolean confirmDelete() {
        return UiPrefs.confirmDelete(ctx);
    }

    @Override
    public boolean showRestoreDialog() {
        return UiPrefs.showRestoreDialog(ctx);
    }

    @Override
    public boolean showFilePermissions() {
        return UiPrefs.showFilePermissions(ctx);
    }

    @Override
    public String fileIconStyle() {
        return UiPrefs.fileIconStyle(ctx);
    }

    @Override
    public String datePattern() {
        return UiPrefs.getDatePattern(ctx);
    }

    @Override
    public String formatDate(long timeMillis) {
        return UiPrefs.formatDate(ctx, timeMillis);
    }

    @Override
    public String formatDate(String pattern, long timeMillis) {
        return UiPrefs.formatDate(pattern, timeMillis);
    }

    @Override
    public boolean isMinimizedProcessesInLeftMenu() {
        return UiPrefs.isMinimizedProcessesInLeftMenu(ctx);
    }

    @Override
    public boolean isMinimizedProcessesIndividual() {
        return UiPrefs.isMinimizedProcessesIndividual(ctx);
    }

    @Override
    public File frameworkDir() {
        return UiPrefs.frameworkDir(ctx);
    }

    @Override
    public File keysDir() {
        return UiPrefs.keysDir(ctx);
    }

    @Override
    public String startupMode(boolean pane1) {
        return UiPrefs.startupMode(ctx, pane1);
    }

    @Override
    public boolean deferredArchiveSave() {
        return UiPrefs.deferredArchiveSave(ctx);
    }

    @Override
    public boolean smallerFontInTightButtons() {
        return UiPrefs.smallerFontInTightButtons(ctx);
    }

    @Override
    public String appPathDir() {
        return UiPrefs.appPathDir(ctx, UiPrefs.defaultAppDir());
    }
}