package io.github.abdu.ui.common.theme;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.Map;

// ThemePackEditorColors Merge pack syntax category colors into base editor theme JSON. Bodies move verbatim from ThemePackEditorColors.
public final class ThemePackEditorJsonMergeOps {

    private ThemePackEditorJsonMergeOps() {
    }

    /** True when the selector matches the scope token (exact or subtree). */
    private static boolean selectorMatches(String selector, String scopeToken) {
        return scopeToken.equals(selector) || scopeToken.startsWith(selector + ".");
    }

    /** True when any canonical category selector matches the scope token. */
    private static boolean anySelectorMatches(String scopeToken) {
        for (String category : ThemePackEditorColors.SYNTAX_CATEGORIES) {
            String selector = ThemePackEditorColors.SYNTAX_SELECTORS.get(category);
            if (selector != null && selectorMatches(selector, scopeToken)) return true;
        }
        return false;
    }

    /**
     * Parses a base rule's comma separated scope list and reports whether any
     * token falls inside an overridden category subtree.
     */
    private static boolean ruleCovered(JsonObject rule) {
        JsonElement scope = rule.get("scope");
        if (scope == null || !scope.isJsonPrimitive()) return false;
        String raw = scope.getAsString();
        if (raw == null) return false;
        for (String token : raw.split(",")) {
            String trimmed = token.trim().toLowerCase(java.util.Locale.ROOT);
            if (trimmed.isEmpty()) continue;
            if (anySelectorMatches(trimmed)) return true;
        }
        return false;
    }

    /**
     * Merges pack syntax category colors into the base editor theme JSON.
     *
     * <p>Order of operations per category present in {@code canonicalSyntax}:
     * base rules whose scope falls inside the category's selector subtree are
     * stripped of their {@code foreground} (other attributes kept; rules left
     * without settings are dropped), then one rule per category is appended
     * last with the canonical selector. This guarantees the pack color wins
     * against both equal- and more-specific base rules, while base rules for
     * scopes outside the shipped categories keep their original colors.
     *
     * <p>Pure and total: any malformed base JSON returns the input unchanged.
     * Base themes use either {@code tokenColors} or the legacy {@code settings}
     * array - both are supported; a theme with neither gets a new
     * {@code tokenColors} array.
     */
    public static String mergeThemeJson(String baseJson, Map<String, Integer> canonicalSyntax) {
        if (baseJson == null) return null;
        if (canonicalSyntax == null || canonicalSyntax.isEmpty()) return baseJson;
        boolean any = false;
        for (String category : ThemePackEditorColors.SYNTAX_CATEGORIES) {
            if (canonicalSyntax.get(category) != null) any = true;
        }
        if (!any) return baseJson;
        try {
            String cleaned = baseJson;
            if (cleaned.startsWith("\uFEFF")) cleaned = cleaned.substring(1);
            JsonElement root = JsonParser.parseString(cleaned);
            if (root == null || !root.isJsonObject()) return baseJson;
            JsonObject obj = root.getAsJsonObject();

            // Base rules inside an overridden category lose their foreground.
            String arrayKey = null;
            JsonArray rules = null;
            JsonElement tokenColors = obj.get("tokenColors");
            if (tokenColors != null && tokenColors.isJsonArray()) {
                arrayKey = "tokenColors";
                rules = tokenColors.getAsJsonArray();
            } else {
                JsonElement settings = obj.get("settings");
                if (settings != null && settings.isJsonArray()) {
                    arrayKey = "settings";
                    rules = settings.getAsJsonArray();
                }
            }
            if (rules != null) {
                JsonArray rewritten = new JsonArray();
                for (JsonElement element : rules) {
                    if (element != null && element.isJsonObject()) {
                        JsonObject rule = element.getAsJsonObject();
                        if (ruleCovered(rule)) {
                            JsonObject stripped = rule.deepCopy();
                            JsonElement ruleSettings = stripped.get("settings");
                            if (ruleSettings != null && ruleSettings.isJsonObject()) {
                                JsonObject settingsObj = ruleSettings.getAsJsonObject();
                                settingsObj.remove("foreground");
                                if (settingsObj.size() == 0) {
                                    continue; // nothing left to contribute
                                }
                            }
                            rewritten.add(stripped);
                        } else {
                            rewritten.add(element);
                        }
                    } else {
                        rewritten.add(element);
                    }
                }
                rules = rewritten;
                obj.add(arrayKey, rules);
            }

            // Pack rules appended LAST: equal-specificity ties go to the pack.
            JsonArray target = rules != null ? rules : new JsonArray();
            for (String category : ThemePackEditorColors.SYNTAX_CATEGORIES) {
                Integer color = canonicalSyntax.get(category);
                String selector = ThemePackEditorColors.SYNTAX_SELECTORS.get(category);
                if (color == null || selector == null) continue;
                JsonObject rule = new JsonObject();
                rule.addProperty("scope", selector);
                JsonObject ruleSettings = new JsonObject();
                ruleSettings.addProperty("foreground", ThemePackEditorColors.toThemeColor(color));
                rule.add("settings", ruleSettings);
                target.add(rule);
            }
            if (rules == null) obj.add("tokenColors", target);
            return obj.toString();
        } catch (Exception e) {
            return baseJson;
        }
    }
}