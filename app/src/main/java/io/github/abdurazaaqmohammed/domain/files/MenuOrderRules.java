package io.github.abdurazaaqmohammed.domain.files;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure menu-order rules for menu item keys.
 *
 * <p>Every method body below is copied verbatim from the source method named
 * in its comment. The source method read ids from preference storage; these
 * methods receive the saved string and the valid id list as parameters.
 * No sorting logic is invented here.
 */
public final class MenuOrderRules {

    public static final MenuOrderRules defaultInstance = new MenuOrderRules();

    private MenuOrderRules() {}

    /**
     * Parses a comma-separated saved order and keeps only known ids.
     * Copies the parse loop of ApkMoreMenuOrder.load(Context), lines 94-105.
     * The source stored the result in a local list and read the saved string
     * from preference storage; the saved string is now a parameter.
     */
    public List<String> parseSavedOrder(String saved, List<String> validIds) {
        List<String> order = new ArrayList<>();
        if (saved != null && !saved.isEmpty()) {
            for (String id : saved.split(",")) {
                id = id.trim();
                if (!id.isEmpty() && validIds.contains(id) && !order.contains(id)) {
                    order.add(id);
                }
            }
        }
        return order;
    }

    /**
     * Appends every valid id that the saved order does not contain yet.
     * Copies the tail loop of ApkMoreMenuOrder.load(Context), lines 107-111.
     */
    public List<String> appendMissing(List<String> order, List<String> validIds) {
        for (String id : validIds) {
            if (!order.contains(id)) order.add(id);
        }
        return order;
    }

    /**
     * Joins an ordered id list with commas for preference storage.
     * Copies ApkMoreMenuOrder.save(Context, List), lines 115-121.
     * The source returned void on null; this method returns null instead.
     */
    public String serializeOrder(List<String> order) {
        if (order == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        return sb.toString();
    }

    /**
     * Full default-order merge: parse the saved order, then append missing ids.
     * Composes the two loops of ApkMoreMenuOrder.load(Context), lines 94-111.
     */
    public List<String> mergeOrder(String saved, List<String> validIds) {
        List<String> order = parseSavedOrder(saved, validIds);
        return appendMissing(order, validIds);
    }
}
