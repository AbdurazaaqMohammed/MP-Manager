package io.github.ratul.topactivity.analysis;

import java.util.List;

/**
 * Builds stable XPath and Appium locators for a node.
 */
public final class UiNodeLocator {

    private UiNodeLocator() {
    }

    public static String toXPath(UiSnapshot snapshot, UiNode node) {
        if (snapshot == null || node == null) return "";
        if (!UiText.isBlank(node.resourceId)) {
            String literal = xpathLiteral(node.resourceId);
            if (literal != null && countByResourceId(snapshot, node.resourceId) == 1) {
                return "//*[@resource-id=" + literal + "]";
            }
        }
        String test = nodeTest(node);
        if (!UiText.isBlank(node.contentDescription)) {
            String literal = xpathLiteral(node.contentDescription);
            if (literal != null && countByDesc(snapshot, node, test) == 1) {
                return "//" + test + "[@content-desc=" + literal + "]";
            }
        }
        if (isLocatorText(node.text)) {
            String literal = xpathLiteral(node.text);
            if (literal != null && countByText(snapshot, node, test) == 1) {
                return "//" + test + "[@text=" + literal + "]";
            }
        }
        return structuralXPath(node);
    }

    public static String toAppiumPython(UiSnapshot snapshot, UiNode node) {
        String xpath = toXPath(snapshot, node);
        if (xpath.isEmpty()) return "";
        return "from selenium.webdriver.common.by import By\n"
                + "driver.find_element(By.XPATH, " + pythonString(xpath) + ")";
    }

    private static boolean isLocatorText(String text) {
        if (UiText.isBlank(text) || text.length() > 160) return false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r' || c == '\t') return false;
        }
        return true;
    }

    private static int countByResourceId(UiSnapshot snapshot, String resourceId) {
        int count = 0;
        for (UiNode item : snapshot.nodes()) {
            if (resourceId.equals(item.resourceId)) count++;
        }
        return count;
    }

    private static int countByDesc(UiSnapshot snapshot, UiNode target, String test) {
        int count = 0;
        String value = target.contentDescription;
        for (UiNode item : snapshot.nodes()) {
            if (value.equals(item.contentDescription) && sameNodeTest(item, test)) count++;
        }
        return count;
    }

    private static int countByText(UiSnapshot snapshot, UiNode target, String test) {
        int count = 0;
        String value = target.text;
        for (UiNode item : snapshot.nodes()) {
            if (value.equals(item.text) && sameNodeTest(item, test)) count++;
        }
        return count;
    }

    private static boolean sameNodeTest(UiNode item, String test) {
        return "*".equals(test) || nodeTest(item).equals(test);
    }

    private static String structuralXPath(UiNode node) {
        StringBuilder path = new StringBuilder();
        UiNode current = node;
        while (current != null) {
            String test = nodeTest(current);
            path.insert(0, "/" + test + "[" + positionAmongSameClass(current) + "]");
            current = current.parent;
        }
        return path.toString();
    }

    private static int positionAmongSameClass(UiNode node) {
        if (node.parent == null) return 1;
        String test = nodeTest(node);
        List<UiNode> siblings = node.parent.children;
        int position = 0;
        for (int i = 0; i < siblings.size(); i++) {
            UiNode sibling = siblings.get(i);
            if (sameNodeTest(sibling, test)) {
                position++;
                if (sibling == node) return Math.max(1, position);
            }
        }
        return Math.max(1, position);
    }

    private static String nodeTest(UiNode node) {
        String name = UiText.shortClassName(node.className);
        if (name.isEmpty()) return "node";
        StringBuilder out = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean allowed = Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-';
            if (i == 0 && !(Character.isLetter(c) || c == '_')) allowed = false;
            if (!allowed) c = '_';
            out.append(c);
        }
        return out.length() == 0 ? "node" : out.toString();
    }

    private static String xpathLiteral(String value) {
        if (value == null) return null;
        if (value.indexOf('\'') < 0) return "'" + value + "'";
        if (value.indexOf('"') < 0) return "\"" + value + "\"";
        return null;
    }

    private static String pythonString(String value) {
        boolean useSingle = !value.contains("'");
        char quote = useSingle ? '\'' : '"';
        StringBuilder out = new StringBuilder();
        out.append(quote);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' || c == quote) {
                out.append('\\').append(c);
            } else if (c == '\n') {
                out.append("\\n");
            } else if (c == '\r') {
                out.append("\\r");
            } else if (c == '\t') {
                out.append("\\t");
            } else {
                out.append(c);
            }
        }
        out.append(quote);
        return out.toString();
    }
}
