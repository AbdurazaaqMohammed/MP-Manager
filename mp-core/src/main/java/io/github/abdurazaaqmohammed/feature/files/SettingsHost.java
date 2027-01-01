package io.github.abdurazaaqmohammed.feature.files;

import android.content.Intent;

import androidx.activity.result.ActivityResult;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

/** Host port that exposes the MainActivity surface the settings controller drives. */
public interface SettingsHost {

    boolean uiAlive();

    void recreate();

    Class<?> mainActivityClass();

    void refreshMinimizedProcessesUi();

    void refreshBottomBar();

    void reloadPaneHighlight();

    void refreshVisibleFileLists();

    void refreshSidebarAsync(List<String> sectionOrder);

    List<String> getSidebarSectionOrder();

    void refreshRightMenuDrawer();

    void updateArchiveSaveButtons();

    void setSystemTheme(boolean systemTheme);

    boolean isLogEnabled();

    void setLogEnabled(boolean logEnabled);

    boolean isCheckForUpdates();

    void setCheckForUpdates(boolean checkForUpdates);

    File getHomeDir1();

    void setHomeDir1(File homeDir1);

    File getHomeDir2();

    void setHomeDir2(File homeDir2);

    void launchExternalSetting(Intent intent, Consumer<ActivityResult> cb);
}