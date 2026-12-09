package io.github.abdurazaaqmohammed.feature.diff;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Structure-aware diff for decoded Android binary XML (AndroidManifest.xml and
 * other AXML documents).
 *
 * <p>The documents are compared as element trees: every element is keyed by its
 * position path (tag plus occurrence index under the same parent), attributes
 * are compared by their raw prefixed name, and non-blank leaf text is compared
 * as a value change. Added and removed nodes are reported at the highest level
 * only, so removing a subtree yields one entry instead of one per descendant.
 *
 * <p>The parser runs without namespace processing on purpose: Android XML uses
 * the {@code android:} prefix and the diff should show that exact spelling.
 */
public final class AxmlDiffEngine {

    public enum Kind {ADDED, REMOVED, MODIFIED}

    public static final class Change {
        public final Kind kind;
        /** Element path such as {@code manifest/application[1]/activity[2]}. */
        public final String path;
        /** Attribute/text delta description; element name list for added/removed nodes. */
        public final String detail;
        /** Document order inside its side. */
        public final int order;

        Change(Kind kind, String path, String detail, int order) {
            this.kind = kind;
            this.path = path;
            this.detail = detail;
            this.order = order;
        }
    }

    public static final class Result {
        public final List<Change> changes;
        public final int added;
        public final int removed;
        public final int modified;

        Result(List<Change> changes, int added, int removed, int modified) {
            this.changes = changes;
            this.added = added;
            this.removed = removed;
            this.modified = modified;
        }

        public boolean hasChanges() {
            return added + removed + modified > 0;
        }
    }

    private static final class Node {
        final String tag;
        final String path;
        final String parentPath;
        final Map<String, String> attributes = new LinkedHashMap<>();
        final int order;
        StringBuilder text = new StringBuilder();

        Node(String tag, String path, String parentPath, int order) {
            this.tag = tag;
            this.path = path;
            this.parentPath = parentPath;
            this.order = order;
        }

        String trimmedText() {
            return text.toString().trim();
        }
    }

    private static final class Parsed {
        final Map<String, Node> byPath = new LinkedHashMap<>();
        final List<Node> order = new ArrayList<>();
    }

    private static final class Frame {
        final String path;
        final Map<String, Integer> childCounts = new LinkedHashMap<>();

        Frame(String path) {
            this.path = path;
        }
    }

    private AxmlDiffEngine() {
    }

    public static Result diff(String xml1, String xml2) throws Exception {
        Parsed a = parse(xml1);
        Parsed b = parse(xml2);

        Set<String> removedPaths = new LinkedHashSet<>();
        for (Node node : a.order) {
            if (!b.byPath.containsKey(node.path)
                    && !(node.parentPath != null && removedPaths.contains(node.parentPath))) {
                removedPaths.add(node.path);
            }
        }

        Set<String> addedPaths = new LinkedHashSet<>();
        for (Node node : b.order) {
            if (!a.byPath.containsKey(node.path)
                    && !(node.parentPath != null && addedPaths.contains(node.parentPath))) {
                addedPaths.add(node.path);
            }
        }

        List<Change> changes = new ArrayList<>();
        int removed = 0;
        for (Node node : a.order) {
            if (removedPaths.contains(node.path)) {
                changes.add(new Change(Kind.REMOVED, node.path, attributeList(node.attributes), node.order));
                removed++;
            }
        }
        int added = 0;
        for (Node node : b.order) {
            if (addedPaths.contains(node.path)) {
                changes.add(new Change(Kind.ADDED, node.path, attributeList(node.attributes), node.order));
                added++;
            }
        }
        int modified = 0;
        for (Node left : a.order) {
            Node right = b.byPath.get(left.path);
            if (right == null) continue;
            String detail = delta(left, right);
            if (!detail.isEmpty()) {
                changes.add(new Change(Kind.MODIFIED, left.path, detail, left.order));
                modified++;
            }
        }
        return new Result(changes, added, removed, modified);
    }

    /** Human-readable report used by the Copy report action. */
    public static String report(Result result, String name1, String name2) {
        StringBuilder out = new StringBuilder();
        out.append("AXML Diff\n");
        out.append(name1 == null ? "" : name1).append(" -> ")
                .append(name2 == null ? "" : name2).append('\n');
        out.append("Added: ").append(result.added)
                .append("  Removed: ").append(result.removed)
                .append("  Modified: ").append(result.modified).append('\n');
        for (Change change : result.changes) {
            out.append(change.kind == Kind.ADDED ? "[+] "
                    : change.kind == Kind.REMOVED ? "[-] " : "[~] ");
            out.append(change.path);
            if (!change.detail.isEmpty()) {
                out.append('\n').append("    ").append(change.detail.replace("\n", "\n    "));
            }
            out.append('\n');
        }
        if (result.changes.isEmpty()) {
            out.append("No differences found.\n");
        }
        return out.toString();
    }

    private static Parsed parse(String xml) throws Exception {
        Parsed parsed = new Parsed();
        XmlPullParser parser = XmlPullParserFactory.newInstance().newPullParser();
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false);
        parser.setInput(new StringReader(xml));

        ArrayList<Frame> stack = new ArrayList<>();
        ArrayList<Node> nodeStack = new ArrayList<>();
        stack.add(new Frame(""));
        int event = parser.getEventType();
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                Frame parent = stack.get(stack.size() - 1);
                String tag = parser.getName();
                String identity = identityOf(parser);
                String segment;
                if (identity != null) {
                    // Stable key: elements that declare a name survive insertions
                    // and reordering above them without cascading false changes.
                    segment = tag + '[' + identity + ']';
                } else {
                    Integer previous = parent.childCounts.get(tag);
                    int occurrence = previous == null ? 1 : previous + 1;
                    parent.childCounts.put(tag, occurrence);
                    segment = tag + '[' + occurrence + ']';
                }
                String path = parent.path.isEmpty() ? segment : parent.path + '/' + segment;
                // Two siblings may declare the same identity (duplicate
                // activity aliases, repeated meta-data keys); keep both nodes
                // distinct instead of letting the later one overwrite the map.
                int duplicate = 2;
                String prefix = parent.path.isEmpty() ? "" : parent.path + '/';
                while (parsed.byPath.containsKey(path)) {
                    String unique = identity == null ? String.valueOf(duplicate)
                            : identity + "~" + duplicate;
                    path = prefix + tag + '[' + unique + ']';
                    duplicate++;
                }
                Node node = new Node(tag, path, parent.path.isEmpty() ? null : parent.path, parsed.order.size());
                for (int i = 0; i < parser.getAttributeCount(); i++) {
                    node.attributes.put(parser.getAttributeName(i), parser.getAttributeValue(i));
                }
                parsed.byPath.put(path, node);
                parsed.order.add(node);
                stack.add(new Frame(path));
                nodeStack.add(node);
            } else if (event == XmlPullParser.TEXT) {
                if (!nodeStack.isEmpty()) {
                    nodeStack.get(nodeStack.size() - 1).text.append(parser.getText());
                }
            } else if (event == XmlPullParser.END_TAG) {
                if (stack.size() > 1) stack.remove(stack.size() - 1);
                if (!nodeStack.isEmpty()) nodeStack.remove(nodeStack.size() - 1);
            }
            event = parser.next();
        }
        return parsed;
    }

    private static String delta(Node left, Node right) {
        StringBuilder detail = new StringBuilder();
        for (Map.Entry<String, String> entry : left.attributes.entrySet()) {
            String name = entry.getKey();
            String oldValue = nullToEmpty(entry.getValue());
            if (!right.attributes.containsKey(name)) {
                append(detail, "− " + name + "=\"" + oldValue + "\"");
            } else {
                String newValue = nullToEmpty(right.attributes.get(name));
                if (!oldValue.equals(newValue)) {
                    append(detail, name + ": \"" + oldValue + "\" → \"" + newValue + "\"");
                }
            }
        }
        for (Map.Entry<String, String> entry : right.attributes.entrySet()) {
            if (!left.attributes.containsKey(entry.getKey())) {
                append(detail, "+ " + entry.getKey() + "=\"" + nullToEmpty(entry.getValue()) + "\"");
            }
        }
        String oldText = left.trimmedText();
        String newText = right.trimmedText();
        if (!oldText.equals(newText)) {
            append(detail, "text: \"" + shorten(oldText) + "\" → \"" + shorten(newText) + "\"");
        }
        return detail.toString();
    }

    private static String identityOf(XmlPullParser parser) {
        String[] keys = {"android:name", "name", "android:key", "key"};
        for (String key : keys) {
            for (int i = 0; i < parser.getAttributeCount(); i++) {
                if (key.equals(parser.getAttributeName(i))) {
                    String value = parser.getAttributeValue(i);
                    if (value != null && !value.trim().isEmpty()) return value.trim();
                }
            }
        }
        return null;
    }

    private static String attributeList(Map<String, String> attributes) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> entry : attributes.entrySet()) {
            if (out.length() > 0) out.append('\n');
            out.append(entry.getKey()).append("=\"").append(nullToEmpty(entry.getValue())).append('"');
        }
        return out.toString();
    }

    private static void append(StringBuilder builder, String value) {
        if (builder.length() > 0) builder.append('\n');
        builder.append(value);
    }

    private static String shorten(String value) {
        if (value == null) return "";
        return value.length() <= 160 ? value : value.substring(0, 157) + "...";
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
