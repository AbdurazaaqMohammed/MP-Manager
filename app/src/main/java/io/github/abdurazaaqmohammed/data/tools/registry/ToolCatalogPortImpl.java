package io.github.abdurazaaqmohammed.data.tools.registry;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.tools.registry.ToolCatalogPort;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolInfo;
import io.github.abdurazaaqmohammed.feature.system.ToolRegistry;

/** Tool registry query adapter returning pure domain tool descriptions. */
public final class ToolCatalogPortImpl implements ToolCatalogPort {
    private final Context appContext;

    public ToolCatalogPortImpl(android.content.Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    private static ToolInfo toDomainItem(ToolRegistry.ToolItem item) {
        if (item == null) return null;
        return new ToolInfo(item.id(), item.title(), item.subtitle(), item.iconRes(), item.category(),
                ToolRegistry.sidebarSectionOf(item.id()), ToolRegistry.isDefaultSidebarTool(item.id()));
    }

    private static List<ToolInfo> toDomainItems(List<ToolRegistry.ToolItem> items) {
        List<ToolInfo> out = new ArrayList<>();
        if (items != null) {
            for (ToolRegistry.ToolItem item : items) {
                ToolInfo mapped = toDomainItem(item);
                if (mapped != null) out.add(mapped);
            }
        }
        return Collections.unmodifiableList(out);
    }

    @Override
    public List<ToolInfo> allTools() {
        return toDomainItems(ToolRegistry.getTools(appContext));
    }

    @Override
    public List<ToolInfo> visibleTools() {
        return toDomainItems(ToolRegistry.visibleTools(appContext));
    }

    @Override
    public List<ToolInfo> visibleToolsCached() {
        return toDomainItems(ToolRegistry.visibleToolsCached(appContext));
    }

    @Override
    public ToolInfo findById(String id) {
        return toDomainItem(ToolRegistry.findById(appContext, id));
    }

    @Override
    public boolean isAvailable(String id) {
        return ToolRegistry.isAvailable(appContext, id);
    }

    @Override
    public String canonicalId(String id) {
        return ToolRegistry.canonicalId(id);
    }

    @Override
    public List<String> sidebarIds(String section) {
        return Collections.unmodifiableList(new ArrayList<>(ToolRegistry.sidebarIds(section)));
    }

    @Override
    public boolean isDefaultSidebarTool(String id) {
        return ToolRegistry.isDefaultSidebarTool(id);
    }

    @Override
    public boolean isInSidebarSection(String id, String section) {
        return ToolRegistry.isInSidebarSection(id, section);
    }

    @Override
    public String sidebarSectionOf(String id) {
        return ToolRegistry.sidebarSectionOf(id);
    }

    @Override
    public List<String> categoriesInOrder() {
        List<String> out = new ArrayList<>();
        String[] categories = ToolRegistry.categoriesInOrder(appContext);
        if (categories != null) Collections.addAll(out, categories);
        return Collections.unmodifiableList(out);
    }

    @Override
    public String localizeCategory(String category) {
        return ToolRegistry.localizeCategory(appContext, category);
    }
}
