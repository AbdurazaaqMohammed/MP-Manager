package io.github.ratul.topactivity.analysis;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Pure Java node selector engine for CSS-like and XPath-like queries.
 */
public final class UiSelector {

    private static final Set<String> PSEUDO_NAMES = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("clickable", "long-clickable", "longclickable", "checkable", "checked",
                    "selected", "scrollable", "password", "editable", "multiline", "focusable",
                    "focused", "enabled", "disabled", "visible", "invisible", "heading",
                    "important")));

    private static final Set<String> KNOWN_ATTRS = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList("text", "desc", "contentdesc", "contentdescription", "id", "resourceid",
                    "viewid", "class", "classname", "cls", "name", "pkg", "package", "packagename",
                    "hint", "hinttext", "panetitle", "tooltip", "tooltiptext", "statedescription",
                    "statedesc", "uniqueid", "error", "containertitle", "supplementaldescription",
                    "extras", "rangeinfo", "collectioninfo", "collectioniteminfo", "bounds", "actions",
                    "action", "clickable", "longclickable", "checkable", "checked", "selected",
                    "scrollable", "password", "editable", "multiline", "heading", "dismissable",
                    "focusable", "focused", "accessibilityfocused", "a11yfocused", "enabled",
                    "visible", "visibletouser", "important", "importantforaccessibility",
                    "contextclickable", "canopenpopup", "contentinvalid", "showinghinttext",
                    "screenreaderfocusable", "textselectable", "textentrykey",
                    "accessibilitydatasensitive", "a11ydatasensitive", "granularscrollingsupported",
                    "requestinitialaccessibilityfocus", "fieldrequired", "depth", "index",
                    "childcount", "children", "declaredchildcount", "siblingindex", "windowid",
                    "drawingorder", "inputtype", "liveregion", "movementgranularities", "left", "top",
                    "right", "bottom", "width", "height", "area", "centerx", "centery",
                    "maxtextlength", "textselectionstart", "textselectionend")));

    private UiSelector() {
    }

    public static final class ParseException extends Exception {
        public ParseException(String message) {
            super(message);
        }
    }

    private interface NodeMatcher {
        boolean matches(UiSnapshot snapshot, UiNode node);
    }

    public static final class Query {
        private final List<NodeMatcher> branches;

        private Query(List<NodeMatcher> branches) {
            this.branches = branches;
        }

        public boolean matches(UiSnapshot snapshot, UiNode node) {
            if (snapshot == null || node == null) return false;
            for (NodeMatcher branch : branches) {
                if (branch.matches(snapshot, node)) return true;
            }
            return false;
        }
    }

    public static boolean isStructured(String query) {
        if (query == null) return false;
        String q = query.trim();
        if (q.isEmpty()) return false;
        char first = q.charAt(0);
        if (first == '#') {
            boolean digitsOnly = q.length() > 1;
            for (int i = 1; i < q.length(); i++) {
                if (!Character.isDigit(q.charAt(i))) {
                    digitsOnly = false;
                    break;
                }
            }
            if (digitsOnly) return false;
        }
        if (first == '/' || first == '[' || first == '#' || first == '.' || first == '*') {
            return true;
        }
        if (q.indexOf('[') >= 0 || q.indexOf(']') >= 0) return true;
        if (q.contains(" > ") || q.contains(" + ") || q.contains(" ~ ")) return true;
        int colon = q.indexOf(':');
        while (colon >= 0 && colon + 1 < q.length()) {
            int end = colon + 1;
            while (end < q.length()) {
                char c = q.charAt(end);
                if (!Character.isLetter(c) && c != '-') break;
                end++;
            }
            if (end > colon + 1 && PSEUDO_NAMES.contains(q.substring(colon + 1, end))) {
                return true;
            }
            colon = q.indexOf(':', end);
        }
        return false;
    }

    public static Query parse(String query) throws ParseException {
        if (query == null) throw new ParseException("empty selector");
        String text = query.trim();
        if (text.isEmpty()) throw new ParseException("empty selector");
        List<NodeMatcher> branches = new ArrayList<>();
        List<String> parts = splitTopLevel(text, ',');
        for (String part : parts) {
            String branch = part.trim();
            if (branch.isEmpty()) throw new ParseException("empty selector branch");
            if (branch.startsWith("/")) {
                branches.add(parseXPath(branch));
            } else {
                branches.add(parseCss(branch));
            }
        }
        return new Query(branches);
    }

    private static List<String> splitTopLevel(String text, char separator) throws ParseException {
        List<String> parts = new ArrayList<>();
        int depth = 0;
        int start = 0;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\' && i + 1 < text.length()) {
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
                continue;
            }
            if (c == '\'' || c == '"' || c == '`') {
                quote = c;
            } else if (c == '[' || c == '(') {
                depth++;
            } else if (c == ']' || c == ')') {
                depth--;
                if (depth < 0) throw new ParseException("unbalanced bracket");
            } else if (c == separator && depth == 0) {
                parts.add(text.substring(start, i));
                start = i + 1;
            }
        }
        if (quote != 0 || depth != 0) throw new ParseException("unbalanced quote or bracket");
        parts.add(text.substring(start));
        return parts;
    }

    private static NodeMatcher parseCss(String branch) throws ParseException {
        CssParser parser = new CssParser(branch);
        return parser.parse();
    }

    private static NodeMatcher parseXPath(String branch) throws ParseException {
        return new XPathParser(branch).parse();
    }

    private static boolean classMatches(UiNode node, String token) {
        if ("*".equals(token)) return true;
        String className = node.className;
        if (className.equals(token)) return true;
        String shortName = UiText.shortClassName(className);
        if (shortName.equals(token) || xmlName(shortName).equals(token)) return true;
        return className.endsWith("." + token);
    }

    private static String xmlName(String value) {
        if (value == null || value.isEmpty()) return "node";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean allowed = Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-';
            if (i == 0 && !(Character.isLetter(c) || c == '_')) allowed = false;
            out.append(allowed ? c : '_');
        }
        return out.length() == 0 ? "node" : out.toString();
    }

    private static boolean idMatches(UiNode node, String token) {
        String id = node.resourceId;
        if (id.isEmpty()) return false;
        return id.equals(token) || UiText.shortResourceId(id).equals(token);
    }

    private static boolean compareValues(String attr, String actual, String operator, String expected,
                                         boolean numericExpected, Pattern regex) {
        if ("=".equals(operator) || "!=".equals(operator)) {
            boolean same;
            if (isBooleanAttr(attr)) {
                same = parseBool(actual) == parseBool(expected);
            } else if (isNumericAttr(attr) && numericExpected) {
                same = parseLong(actual) == parseLong(expected);
            } else if ("resourceid".equals(attr)) {
                same = actual.equals(expected) || shortId(actual).equals(expected);
            } else if ("classname".equals(attr)) {
                same = classMatchesValue(actual, expected);
            } else {
                same = actual.equals(expected);
            }
            return "=".equals(operator) ? same : !same;
        }
        if ("^=".equals(operator)) return actual.startsWith(expected);
        if ("$=".equals(operator)) return actual.endsWith(expected);
        if ("*=".equals(operator)) return actual.contains(expected);
        if ("~=".equals(operator)) return regex != null && regex.matcher(actual).matches();
        if ("!^=".equals(operator)) return !actual.startsWith(expected);
        if ("!$=".equals(operator)) return !actual.endsWith(expected);
        if ("!*=".equals(operator)) return !actual.contains(expected);
        if ("!~=".equals(operator)) return regex != null && !regex.matcher(actual).matches();
        if (">".equals(operator) || ">=".equals(operator) || "<".equals(operator)
                || "<=".equals(operator)) {
            if (!isNumericAttr(attr) || !numericExpected) return false;
            long left = parseLong(actual);
            long right = parseLong(expected);
            if (">".equals(operator)) return left > right;
            if (">=".equals(operator)) return left >= right;
            if ("<".equals(operator)) return left < right;
            return left <= right;
        }
        return false;
    }

    private static boolean classMatchesValue(String actual, String expected) {
        return actual.equals(expected) || UiText.shortClassName(actual).equals(expected)
                || actual.endsWith("." + expected);
    }

    private static String shortId(String value) {
        return UiText.shortResourceId(value);
    }

    private static boolean parseBool(String value) {
        if (value == null) return false;
        String v = value.trim().toLowerCase(Locale.ROOT);
        return "true".equals(v) || "1".equals(v) || "yes".equals(v);
    }

    private static long parseLong(String value) {
        if (value == null) return Long.MIN_VALUE;
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            try {
                return Math.round(Double.parseDouble(value.trim()));
            } catch (NumberFormatException ignored) {
                return Long.MIN_VALUE;
            }
        }
    }

    private static boolean isBooleanAttr(String attr) {
        switch (attr) {
            case "clickable":
            case "longclickable":
            case "checkable":
            case "checked":
            case "selected":
            case "scrollable":
            case "password":
            case "editable":
            case "multiline":
            case "heading":
            case "dismissable":
            case "focusable":
            case "focused":
            case "accessibilityfocused":
            case "enabled":
            case "visible":
            case "important":
            case "contextclickable":
            case "canopenpopup":
            case "contentinvalid":
            case "showinghinttext":
            case "screenreaderfocusable":
            case "textselectable":
            case "textentrykey":
            case "accessibilitydatasensitive":
            case "granularscrollingsupported":
            case "requestinitialaccessibilityfocus":
            case "fieldrequired":
                return true;
            default:
                return false;
        }
    }

    private static boolean isNumericAttr(String attr) {
        switch (attr) {
            case "depth":
            case "index":
            case "childcount":
            case "children":
            case "declaredchildcount":
            case "siblingindex":
            case "windowid":
            case "drawingorder":
            case "inputtype":
            case "liveregion":
            case "movementgranularities":
            case "left":
            case "top":
            case "right":
            case "bottom":
            case "width":
            case "height":
            case "area":
            case "centerx":
            case "centery":
            case "maxtextlength":
            case "textselectionstart":
            case "textselectionend":
                return true;
            default:
                return false;
        }
    }

    private static String normalizeAttr(String attr) {
        String key = attr.trim().toLowerCase(Locale.ROOT);
        key = key.replace("-", "").replace("_", "");
        switch (key) {
            case "desc":
            case "description":
            case "contentdescription":
                return "contentdesc";
            case "id":
            case "viewid":
                return "resourceid";
            case "class":
            case "cls":
            case "name":
                return "classname";
            case "pkg":
            case "package":
                return "packagename";
            case "hinttext":
                return "hint";
            case "tooltiptext":
                return "tooltip";
            case "statedesc":
                return "statedescription";
            case "action":
                return "actions";
            case "a11yfocused":
                return "accessibilityfocused";
            case "visibletouser":
                return "visible";
            case "importantforaccessibility":
                return "important";
            case "a11ydatasensitive":
                return "accessibilitydatasensitive";
            default:
                return key;
        }
    }

    private static final class AttrValue {
        final boolean numeric;
        final boolean exists;
        final String value;

        AttrValue(String value, boolean numeric, boolean exists) {
            this.value = value == null ? "" : value;
            this.numeric = numeric;
            this.exists = exists;
        }
    }

    private static AttrValue readAttr(UiNode node, String attr) {
        boolean numeric = isNumericAttr(attr);
        boolean bool = isBooleanAttr(attr);
        String text;
        switch (attr) {
            case "text": text = node.text; break;
            case "contentdesc": text = node.contentDescription; break;
            case "resourceid": text = node.resourceId; break;
            case "classname": text = node.className; break;
            case "packagename": text = node.packageName; break;
            case "hint": text = node.hintText; break;
            case "panetitle": text = node.paneTitle; break;
            case "tooltip": text = node.tooltipText; break;
            case "statedescription": text = node.stateDescription; break;
            case "uniqueid": text = node.uniqueId; break;
            case "error": text = node.error; break;
            case "containertitle": text = node.containerTitle; break;
            case "supplementaldescription": text = node.supplementalDescription; break;
            case "extrarenderinginfo": text = node.extraRenderingInfo; break;
            case "extras": text = node.extras; break;
            case "rangeinfo": text = node.rangeInfo; break;
            case "collectioninfo": text = node.collectionInfo; break;
            case "collectioniteminfo": text = node.collectionItemInfo; break;
            case "bounds": text = node.bounds.toString(); break;
            case "actions": text = actionsText(node); break;
            case "clickable": text = String.valueOf(node.clickable); break;
            case "longclickable": text = String.valueOf(node.longClickable); break;
            case "checkable": text = String.valueOf(node.checkable); break;
            case "checked": text = String.valueOf(node.checked); break;
            case "selected": text = String.valueOf(node.selected); break;
            case "scrollable": text = String.valueOf(node.scrollable); break;
            case "password": text = String.valueOf(node.password); break;
            case "editable": text = String.valueOf(node.editable); break;
            case "multiline": text = String.valueOf(node.multiLine); break;
            case "heading": text = String.valueOf(node.heading); break;
            case "dismissable": text = String.valueOf(node.dismissable); break;
            case "focusable": text = String.valueOf(node.focusable); break;
            case "focused": text = String.valueOf(node.focused); break;
            case "accessibilityfocused": text = String.valueOf(node.accessibilityFocused); break;
            case "enabled": text = String.valueOf(node.enabled); break;
            case "visible": text = String.valueOf(node.visibleToUser); break;
            case "important": text = String.valueOf(node.importantForAccessibility); break;
            case "contextclickable": text = String.valueOf(node.contextClickable); break;
            case "canopenpopup": text = String.valueOf(node.canOpenPopup); break;
            case "contentinvalid": text = String.valueOf(node.contentInvalid); break;
            case "showinghinttext": text = String.valueOf(node.showingHintText); break;
            case "screenreaderfocusable": text = String.valueOf(node.screenReaderFocusable); break;
            case "textselectable": text = String.valueOf(node.textSelectable); break;
            case "textentrykey": text = String.valueOf(node.textEntryKey); break;
            case "accessibilitydatasensitive": text = String.valueOf(node.accessibilityDataSensitive); break;
            case "granularscrollingsupported": text = String.valueOf(node.granularScrollingSupported); break;
            case "requestinitialaccessibilityfocus": text = String.valueOf(node.requestInitialAccessibilityFocus); break;
            case "fieldrequired": text = String.valueOf(node.fieldRequired); break;
            case "depth": text = String.valueOf(node.depth); break;
            case "index": text = String.valueOf(node.index); break;
            case "childcount":
            case "children": text = String.valueOf(node.children.size()); break;
            case "declaredchildcount": text = String.valueOf(node.declaredChildCount); break;
            case "siblingindex": text = String.valueOf(node.siblingIndex); break;
            case "windowid": text = String.valueOf(node.windowId); break;
            case "drawingorder": text = String.valueOf(node.drawingOrder); break;
            case "inputtype": text = String.valueOf(node.inputType); break;
            case "liveregion": text = String.valueOf(node.liveRegion); break;
            case "movementgranularities": text = String.valueOf(node.movementGranularities); break;
            case "left": text = String.valueOf(node.bounds.left); break;
            case "top": text = String.valueOf(node.bounds.top); break;
            case "right": text = String.valueOf(node.bounds.right); break;
            case "bottom": text = String.valueOf(node.bounds.bottom); break;
            case "width": text = String.valueOf(node.bounds.width()); break;
            case "height": text = String.valueOf(node.bounds.height()); break;
            case "area": text = String.valueOf(node.bounds.area()); break;
            case "centerx": text = String.valueOf(node.bounds.centerX()); break;
            case "centery": text = String.valueOf(node.bounds.centerY()); break;
            case "maxtextlength": text = String.valueOf(node.maxTextLength); break;
            case "textselectionstart": text = String.valueOf(node.textSelectionStart); break;
            case "textselectionend": text = String.valueOf(node.textSelectionEnd); break;
            default: return new AttrValue("", bool || numeric, false);
        }
        return new AttrValue(text, numeric, true);
    }

    private static String actionsText(UiNode node) {
        if (node.actions.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (UiAction action : node.actions) {
            if (out.length() > 0) out.append(' ');
            out.append(UiActions.actionName(action.id).toLowerCase(Locale.ROOT));
        }
        return out.toString();
    }

    private static final class AttrPredicate {
        final String attr;
        final String operator;
        final String expected;
        final boolean numericExpected;
        final Pattern regex;

        AttrPredicate(String attr, String operator, String expected, boolean numericExpected,
                      Pattern regex) {
            this.attr = attr;
            this.operator = operator;
            this.expected = expected;
            this.numericExpected = numericExpected;
            this.regex = regex;
        }

        boolean matches(UiNode node) {
            AttrValue value = readAttr(node, attr);
            if (operator == null) {
                if (!value.exists) return false;
                if (isBooleanAttr(attr)) return parseBool(value.value);
                if (value.numeric) return parseLong(value.value) != 0;
                return !UiText.isBlank(value.value);
            }
            if ("!=".equals(operator) && !value.exists) return true;
            if (!value.exists) return false;
            return compareValues(attr, value.value, operator, expected, numericExpected, regex);
        }
    }

    private static AttrPredicate parseAttrPredicate(String raw) throws ParseException {
        String body = raw.trim();
        if (body.isEmpty()) throw new ParseException("empty attribute predicate");
        int i = 0;
        while (i < body.length()) {
            char c = body.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_' && c != '-') break;
            i++;
        }
        if (i == 0) throw new ParseException("missing attribute name");
        String normalized = normalizeAttr(body.substring(0, i));
        if (!KNOWN_ATTRS.contains(normalized)) {
            throw new ParseException("unknown attribute: " + body.substring(0, i));
        }
        while (i < body.length() && Character.isWhitespace(body.charAt(i))) i++;
        if (i >= body.length()) {
            return new AttrPredicate(normalized, null, "", false, null);
        }
        String operator = null;
        String[] operators = {"!~=", "!^=", "!$=", "!*=", "!=", ">=", "<=", "^=", "$=", "*=",
                "~=", "=", ">", "<"};
        for (String candidate : operators) {
            if (body.startsWith(candidate, i)) {
                operator = candidate;
                i += candidate.length();
                break;
            }
        }
        if (operator == null) throw new ParseException("unknown operator in attribute predicate");
        while (i < body.length() && Character.isWhitespace(body.charAt(i))) i++;
        if (i >= body.length()) throw new ParseException("missing attribute value");
        String expected;
        char c = body.charAt(i);
        if (c == '\'' || c == '"' || c == '`') {
            char quote = c;
            i++;
            StringBuilder value = new StringBuilder();
            boolean closed = false;
            while (i < body.length()) {
                char ch = body.charAt(i++);
                if (ch == '\\') {
                    if (i >= body.length()) throw new ParseException("unterminated escape");
                    char esc = body.charAt(i++);
                    switch (esc) {
                        case 'n': value.append('\n'); break;
                        case 'r': value.append('\r'); break;
                        case 't': value.append('\t'); break;
                        case 'b': value.append('\b'); break;
                        case 'f': value.append('\f'); break;
                        case 'u':
                            if (i + 4 > body.length()) throw new ParseException("bad unicode escape");
                            try {
                                value.append((char) Integer.parseInt(body.substring(i, i + 4), 16));
                            } catch (NumberFormatException e) {
                                throw new ParseException("bad unicode escape");
                            }
                            i += 4;
                            break;
                        default:
                            value.append(esc);
                            break;
                    }
                } else if (ch == quote) {
                    closed = true;
                    break;
                } else {
                    value.append(ch);
                }
            }
            if (!closed) throw new ParseException("unterminated quoted value");
            expected = value.toString();
            while (i < body.length() && Character.isWhitespace(body.charAt(i))) i++;
            if (i < body.length()) throw new ParseException("unexpected text after value");
        } else {
            expected = body.substring(i).trim();
        }
        boolean numericExpected = false;
        if (isNumericAttr(normalized)) {
            try {
                Long.parseLong(expected.trim());
                numericExpected = true;
            } catch (NumberFormatException e) {
                throw new ParseException("numeric attribute requires an integer value");
            }
        }
        Pattern regex = null;
        if ("~=".equals(operator) || "!~=".equals(operator)) {
            try {
                regex = Pattern.compile(expected);
            } catch (PatternSyntaxException e) {
                throw new ParseException("invalid regular expression");
            }
        }
        return new AttrPredicate(normalized, operator, expected, numericExpected, regex);
    }

    private static final class CssCompound {
        final String typeToken;
        final String idToken;
        final String shortClassToken;
        final List<AttrPredicate> attrs;
        final List<String> pseudos;

        CssCompound(String typeToken, String idToken, String shortClassToken,
                    List<AttrPredicate> attrs, List<String> pseudos) {
            this.typeToken = typeToken;
            this.idToken = idToken;
            this.shortClassToken = shortClassToken;
            this.attrs = attrs;
            this.pseudos = pseudos;
        }

        boolean matches(UiNode node) {
            if (typeToken != null && !"*".equals(typeToken) && !classMatches(node, typeToken)) {
                return false;
            }
            if (idToken != null && !idMatches(node, idToken)) return false;
            if (shortClassToken != null
                    && !UiText.shortClassName(node.className).equals(shortClassToken)
                    && !classMatches(node, shortClassToken)) {
                return false;
            }
            for (AttrPredicate predicate : attrs) {
                if (!predicate.matches(node)) return false;
            }
            for (String pseudo : pseudos) {
                if (!matchesPseudo(node, pseudo)) return false;
            }
            return true;
        }

        private static boolean matchesPseudo(UiNode node, String pseudo) {
            switch (pseudo) {
                case "clickable": return node.clickable;
                case "long-clickable":
                case "longclickable": return node.longClickable;
                case "checkable": return node.checkable;
                case "checked": return node.checked;
                case "selected": return node.selected;
                case "scrollable": return node.scrollable;
                case "password": return node.password;
                case "editable": return node.editable;
                case "multiline": return node.multiLine;
                case "focusable": return node.focusable;
                case "focused": return node.focused;
                case "enabled": return node.enabled;
                case "disabled": return !node.enabled;
                case "visible": return node.visibleToUser;
                case "invisible": return !node.visibleToUser;
                case "heading": return node.heading;
                case "important": return node.importantForAccessibility;
                default: return false;
            }
        }
    }

    private static final class CssParser {
        private final String input;
        private int pos;

        CssParser(String input) {
            this.input = input;
        }

        NodeMatcher parse() throws ParseException {
            List<CssCompound> compounds = new ArrayList<>();
            List<Character> combinators = new ArrayList<>();
            skipWhitespace();
            compounds.add(parseCompound());
            while (pos < input.length()) {
                boolean hadWhitespace = skipWhitespace();
                if (pos >= input.length()) break;
                char c = input.charAt(pos);
                char combinator;
                if (c == '>' || c == '+' || c == '~') {
                    combinator = c;
                    pos++;
                    skipWhitespace();
                } else if (hadWhitespace) {
                    combinator = ' ';
                } else {
                    throw new ParseException("unexpected character in selector");
                }
                if (pos >= input.length()) throw new ParseException("missing selector after combinator");
                combinators.add(combinator);
                compounds.add(parseCompound());
            }
            if (compounds.isEmpty()) throw new ParseException("missing selector");
            return new CssChain(compounds, combinators);
        }

        private boolean skipWhitespace() {
            int start = pos;
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) pos++;
            return pos > start;
        }

        private CssCompound parseCompound() throws ParseException {
            String typeToken = null;
            String idToken = null;
            String shortClassToken = null;
            List<AttrPredicate> attrs = new ArrayList<>();
            List<String> pseudos = new ArrayList<>();
            boolean any = false;
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (Character.isWhitespace(c) || c == '>' || c == '+' || c == '~') break;
                if (c == '*') {
                    if (any) throw new ParseException("unexpected * in selector");
                    typeToken = "*";
                    pos++;
                    any = true;
                } else if (c == '#') {
                    pos++;
                    String token = readIdToken();
                    if (token.isEmpty()) throw new ParseException("missing id after #");
                    idToken = token;
                    any = true;
                } else if (c == '.') {
                    pos++;
                    String token = readToken();
                    if (token.isEmpty()) throw new ParseException("missing class after .");
                    shortClassToken = token;
                    any = true;
                } else if (c == '[') {
                    int end = findClosing(pos, '[', ']');
                    if (end < 0) throw new ParseException("unclosed attribute bracket");
                    attrs.add(parseAttrPredicate(input.substring(pos + 1, end)));
                    pos = end + 1;
                    any = true;
                } else if (c == ':') {
                    pos++;
                    int start = pos;
                    while (pos < input.length()) {
                        char p = input.charAt(pos);
                        if (!Character.isLetter(p) && p != '-') break;
                        pos++;
                    }
                    String pseudo = input.substring(start, pos).toLowerCase(Locale.ROOT);
                    if (pseudo.isEmpty()) throw new ParseException("missing pseudo class");
                    if (!PSEUDO_NAMES.contains(pseudo)) {
                        throw new ParseException("unknown pseudo class: " + pseudo);
                    }
                    pseudos.add(pseudo);
                    any = true;
                } else if (Character.isLetter(c) || c == '_' || c == '$') {
                    if (typeToken != null || idToken != null || shortClassToken != null) {
                        throw new ParseException("unexpected type selector");
                    }
                    typeToken = readToken();
                    any = true;
                } else {
                    throw new ParseException("unexpected character in selector");
                }
            }
            if (!any) throw new ParseException("missing selector compound");
            return new CssCompound(typeToken, idToken, shortClassToken, attrs, pseudos);
        }

        private String readToken() {
            int start = pos;
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '$' || c == '.') {
                    pos++;
                } else {
                    break;
                }
            }
            return input.substring(start, pos);
        }

        private String readIdToken() {
            int start = pos;
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (Character.isLetterOrDigit(c) || c == '_' || c == '-' || c == '$' || c == '.'
                        || c == ':' || c == '/') {
                    pos++;
                } else {
                    break;
                }
            }
            return input.substring(start, pos);
        }

        private int findClosing(int start, char open, char close) throws ParseException {
            int depth = 0;
            char quote = 0;
            for (int i = start; i < input.length(); i++) {
                char c = input.charAt(i);
                if (quote != 0) {
                    if (c == '\\' && i + 1 < input.length()) i++;
                    else if (c == quote) quote = 0;
                    continue;
                }
                if (c == '\'' || c == '"' || c == '`') quote = c;
                else if (c == open) depth++;
                else if (c == close) {
                    depth--;
                    if (depth == 0) return i;
                }
            }
            return -1;
        }
    }

    private static final class CssChain implements NodeMatcher {
        private final List<CssCompound> compounds;
        private final List<Character> combinators;

        CssChain(List<CssCompound> compounds, List<Character> combinators) {
            this.compounds = compounds;
            this.combinators = combinators;
        }

        @Override
        public boolean matches(UiSnapshot snapshot, UiNode node) {
            return matchStep(node, compounds.size() - 1);
        }

        private boolean matchStep(UiNode node, int step) {
            if (!compounds.get(step).matches(node)) return false;
            if (step == 0) return true;
            char combinator = combinators.get(step - 1);
            if (combinator == '>') {
                return node.parent != null && matchStep(node.parent, step - 1);
            }
            if (combinator == ' ') {
                for (UiNode p = node.parent; p != null; p = p.parent) {
                    if (matchStep(p, step - 1)) return true;
                }
                return false;
            }
            if (combinator == '+') {
                UiNode previous = previousSibling(node);
                return previous != null && matchStep(previous, step - 1);
            }
            if (combinator == '~') {
                if (node.parent == null) return false;
                List<UiNode> siblings = node.parent.children;
                int end = Math.min(node.siblingIndex, siblings.size());
                for (int i = end - 1; i >= 0; i--) {
                    if (matchStep(siblings.get(i), step - 1)) return true;
                }
                return false;
            }
            return false;
        }

        private static UiNode previousSibling(UiNode node) {
            if (node.parent == null) return null;
            List<UiNode> siblings = node.parent.children;
            if (node.siblingIndex <= 0 || node.siblingIndex > siblings.size()) return null;
            return siblings.get(node.siblingIndex - 1);
        }
    }

    private static final class XStep {
        final String nodeTest;
        final char axis;
        final int position;
        final List<AttrPredicate> predicates;

        XStep(String nodeTest, char axis, int position, List<AttrPredicate> predicates) {
            this.nodeTest = nodeTest;
            this.axis = axis;
            this.position = position;
            this.predicates = predicates;
        }

        boolean matchesNode(UiSnapshot snapshot, UiNode node) {
            if (!classMatches(node, nodeTest)) return false;
            for (AttrPredicate predicate : predicates) {
                if (!predicate.matches(node)) return false;
            }
            if (position > 0) {
                int count = 0;
                if (node.parent == null) {
                    count = classMatches(snapshot.root, nodeTest) ? 1 : 0;
                    return count == position;
                }
                for (UiNode sibling : node.parent.children) {
                    if (classMatches(sibling, nodeTest)) {
                        count++;
                        if (sibling == node) break;
                    }
                }
                if (count != position) return false;
            }
            return true;
        }
    }

    private static final class XPathParser {
        private final String input;
        private int pos;

        XPathParser(String input) {
            this.input = input;
        }

        NodeMatcher parse() throws ParseException {
            List<XStep> steps = new ArrayList<>();
            while (pos < input.length()) {
                char axis;
                if (input.startsWith("//", pos)) {
                    axis = '/';
                    pos += 2;
                } else if (input.charAt(pos) == '/') {
                    axis = '>';
                    pos++;
                    if (pos < input.length() && input.charAt(pos) == '/') {
                        axis = '/';
                        pos++;
                    }
                } else {
                    throw new ParseException("expected / in XPath");
                }
                skipWhitespace();
                if (pos >= input.length()) throw new ParseException("missing XPath step");
                String raw = readStep();
                if (raw.isEmpty()) throw new ParseException("missing XPath step");
                XPathStep parsed = parseStep(raw);
                if (steps.isEmpty() && parsed.nodeTest.equalsIgnoreCase("hierarchy")
                        && parsed.predicates.isEmpty() && parsed.position == 0) {
                    continue;
                }
                if (steps.isEmpty() && axis == '>') axis = 'R';
                steps.add(new XStep(parsed.nodeTest, axis, parsed.position, parsed.predicates));
            }
            if (steps.isEmpty()) throw new ParseException("empty XPath");
            return new XPathChain(steps);
        }

        private String readStep() throws ParseException {
            int start = pos;
            int depth = 0;
            char quote = 0;
            while (pos < input.length()) {
                char c = input.charAt(pos);
                if (quote != 0) {
                    if (c == '\\' && pos + 1 < input.length()) pos++;
                    else if (c == quote) quote = 0;
                } else if (c == '\'' || c == '"') {
                    quote = c;
                } else if (c == '[') {
                    depth++;
                } else if (c == ']') {
                    depth--;
                    if (depth < 0) throw new ParseException("unbalanced XPath bracket");
                } else if (c == '/' && depth == 0) {
                    break;
                }
                pos++;
            }
            if (quote != 0 || depth != 0) throw new ParseException("unbalanced XPath step");
            return input.substring(start, pos).trim();
        }

        private void skipWhitespace() {
            while (pos < input.length() && Character.isWhitespace(input.charAt(pos))) pos++;
        }

        private XPathStep parseStep(String raw) throws ParseException {
            int i = 0;
            while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
            int start = i;
            while (i < raw.length()) {
                char c = raw.charAt(i);
                if (c == '[' || Character.isWhitespace(c)) break;
                if (!Character.isLetterOrDigit(c) && c != '_' && c != '-' && c != '$' && c != '.'
                        && c != '*') {
                    throw new ParseException("invalid XPath node test");
                }
                i++;
            }
            if (i == start) throw new ParseException("missing XPath node test");
            String nodeTest = raw.substring(start, i);
            int position = 0;
            List<AttrPredicate> predicates = new ArrayList<>();
            while (i < raw.length()) {
                while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
                if (i >= raw.length()) break;
                if (raw.charAt(i) != '[') throw new ParseException("expected XPath predicate");
                int end = findClosing(raw, i);
                if (end < 0) throw new ParseException("unclosed XPath predicate");
                String pred = raw.substring(i + 1, end).trim();
                i = end + 1;
                if (pred.isEmpty()) throw new ParseException("empty XPath predicate");
                if (pred.matches("[0-9]+")) {
                    try {
                        position = Integer.parseInt(pred);
                    } catch (NumberFormatException e) {
                        throw new ParseException("invalid XPath position");
                    }
                    if (position < 1) throw new ParseException("invalid XPath position");
                    continue;
                }
                for (String part : splitXPathAnd(pred)) {
                    predicates.add(parseXPathPredicate(part.trim()));
                }
            }
            return new XPathStep(nodeTest, predicates, position);
        }

        private List<String> splitXPathAnd(String pred) throws ParseException {
            List<String> out = new ArrayList<>();
            int depth = 0;
            char quote = 0;
            int start = 0;
            for (int i = 0; i < pred.length(); i++) {
                char c = pred.charAt(i);
                if (quote != 0) {
                    if (c == '\\' && i + 1 < pred.length()) i++;
                    else if (c == quote) quote = 0;
                    continue;
                }
                if (c == '\'' || c == '"') quote = c;
                else if (c == '(') depth++;
                else if (c == ')') {
                    depth--;
                    if (depth < 0) throw new ParseException("unbalanced XPath predicate");
                } else if (depth == 0 && pred.startsWith(" and ", i)) {
                    out.add(pred.substring(start, i));
                    start = i + 5;
                    i += 4;
                }
            }
            if (quote != 0 || depth != 0) throw new ParseException("unbalanced XPath predicate");
            out.add(pred.substring(start));
            return out;
        }

        private int findClosing(String raw, int start) throws ParseException {
            int depth = 0;
            char quote = 0;
            for (int i = start; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (quote != 0) {
                    if (c == '\\' && i + 1 < raw.length()) i++;
                    else if (c == quote) quote = 0;
                    continue;
                }
                if (c == '\'' || c == '"' || c == '`') quote = c;
                else if (c == '[') depth++;
                else if (c == ']') {
                    depth--;
                    if (depth == 0) return i;
                }
            }
            return -1;
        }

        private AttrPredicate parseXPathPredicate(String raw) throws ParseException {
            String pred = raw.trim();
            if (pred.isEmpty()) throw new ParseException("empty XPath predicate");
            String lower = pred.toLowerCase(Locale.ROOT);
            String function = null;
            for (String name : new String[]{"contains", "starts-with", "ends-with", "normalize-space"}) {
                if (lower.startsWith(name + "(") && pred.endsWith(")")) {
                    function = name;
                    break;
                }
            }
            if (function != null) {
                String inside = pred.substring(function.length() + 1, pred.length() - 1);
                List<String> args = splitFunctionArgs(inside);
                if (args.size() != 2) throw new ParseException("invalid XPath function call");
                String attrRaw = args.get(0).trim();
                if (!attrRaw.startsWith("@")) throw new ParseException("expected @attribute");
                String attr = normalizeAttr(attrRaw.substring(1));
                if (!KNOWN_ATTRS.contains(attr)) throw new ParseException("unknown attribute");
                String value = unquoteXPath(args.get(1).trim());
                if ("normalize-space".equals(function)) {
                    throw new ParseException("unsupported XPath function");
                }
                String op = "contains".equals(function) ? "*="
                        : ("starts-with".equals(function) ? "^=" : "$=");
                return buildAttrPredicate(attr, op, value);
            }
            if (!pred.startsWith("@")) throw new ParseException("expected @attribute in XPath");
            String body = pred.substring(1).trim();
            int opIndex = -1;
            String op = null;
            for (int i = 0; i < body.length(); i++) {
                char c = body.charAt(i);
                if (Character.isWhitespace(c) || c == '=' || c == '!' || c == '<' || c == '>') {
                    opIndex = i;
                    break;
                }
            }
            if (opIndex < 0) {
                String attr = normalizeAttr(body);
                if (!KNOWN_ATTRS.contains(attr)) throw new ParseException("unknown attribute");
                return buildAttrPredicate(attr, null, "");
            }
            String attrName = body.substring(0, opIndex).trim();
            String attr = normalizeAttr(attrName);
            if (!KNOWN_ATTRS.contains(attr)) throw new ParseException("unknown attribute");
            String rest = body.substring(opIndex).trim();
            String[] ops = {"!=", ">=", "<=", "=", ">", "<"};
            for (String candidate : ops) {
                if (rest.startsWith(candidate)) {
                    op = candidate;
                    rest = rest.substring(candidate.length()).trim();
                    break;
                }
            }
            if (op == null) throw new ParseException("unknown XPath operator");
            if (rest.isEmpty()) throw new ParseException("missing XPath value");
            String value = unquoteXPath(rest);
            return buildAttrPredicate(attr, op, value);
        }

        private List<String> splitFunctionArgs(String inside) throws ParseException {
            List<String> parts = new ArrayList<>();
            char quote = 0;
            int start = 0;
            for (int i = 0; i < inside.length(); i++) {
                char c = inside.charAt(i);
                if (quote != 0) {
                    if (c == '\\' && i + 1 < inside.length()) i++;
                    else if (c == quote) quote = 0;
                } else if (c == '\'' || c == '"') {
                    quote = c;
                } else if (c == ',') {
                    parts.add(inside.substring(start, i));
                    start = i + 1;
                }
            }
            if (quote != 0) throw new ParseException("unbalanced quote");
            parts.add(inside.substring(start));
            return parts;
        }

        private String unquoteXPath(String value) throws ParseException {
            if (value.isEmpty()) throw new ParseException("missing XPath value");
            char first = value.charAt(0);
            if (first == '\'' || first == '"') {
                if (value.length() < 2 || value.charAt(value.length() - 1) != first) {
                    throw new ParseException("unclosed XPath string");
                }
                String inner = value.substring(1, value.length() - 1);
                if (first == '\'' && inner.contains("\"")) return inner;
                StringBuilder out = new StringBuilder();
                for (int i = 0; i < inner.length(); i++) {
                    char c = inner.charAt(i);
                    if (c == '\\' && i + 1 < inner.length()) {
                        char esc = inner.charAt(++i);
                        switch (esc) {
                            case 'n': out.append('\n'); break;
                            case 'r': out.append('\r'); break;
                            case 't': out.append('\t'); break;
                            default: out.append(esc); break;
                        }
                    } else if (c == first && i + 1 < inner.length() && inner.charAt(i + 1) == first) {
                        out.append(first);
                        i++;
                    } else {
                        out.append(c);
                    }
                }
                return out.toString();
            }
            return value;
        }

        private AttrPredicate buildAttrPredicate(String attr, String op, String value)
                throws ParseException {
            boolean numericExpected = false;
            if (op != null && isNumericAttr(attr)) {
                try {
                    Long.parseLong(value.trim());
                    numericExpected = true;
                } catch (NumberFormatException e) {
                    throw new ParseException("numeric attribute requires an integer value");
                }
            }
            return new AttrPredicate(attr, op, value, numericExpected, null);
        }
    }

    private static final class XPathStep {
        final String nodeTest;
        final List<AttrPredicate> predicates;
        final int position;

        XPathStep(String nodeTest, List<AttrPredicate> predicates, int position) {
            this.nodeTest = nodeTest;
            this.predicates = predicates;
            this.position = position;
        }
    }

    private static final class XPathChain implements NodeMatcher {
        private final List<XStep> steps;

        XPathChain(List<XStep> steps) {
            this.steps = steps;
        }

        @Override
        public boolean matches(UiSnapshot snapshot, UiNode node) {
            return matchStep(snapshot, node, steps.size() - 1);
        }

        private boolean matchStep(UiSnapshot snapshot, UiNode node, int step) {
            XStep current = steps.get(step);
            if (!current.matchesNode(snapshot, node)) return false;
            if (step == 0) {
                return current.axis != 'R' || node == snapshot.root;
            }
            if (current.axis == '>') {
                return node.parent != null && matchStep(snapshot, node.parent, step - 1);
            }
            for (UiNode p = node.parent; p != null; p = p.parent) {
                if (matchStep(snapshot, p, step - 1)) return true;
            }
            return false;
        }
    }
}
