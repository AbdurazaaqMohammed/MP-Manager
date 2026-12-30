package io.github.abdurazaaqmohammed.data.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayDialogSpec;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayProfileStore;
import io.github.abdurazaaqmohammed.domain.apk.tools.OverlayToastSpec;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Profile repository adapter delegating persistence through the overlay engine port. */
public final class OverlayProfileStoreImpl implements OverlayProfileStore {

    private final OverlayEnginePort overlayEngine;

    public OverlayProfileStoreImpl(Context context, OverlayEnginePort overlayEngine) {
        this.overlayEngine = overlayEngine;
    }

    @Override
    public List<String> toastNames() {
        List<String> names = overlayEngine.toastNames();
        return names == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(names));
    }

    @Override
    public List<String> dialogNames() {
        List<String> names = overlayEngine.dialogNames();
        return names == null ? Collections.<String>emptyList() : Collections.unmodifiableList(new ArrayList<>(names));
    }

    @Override
    public OverlayToastSpec getToast(String name) {
        if (name == null) return null;
        return overlayEngine.getToast(name);
    }

    @Override
    public OverlayDialogSpec getDialog(String name) {
        if (name == null) return null;
        return overlayEngine.getDialog(name);
    }

    @Override
    public void putToast(String name, OverlayToastSpec options) {
        if (name == null || options == null) return;
        overlayEngine.putToast(name, options);
    }

    @Override
    public void putDialog(String name, OverlayDialogSpec options) {
        if (name == null || options == null) return;
        overlayEngine.putDialog(name, options);
    }

    @Override
    public void removeToast(String name) {
        if (name == null) return;
        overlayEngine.removeToast(name);
    }

    @Override
    public void removeDialog(String name) {
        if (name == null) return;
        overlayEngine.removeDialog(name);
    }
}
