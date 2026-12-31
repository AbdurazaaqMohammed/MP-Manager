package io.github.abdurazaaqmohammed.feature.apk.tools;

import android.content.Context;

import io.github.abdurazaaqmohammed.domain.apk.ApkInfoFormatRules;
import io.github.abdurazaaqmohammed.feature.apk.ApkMoreMenuOrder;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuItem;
import io.github.abdurazaaqmohammed.domain.apk.tools.ApkMoreMenuStore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Store adapter for the APK More menu backed by the existing order preferences. */
public final class ApkMoreMenuStoreImpl implements ApkMoreMenuStore {

    private final Context appContext;

    public ApkMoreMenuStoreImpl() {
        this(null);
    }

    public ApkMoreMenuStoreImpl(Context context) {
        this.appContext = context != null && context.getApplicationContext() != null
                ? context.getApplicationContext() : context;
    }

    @Override
    public List<String> defaultOrder() {
        return new ArrayList<>(Arrays.asList(ApkMoreMenuOrder.DEFAULT_ORDER));
    }

    @Override
    public List<String> loadOrder() {
        if (appContext == null) return defaultOrder();
        return new ArrayList<>(ApkMoreMenuOrder.load(appContext));
    }

    @Override
    public void saveOrder(List<String> order) {
        if (appContext != null) ApkMoreMenuOrder.save(appContext, order);
    }

    @Override
    public Set<String> getHiddenIds() {
        if (appContext == null) return new LinkedHashSet<>();
        return new LinkedHashSet<>(ApkMoreMenuOrder.getHiddenIds(appContext));
    }

    @Override
    public void setHiddenIds(Set<String> hiddenIds) {
        if (appContext == null) return;
        ApkMoreMenuOrder.setHiddenIds(appContext,
                hiddenIds == null ? new HashSet<>() : new HashSet<>(hiddenIds));
    }

    @Override
    public String labelFor(String id) {
        if (appContext == null) return id == null ? "" : id;
        return ApkMoreMenuOrder.labelFor(appContext, id);
    }

    @Override
    public int iconFor(String id) {
        return ApkMoreMenuOrder.iconFor(id);
    }

    @Override
    public List<ApkMoreMenuItem> loadItems() {
        List<String> order = loadOrder();
        Set<String> hidden = getHiddenIds();
        List<ApkMoreMenuItem> items = new ArrayList<>(order.size());
        for (String id : order) {
            items.add(new ApkMoreMenuItem(id, labelFor(id), iconFor(id), hidden.contains(id)));
        }
        return Collections.unmodifiableList(items);
    }

    @Override
    public void resetToDefault() {
        saveOrder(defaultOrder());
        setHiddenIds(Collections.<String>emptySet());
    }

    @Override
    public void setHidden(String id, boolean hidden) {
        if (id == null) return;
        Set<String> set = getHiddenIds();
        if (hidden) set.add(id);
        else set.remove(id);
        setHiddenIds(set);
    }

    @Override
    public List<String> moveItem(List<String> order, int fromIndex, int toIndex) {
        List<String> copy = order == null ? new ArrayList<>() : new ArrayList<>(order);
        if (fromIndex >= 0 && fromIndex < copy.size()
                && toIndex >= 0 && toIndex < copy.size() && fromIndex != toIndex) {
            String item = copy.remove(fromIndex);
            copy.add(toIndex, item);
        }
        return Collections.unmodifiableList(copy);
    }

    @Override
    public String boundedPluginMessage(String message) {
        return ApkInfoFormatRules.defaultInstance.boundedPluginMessage(message);
    }

    @Override
    public String sanitizePluginOutputName(String fileName, String proposedName) {
        String source = fileName == null || fileName.isEmpty() ? "output.apk" : fileName;
        String outName = proposedName;
        if (outName == null || outName.isEmpty() || outName.length() > 128
                || outName.equals(".") || outName.equals("..")
                || outName.matches(".*[\\p{Cntrl}\\p{Cf}].*")
                || outName.contains("/") || outName.contains("\\")) {
            int dot = source.lastIndexOf('.');
            outName = (dot > 0 ? source.substring(0, dot) : source) + "_killed.apk";
        }
        return outName;
    }
}
