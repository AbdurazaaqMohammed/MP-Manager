package io.github.abdurazaaqmohammed.data.tools.registry;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.tools.registry.BuiltinToolCatalog;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolCatalogPort;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolInfo;
import io.github.abdurazaaqmohammed.domain.privilege.RootStatePort;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolDefinition;

/** Tool registry query adapter returning pure domain tool descriptions. */
public final class ToolCatalogPortImpl implements ToolCatalogPort {
    private final Context appContext;
    private final RootStatePort state;

    public ToolCatalogPortImpl(android.content.Context context, RootStatePort state) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
        this.state = state;
    }

    private ToolInfo toDomainItem(ToolDefinition d) {
        if (d == null) return null;
        return new ToolInfo(d.id(), stringFor(d.titleKey()),
                stringFor(d.subtitleKey()), drawableFor(d.iconKey()),
                stringFor(d.categoryKey()), d.sidebarSection(), d.defaultSidebar());
    }

    /** Resolves a resource entry name at runtime; returns the key when absent. */
    private String stringFor(String key) {
        int id = appContext.getResources().getIdentifier(key, "string",
                appContext.getPackageName());
        return id == 0 ? key : appContext.getString(id);
    }

    /** Resolves a drawable entry name at runtime; returns 0 when absent. */
    private int drawableFor(String key) {
        return appContext.getResources().getIdentifier(key, "drawable",
                appContext.getPackageName());
    }

    private List<ToolInfo> localizeAll(List<ToolDefinition> defs) {
        List<ToolInfo> out = new ArrayList<>();
        for (ToolDefinition d : defs) {
            ToolInfo mapped = toDomainItem(d);
            if (mapped != null) out.add(mapped);
        }
        return Collections.unmodifiableList(out);
    }

    private boolean isRoot() {
        return state.rootModeActive() && state.rootAvailable();
    }

    private List<ToolInfo> visible(boolean root) {
        List<ToolDefinition> out = new ArrayList<>();
        for (ToolDefinition d : BuiltinToolCatalog.all()) {
            if (!d.rootOnly() || root) out.add(d);
        }
        return localizeAll(out);
    }

    @Override
    public List<ToolInfo> allTools() {
        return localizeAll(BuiltinToolCatalog.all());
    }

    @Override
    public List<ToolInfo> visibleTools() {
        return visible(isRoot());
    }

    @Override
    public List<ToolInfo> visibleToolsCached() {
        return visible(state.rootAvailableCached());
    }

    @Override
    public ToolInfo findById(String id) {
        return toDomainItem(BuiltinToolCatalog.find(id));
    }

    @Override
    public boolean isAvailable(String id) {
        ToolDefinition d = BuiltinToolCatalog.find(id);
        if (d == null) return false;
        return !d.rootOnly() || isRoot();
    }

    @Override
    public String canonicalId(String id) {
        return BuiltinToolCatalog.canonicalId(id);
    }

    @Override
    public List<String> sidebarIds(String section) {
        return Collections.unmodifiableList(new ArrayList<>(BuiltinToolCatalog.sidebarIds(section)));
    }

    @Override
    public boolean isDefaultSidebarTool(String id) {
        return BuiltinToolCatalog.isDefaultSidebarTool(id);
    }

    @Override
    public boolean isInSidebarSection(String id, String section) {
        return BuiltinToolCatalog.isInSidebarSection(id, section);
    }

    @Override
    public String sidebarSectionOf(String id) {
        return BuiltinToolCatalog.sidebarSectionOf(id);
    }

    @Override
    public List<String> categoriesInOrder() {
        List<String> out = new ArrayList<>();
        for (String key : BuiltinToolCatalog.categoriesInOrderKeys()) out.add(stringFor(key));
        return Collections.unmodifiableList(out);
    }

    @Override
    public String localizeCategory(String category) {
        String key = BuiltinToolCatalog.categoryKeyForLabel(category);
        return key == null ? category : stringFor(key);
    }
}
