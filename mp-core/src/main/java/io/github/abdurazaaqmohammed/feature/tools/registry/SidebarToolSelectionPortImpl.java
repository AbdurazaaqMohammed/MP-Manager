package io.github.abdurazaaqmohammed.feature.tools.registry;

import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.tools.registry.SidebarToolSelectionPort;
import io.github.abdurazaaqmohammed.feature.system.SidebarToolSelection;

/** Pure adapter delegating sidebar selection rules to the existing pure rules class. */
public final class SidebarToolSelectionPortImpl implements SidebarToolSelectionPort {

    public SidebarToolSelectionPortImpl() {
    }

    @Override
    public Set<String> sanitizeAdded(Set<String> raw) {
        return SidebarToolSelection.sanitizeAdded(raw);
    }

    @Override
    public boolean isAdded(Set<String> added, String id) {
        return SidebarToolSelection.isAdded(added, id);
    }

    @Override
    public boolean ensureAdded(Set<String> added, String id) {
        return SidebarToolSelection.ensureAdded(added, id);
    }

    @Override
    public List<String> canonicalOrder(List<String> savedOrder) {
        return SidebarToolSelection.canonicalOrder(savedOrder);
    }

    @Override
    public List<String> mergeOrder(List<String> savedOrder, List<String> defaults, Set<String> added) {
        return SidebarToolSelection.mergeOrder(savedOrder, defaults, added);
    }

    @Override
    public String hiddenKey(String id) {
        return SidebarToolSelection.hiddenKey(id);
    }

    @Override
    public Set<String> canonicalizeHidden(Set<String> raw) {
        return SidebarToolSelection.canonicalizeHidden(raw);
    }

    @Override
    public boolean membershipIsExplicit(String rowId, boolean registryTool, boolean shippedDefault) {
        return SidebarToolSelection.membershipIsExplicit(rowId, registryTool, shippedDefault);
    }

    @Override
    public boolean isRendered(boolean explicitMembership, boolean added, boolean autoShown, boolean hidden) {
        return SidebarToolSelection.isRendered(explicitMembership, added, autoShown, hidden);
    }
}
