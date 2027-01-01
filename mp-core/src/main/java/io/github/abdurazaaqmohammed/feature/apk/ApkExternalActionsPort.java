package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import java.util.List;

/** Read-only view of external plugin "more" entries for business menu ordering. */
public interface ApkExternalActionsPort {
    record Entry(String id, String title) {}
    List<Entry> apkEntries(Context context);
}