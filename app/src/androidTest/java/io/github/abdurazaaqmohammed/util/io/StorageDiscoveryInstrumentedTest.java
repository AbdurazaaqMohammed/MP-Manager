package io.github.abdurazaaqmohammed.util.io;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.ui.system.DocumentsBrowserActivity;
import io.github.abdurazaaqmohammed.ui.main.SidebarAdapter;
import io.github.abdurazaaqmohammed.ui.system.DocumentsBrowserActivity;

public class StorageDiscoveryInstrumentedTest {

    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private SharedPreferences prefs;
    private java.util.Map<String, ?> prefsBefore;

    @Before
    public void setUp() {
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        prefsBefore = new java.util.HashMap<>(prefs.getAll());
        prefs.edit().putString("working_mode", "non_root")
                .putBoolean("root_file_ops", false).commit();
    }

    @After
    public void tearDown() {
        prefs.edit().clear().commit();
        for (java.util.Map.Entry<String, ?> e : prefsBefore.entrySet()) {
            Object v = e.getValue();
            if (v instanceof Boolean) prefs.edit().putBoolean(e.getKey(), (Boolean) v).commit();
            else if (v instanceof String) prefs.edit().putString(e.getKey(), (String) v).commit();
        }
    }

    @Test
    public void mountedExternalVolumesAreDetectedWithoutRootOrAllFilesAccess() throws Exception {
        List<StorageUtil.StorageInfo> infos = StorageUtil.getStorageInfos(context);

        StorageManager sm = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
        List<StorageVolume> volumes = sm != null ? sm.getStorageVolumes() : Collections.emptyList();
        int expectedSecondary = 0;
        for (StorageVolume vol : volumes) {
            if (vol.isPrimary()) continue;
            String state = vol.getState();
            if (!Environment.MEDIA_MOUNTED.equals(state)
                    && !Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)) continue;
            String uuid = vol.getUuid();
            if (uuid == null) continue;
            expectedSecondary++;
            boolean found = false;
            for (StorageUtil.StorageInfo si : infos) {
                if (uuid.equals(si.volumeUuid)) {
                    found = true;
                    if (!StorageUtil.isDirectFolderUsable(new File(si.path))) {
                        assertTrue("Unusable direct path needs a hint or a SAF grant",
                                si.description != null || si.grantedTreeUri != null);
                    }
                }
            }
            assertTrue("Secondary volume " + uuid + " must appear in sidebar storage infos", found);
        }
        assertTrue("Emulator provides a secondary volume fixture", expectedSecondary >= 1);
    }

    @Test
    public void addStorageHeaderCallbackAndGrantRecordingWork() throws Exception {
        Uri fakeUri = Uri.parse("content://com.android.externalstorage.documents/tree/0000-0000%3A");
        DocumentsBrowserActivity.recordGrantedTree(context, fakeUri);
        Set<String> granted = context.getSharedPreferences("documents_browser", Context.MODE_PRIVATE)
                .getStringSet("granted_trees", Collections.emptySet());
        assertTrue(granted.contains(fakeUri.toString()));
        SharedPreferences.Editor cleanup = context.getSharedPreferences("documents_browser", Context.MODE_PRIVATE)
                .edit();
        Set<String> next = new LinkedHashSet<>(granted);
        next.remove(fakeUri.toString());
        cleanup.putStringSet("granted_trees", next).commit();

        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();
        android.app.Instrumentation inst = InstrumentationRegistry.getInstrumentation();
        io.github.abdurazaaqmohammed.ui.main.MainActivity main =
                (io.github.abdurazaaqmohammed.ui.main.MainActivity) inst.startActivitySync(
                        new Intent(context, io.github.abdurazaaqmohammed.ui.main.MainActivity.class)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            StorageUtil.StorageInfo si = new StorageUtil.StorageInfo();
            si.name = "Internal";
            si.path = context.getFilesDir().getAbsolutePath();
            AtomicBoolean headerLongPress = new AtomicBoolean(false);
            SidebarAdapter adapter = new SidebarAdapter(main, new SidebarAdapter.Callbacks() {
                @Override public void onEntryClicked(SidebarAdapter.SidebarEntry entry, android.view.View view) {}
                @Override public void onHeaderToggle(SidebarAdapter.SidebarEntry entry) {}
                @Override public void onStorageHeaderLongPressed(android.view.View view) {
                    headerLongPress.set(true);
                }
                @Override public void onEntryStorageLongPressed(SidebarAdapter.SidebarEntry entry, android.view.View view) {}
                @Override public void onEntryLongPressed(SidebarAdapter.SidebarEntry entry, android.view.View view) {}
                @Override public void onEntryDragHandleTouched(SidebarAdapter.SidebarEntry entry, androidx.recyclerview.widget.RecyclerView.ViewHolder holder) {}
                @Override public void onEntryHideRequested(SidebarAdapter.SidebarEntry entry) {}
            });
            adapter.setData(List.of("storage"), false, false, List.of(si),
                    new ArrayList<>(), new java.util.LinkedHashMap<>(), new java.util.LinkedHashMap<>(), false);
            inst.runOnMainSync(() -> {
                android.widget.FrameLayout parent = new android.widget.FrameLayout(main);
                SidebarAdapter.ViewHolder holder = adapter.onCreateViewHolder(parent, adapter.getItemViewType(0));
                adapter.onBindViewHolder(holder, 0);
                holder.itemView.performLongClick();
            });
            assertTrue("Storage header long press invokes callback", headerLongPress.get());
        } finally {
            inst.runOnMainSync(() -> {
                if (!main.isDestroyed()) main.finish();
            });
            inst.waitForIdleSync();
        }
    }

}
