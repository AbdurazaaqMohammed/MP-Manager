package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.feature.apk.OverlayProfiles;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayProfileStore;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Profile repository adapter delegating persistence to the shared profile storage. */
public final class OverlayProfileStoreImpl implements OverlayProfileStore {

    private final Context appContext;

    public OverlayProfileStoreImpl() {
        this(null);
    }

    public OverlayProfileStoreImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public List<String> toastNames() {
        if (appContext == null) return Collections.emptyList();
        List<String> names = OverlayProfiles.toastNames(appContext);
        return names == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(names));
    }

    @Override
    public List<String> dialogNames() {
        if (appContext == null) return Collections.emptyList();
        List<String> names = OverlayProfiles.dialogNames(appContext);
        return names == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(names));
    }

    @Override
    public OverlayToastSpec getToast(String name) {
        if (appContext == null || name == null) return null;
        return OverlaySpecMapper.fromToast(OverlayProfiles.getToast(appContext, name));
    }

    @Override
    public OverlayDialogSpec getDialog(String name) {
        if (appContext == null || name == null) return null;
        return OverlaySpecMapper.fromDialog(OverlayProfiles.getDialog(appContext, name));
    }

    @Override
    public void putToast(String name, OverlayToastSpec options) {
        if (appContext == null || name == null || options == null) return;
        OverlayProfiles.putToast(appContext, name, OverlaySpecMapper.toToast(options));
    }

    @Override
    public void putDialog(String name, OverlayDialogSpec options) {
        if (appContext == null || name == null || options == null) return;
        OverlayProfiles.putDialog(appContext, name, OverlaySpecMapper.toDialog(options));
    }

    @Override
    public void removeToast(String name) {
        if (appContext == null || name == null) return;
        OverlayProfiles.removeToast(appContext, name);
    }

    @Override
    public void removeDialog(String name) {
        if (appContext == null || name == null) return;
        OverlayProfiles.removeDialog(appContext, name);
    }
}
