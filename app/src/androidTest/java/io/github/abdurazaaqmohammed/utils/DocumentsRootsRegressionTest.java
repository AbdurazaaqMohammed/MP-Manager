package io.github.abdurazaaqmohammed.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.provider.DocumentsContract;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.provider.StorageDocumentsProvider;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DocumentsRootsRegressionTest {
    @Test public void rootsFollowSettingsWithoutRequiringShizuku() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        String originalMode = preferences.getString("working_mode", null);
        boolean hadToggle = preferences.contains("shizuku_file_ops");
        boolean originalToggle = preferences.getBoolean("shizuku_file_ops", false);
        var saved = new java.util.HashMap<>(preferences.getAll());
        try {
            preferences.edit().putString("working_mode", "shizuku")
                    .putBoolean("shizuku_file_ops", true)
                    .putBoolean("root_channel_enabled", false)
                    .putBoolean("shizuku_channel_enabled", true).commit();
            // This must work with no Shizuku service, grant or live binder.
            assertTrue(PrivilegeManager.Files.fileOpsConfigured(context));
            StorageDocumentsProvider provider = new StorageDocumentsProvider();
            android.content.pm.ProviderInfo info = new android.content.pm.ProviderInfo();
            info.authority = context.getPackageName() + ".documents";
            info.exported = true;
            info.grantUriPermissions = true;
            info.readPermission = "android.permission.MANAGE_DOCUMENTS";
            info.writePermission = "android.permission.MANAGE_DOCUMENTS";
            provider.attachInfo(context, info);
            try (Cursor roots = provider.queryRoots(null)) {
                assertEquals("The provider exposes one internal root for every privilege configuration", 1, roots.getCount());
                assertTrue(roots.moveToFirst());
                assertEquals("primary", roots.getString(roots.getColumnIndexOrThrow(
                        DocumentsContract.Root.COLUMN_ROOT_ID)));
            }
            preferences.edit().putBoolean("shizuku_file_ops", false).commit();
            assertFalse(PrivilegeManager.Files.fileOpsConfigured(context));
            try (Cursor roots = provider.queryRoots(null)) {
                assertEquals(1, roots.getCount());
            }
        } finally {
            SharedPreferences.Editor restore = preferences.edit();
            if (originalMode == null) restore.remove("working_mode");
            else restore.putString("working_mode", originalMode);
            if (hadToggle) restore.putBoolean("shizuku_file_ops", originalToggle);
            else restore.remove("shizuku_file_ops");
            for (String key : new String[]{"root_channel_enabled", "shizuku_channel_enabled", "privilege_channels_migrated"}) {
                if (saved.containsKey(key)) restore.putBoolean(key, (Boolean) saved.get(key));
                else restore.remove(key);
            }
            restore.commit();
        }
    }
}
