package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;

import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.settings.navigation.SidebarPinsPort;

/**
 * SharedPreferences-backed adapter for {@link SidebarPinsPort}.
 * Delegates every call to the static {@link SidebarPins} helpers, so keys,
 * ordering, and synchronization stay exactly as before.
 */
public final class SidebarPinsPortImpl implements SidebarPinsPort {

    private final Context context;

    public SidebarPinsPortImpl(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public List<String> pins() {
        return SidebarPins.get(context);
    }

    @Override
    public void add(String pin) {
        SidebarPins.add(context, pin);
    }

    @Override
    public void remove(String pin) {
        SidebarPins.remove(context, pin);
    }

    @Override
    public boolean isPinned(String pin) {
        return SidebarPins.isPinned(context, pin);
    }

    @Override
    public boolean moveToTop(String pin) {
        return SidebarPins.moveToTop(context, pin);
    }

    @Override
    public void saveOrder(List<String> orderedPins) {
        SidebarPins.saveOrder(context, orderedPins);
    }

    @Override
    public void replace(String oldPin, String newPin) {
        SidebarPins.replace(context, oldPin, newPin);
    }

    @Override
    public Map<String, String> labels() {
        return SidebarPins.getLabels(context);
    }

    @Override
    public String customLabel(String pin) {
        return SidebarPins.getCustomLabel(context, pin);
    }

    @Override
    public void setCustomLabel(String pin, String label) {
        SidebarPins.setCustomLabel(context, pin, label);
    }
}