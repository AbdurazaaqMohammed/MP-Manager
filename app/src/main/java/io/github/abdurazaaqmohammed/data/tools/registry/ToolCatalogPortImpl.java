package io.github.abdurazaaqmohammed.data.tools.registry;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.tools.registry.BuiltinToolCatalog;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolCatalogPort;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolInfo;
import io.github.abdurazaaqmohammed.domain.tools.registry.ToolDefinition;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

/** Tool registry query adapter returning pure domain tool descriptions. */
public final class ToolCatalogPortImpl implements ToolCatalogPort {
    private final Context appContext;

    public ToolCatalogPortImpl(android.content.Context context) {
        Context app = context.getApplicationContext();
        this.appContext = app != null ? app : context;
    }

    private ToolInfo toDomainItem(ToolDefinition d) {
        if (d == null) return null;
        return new ToolInfo(d.id(), appContext.getString(d.titleRes()),
                appContext.getString(d.subtitleRes()), d.iconRes(),
                appContext.getString(d.categoryRes()), d.sidebarSection(), d.defaultSidebar());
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
        return PrivilegeManager.Root.isRootMode(appContext)
                && PrivilegeManager.Root.isRootAvailable(appContext);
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
        return visible(PrivilegeManager.Root.isRootAvailableCached(appContext));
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
        for (int res : BuiltinToolCatalog.categoriesInOrderRes()) out.add(appContext.getString(res));
        return Collections.unmodifiableList(out);
    }

    @Override
    public String localizeCategory(String category) {
        int resource = BuiltinToolCatalog.categoryResourceForLabel(category);
        return resource == 0 ? category : appContext.getString(resource);
    }
}
