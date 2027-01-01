package io.github.abdurazaaqmohammed.i18n;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.LocaleManager;
import android.os.Build;
import android.os.LocaleList;
import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

@SdkSuppress(minSdkVersion = 29)
public class UkrainianPackInstrumentedTest {
    private final Instrumentation runner = InstrumentationRegistry.getInstrumentation();

    @Test public void pickerLoadsUkrainianAndKeepsItAfterRecreation() throws Exception {
        Context app = runner.getTargetContext();
        assertTrue(app.getPackageName().endsWith(".editorregression"));
        assertFalse("Do not overwrite an installed pack", LanguagePacks.isInstalled(app, "uk"));
        LocaleListCompat before = applicationLocales(app);
        try (InputStream input = runner.getContext().getAssets().open("uk.json")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            FileUtils.copyFile(input, bytes);
            assertEquals("uk", LanguagePacks.importPack(app, bytes.toByteArray()));
        }
        MainSettingsActivity settings = null;
        String[] activeBefore = new String[1];
        try {
            settings = (MainSettingsActivity) runner.startActivitySync(new Intent(app, MainSettingsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            runner.waitForIdleSync();
            activeBefore[0] = LanguagePacks.activeLocaleTag();
            MainSettingsActivity initial = settings;
            runner.runOnMainSync(() -> assertTrue(initial.findViewById(R.id.languageSelect).performClick()));
            runner.waitForIdleSync();
            settings = recreateAfter(this::pickUkrainian);
            assertEquals("uk", LanguagePacks.activeLocaleTag());
            Resources res = settings.getResources();
            assertEquals("Мова", res.getString(R.string.language));
            assertEquals("Вибрано 1 файл", res.getQuantityString(R.plurals.file_tools_selected, 1, 1));
            assertEquals("Вибрано 2 файли", res.getQuantityString(R.plurals.file_tools_selected, 2, 2));
            assertEquals("Вибрано 11 файлів", res.getQuantityString(R.plurals.file_tools_selected, 11, 11));
            assertEquals("Вибрано 21 файл", res.getQuantityString(R.plurals.file_tools_selected, 21, 21));
            assertEquals("FTP (без шифрування)", res.getStringArray(R.array.ftp_security_options)[0]);
            assertEquals("MP Manager", res.getString(R.string.app_name));
            settings = recreateAfter(settings::recreate);
            assertEquals("Налаштування", settings.getString(R.string.settings));
            MainSettingsActivity restored = settings;
            runner.runOnMainSync(() -> {
                com.google.android.material.bottomnavigation.BottomNavigationView bar =
                        restored.findViewById(R.id.settingsBottomNav);
                assertEquals("Загальне", bar.getMenu().findItem(R.id.nav_general).getTitle().toString());
            });
        } finally {
            try {
                runner.runOnMainSync(() -> {
                    if (Build.VERSION.SDK_INT >= 33) {
                        app.getSystemService(LocaleManager.class).setApplicationLocales(
                                LocaleList.forLanguageTags(before.toLanguageTags()));
                    } else {
                        AppCompatDelegate.setApplicationLocales(before);
                    }
                });
                runner.waitForIdleSync();
                assertEquals("Restore application locales", before.toLanguageTags(),
                        applicationLocales(app).toLanguageTags());
                runner.runOnMainSync(() -> LanguagePacks.sync(app));
                assertEquals("Restore the active language pack", activeBefore[0], LanguagePacks.activeLocaleTag());
            } finally {
                try {
                    assertTrue(LanguagePacks.removeCustomPack(app, "uk"));
                    assertFalse("Remove the test pack", LanguagePacks.isInstalled(app, "uk"));
                } finally {
                    runner.runOnMainSync(() -> {
                        for (Stage stage : Stage.values()) {
                            for (Activity activity : new ArrayList<>(ActivityLifecycleMonitorRegistry.getInstance()
                                    .getActivitiesInStage(stage))) {
                                if (activity instanceof MainSettingsActivity) activity.finish();
                            }
                        }
                    });
                    runner.waitForIdleSync();
                }
            }
        }
    }

    private LocaleListCompat applicationLocales(Context app) {
        if (Build.VERSION.SDK_INT >= 33) {
            return LocaleListCompat.wrap(app.getSystemService(LocaleManager.class).getApplicationLocales());
        }
        return AppCompatDelegate.getApplicationLocales();
    }

    private MainSettingsActivity recreateAfter(Runnable action) {
        Instrumentation.ActivityMonitor monitor = runner.addMonitor(MainSettingsActivity.class.getName(), null, false);
        try {
            runner.runOnMainSync(action);
            MainSettingsActivity next = (MainSettingsActivity) monitor.waitForActivityWithTimeout(10000);
            assertNotNull("Settings must reopen", next);
            runner.waitForIdleSync();
            return next;
        } finally {
            runner.removeMonitor(monitor);
        }
    }

    private void pickUkrainian() {
        for (View root : WindowInspector.getGlobalWindowViews()) {
            if (pickIn(root)) return;
        }
        fail("The language picker must offer Ukrainian");
    }

    private boolean pickIn(View view) {
        if (view instanceof ListView list) {
            for (int i = 0; i < list.getCount(); i++) {
                if ("Українська".equals(list.getItemAtPosition(i))) {
                    return list.performItemClick(list.getAdapter().getView(i, null, list), i, list.getItemIdAtPosition(i));
                }
            }
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                if (pickIn(group.getChildAt(i))) return true;
            }
        }
        return false;
    }
}
