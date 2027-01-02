package io.github.abdu.plugins.ipc;

import android.content.Context;
import io.github.abdu.feature.apk.ApkExternalActionsPort;
import java.util.List;

/** Maps ExternalActions entries onto the domain record. Bound in App.onCreate. */
public final class ExternalActionsEntriesAdapter implements ApkExternalActionsPort {
    @Override public List<Entry> apkEntries(Context context) {
        return ExternalActions.apkEntries(context).stream()
                .map(e -> new Entry(e.id, e.title))
                .toList();
    }
}