package io.github.abdurazaaqmohammed.domain.editor.mtsx;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Pure-Java parser and tokenizer for MT Manager {@code .mtsx} syntax definitions.
 * Modeled directly on MT's grammar loader ({@code styles.mtsx}, {@code builtins.mtsx},
 * {@code start/end} blocks, {@code defines/include}, and {@code group: link/linkAll/select}).
 */
public final class MtsxEngine {

    public static final int FLAG_BOLD = 1;
    public static final int FLAG_ITALIC = 2;
    public static final int FLAG_UNDERLINE = 4;
    public static final int FLAG_STRIKETHROUGH = 8;

    private static final int MAX_INCLUDE_DEPTH = 16;
    private static final int MAX_TOKEN_CHARS = 4 * 1024 * 1024;
    private static final int MAX_SPANS = 250_000;

    public static final class StyleDef {
        public final int id;
        public final String name;
        public final int dayColor;
        public final int nightColor;
        public final int flags;

        StyleDef(int id, String name, int dayColor, int nightColor, int flags) {
            this.id = id;
            this.name = name;
            this.dayColor = dayColor;
            this.nightColor = nightColor;
            this.flags = flags;
        }
    }

    public static final class SpanRun {
        public final int start;
        public final int end;
        public final int styleId;

        SpanRun(int start, int end, int styleId) {
            this.start = start;
            this.end = end;
            this.styleId = styleId;
        }
    }

    public static final class Grammar {
        public final String name;
        public final String scopeName;
        public final List<String> fileTypes;
        public final boolean hide;
        public final boolean ignoreCase;
        public final List<StyleDef> styles;
        public final Map<String, StyleDef> stylesByName;
        public final String lineCommentPrefix;
        final List<Node> rootNodes;
        final Map<String, List<Node>> nodeDefs;

        Grammar(String name, String scopeName, List<String> fileTypes, boolean hide, boolean ignoreCase,
                List<StyleDef> styles, Map<String, StyleDef> stylesByName,
                String lineCommentPrefix, List<Node> rootNodes, Map<String, List<Node>> nodeDefs) {
            this.name = name;
            this.scopeName = scopeName;
            this.fileTypes = Collections.unmodifiableList(fileTypes);
            this.hide = hide;
            this.ignoreCase = ignoreCase;
            this.styles = Collections.unmodifiableList(styles);
            this.stylesByName = Collections.unmodifiableMap(stylesByName);
            this.lineCommentPrefix = lineCommentPrefix;
            this.rootNodes = rootNodes;
            this.nodeDefs = nodeDefs;
        }

        public List<SpanRun> tokenize(CharSequence input) {
            if (input == null || input.length() == 0 || rootNodes.isEmpty()) {
                return Collections.emptyList();
            }
            int limit = Math.min(input.length(), MAX_TOKEN_CHARS);
            List<SpanRun> out = new ArrayList<>();
            MatchState state = new MatchState(input, limit, nodeDefs, stylesByName);
            NodeList runner = new NodeList(rootNodes);
            runner.reset(state, 0);
            int pos = 0;
            while (pos < limit && out.size() < MAX_SPANS) {
                Hit hit = runner.next(pos);
                if (hit == null) break;
                if (hit.end <= pos) {
                    pos++;
                    continue;
                }
                for (SpanRun r : hit.runs) {
                    if (out.size() >= MAX_SPANS) break;
                    if (r.end > r.start) out.add(r);
                }
                pos = hit.end;
            }
            return out;
        }
    }

    // Official default palette from MT Manager 2.26.10 assets/syntax/init/styles.mtsx
    private static final Object[][] DEFAULT_STYLES = {
            {"default",   0xFF000000, 0xFFA9B7C6, 0},
            {"string",    0xFF067D17, 0xFF6A8759, 0},
            {"strEscape", 0xFF0037A6, 0xFFCC7832, 0},
            {"comment",   0xFF8C8C8C, 0xFF808080, FLAG_ITALIC},
            {"meta",      0xFF9E880D, 0xFFBBB529, 0},
            {"number",    0xFF1750EB, 0xFF6897BB, 0},
            {"keyword",   0xFF0033B3, 0xFFCC7832, 0},
            {"keyword2",  0xFF800000, 0xFFAE8ABE, 0},
            {"constant",  0xFF871094, 0xFF9876AA, 0},
            {"type",      0xFF808000, 0xFF808000, 0},
            {"label",     0xFF7050E0, 0xFF6080B0, 0},
            {"variable",  0xFF1750EB, 0xFF58908A, 0},
            {"operator",  0xFF205060, 0xFF508090, 0},
            {"propKey",   0xFF083080, 0xFFCC7832, 0},
            {"propVal",   0xFF067D17, 0xFF6A8759, 0},
            {"tagName",   0xFF0030B3, 0xFFE8BF6A, 0},
            {"attrName",  0xFF174AD4, 0xFFBABABA, 0},
            {"namespace", 0xFF871094, 0xFF9876AA, 0},
            {"error",     0xFFF50000, 0xFFBC3F3C, 0},
    };

    private static final String BUILTINS_SOURCE = ""
            + "{name:#ESCAPED_CHAR#,contains:[{match:/\\\\./,0:\"strEscape\"}]}\n"
            + "{name:#SINGLE_QUOTED_STRING#,contains:[{style:\"string\",start:{match:/'/},end:{match:/(?m)'|$/},contains:[{builtin:#ESCAPED_CHAR#}]}]}\n"
            + "{name:#DOUBLE_QUOTED_STRING#,contains:[{style:\"string\",start:{match:/\"/},end:{match:/(?m)\"|$/},contains:[{builtin:#ESCAPED_CHAR#}]}]}\n"
            + "{name:#QUOTED_STRING#,contains:[{builtin:#SINGLE_QUOTED_STRING#},{builtin:#DOUBLE_QUOTED_STRING#}]}\n"
            + "{name:#JAVA_ESCAPED_CHAR#,contains:[{match:/\\\\([btnfr\"'\\\\]|([0-3]?[0-7])?[0-7]|[uU][0-9a-fA-F]{4})/,0:\"strEscape\"},{match:/\\\\./,0:\"error\"}]}\n"
            + "{name:#JAVA_SINGLE_QUOTED_STRING#,contains:[{style:\"string\",start:{match:/'/},end:{match:/(?m)'|$/},contains:[{builtin:#JAVA_ESCAPED_CHAR#}]}]}\n"
            + "{name:#JAVA_DOUBLE_QUOTED_STRING#,contains:[{style:\"string\",start:{match:/\"/},end:{match:/(?m)\"|$/},contains:[{builtin:#JAVA_ESCAPED_CHAR#}]}]}\n"
            + "{name:#JAVA_QUOTED_STRING#,contains:[{builtin:#JAVA_SINGLE_QUOTED_STRING#},{builtin:#JAVA_DOUBLE_QUOTED_STRING#}]}\n"
            + "{name:#C_ESCAPED_CHAR#,contains:[{match:/\\\\([abtnfrv?\"'\\\\]|[0-7]{1,3}|[uU][0-9a-fA-F]{4}(?:[0-9a-fA-F]{4})?|[xX][0-9a-fA-F]+)/,0:\"strEscape\"},{match:/\\\\./,0:\"error\"}]}\n"
            + "{name:#C_SINGLE_QUOTED_STRING#,contains:[{style:\"string\",start:{match:/'/},end:{match:/(?m)'|$/},contains:[{builtin:#C_ESCAPED_CHAR#}]}]}\n"
            + "{name:#C_DOUBLE_QUOTED_STRING#,contains:[{style:\"string\",start:{match:/\"/},end:{match:/(?m)\"|$/},contains:[{builtin:#C_ESCAPED_CHAR#}]}]}\n"
            + "{name:#C_QUOTED_STRING#,contains:[{builtin:#C_SINGLE_QUOTED_STRING#},{builtin:#C_DOUBLE_QUOTED_STRING#}]}\n"
            + "{name:#NORMAL_NUMBER#,contains:[{number:\"10|F\"}]}\n"
            + "{name:#PROGRAM_NUMBER#,contains:[{number:\"2|10|16|F|E\"}]}\n"
            + "{name:#PROGRAM_NUMBER2#,contains:[{number:\"10|16|F|E\"}]}\n"
            + "{name:#JAVA_NUMBER#,contains:[{number:\"2|10|16|F|E|P|_\",iSuffixes:\"L\",fSuffixes:\"F|D\"}]}\n"
            + "{name:#C_NUMBER#,contains:[{number:\"2|10|16|F|E|P|'\",iSuffixes:\"L|U|LU|UL\",fSuffixes:\"F\"}]}\n";

    private static volatile Map<String, List<Node>> cachedBuiltins;

    private MtsxEngine() {
    }

    public static Grammar parse(String mtsx, String fallbackName) {
        if (mtsx == null || mtsx.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty .mtsx content");
        }
        String clean = mtsx.startsWith("\uFEFF") ? mtsx.substring(1) : mtsx;
        List<Tok> toks = tokenizeDsl(clean);
        Parser p = new Parser(toks);
        return p.parseGrammar(fallbackName);
    }

    private static Map<String, List<Node>> getBuiltins() {
        Map<String, List<Node>> b = cachedBuiltins;
        if (b != null) return b;
        synchronized (MtsxEngine.class) {
            if (cachedBuiltins != null) return cachedBuiltins;
            Map<String, List<Node>> map = new HashMap<>();
            List<Tok> toks = tokenizeDsl(BUILTINS_SOURCE);
            Parser p = new Parser(toks);
            while (p.peek().type == TokType.LBRACE) {
                p.next();
                String bName = null;
                List<Node> nodes = Collections.emptyList();
                while (p.peek().type != TokType.RBRACE && p.peek().type != TokType.EOF) {
                    Tok k = p.next();
                    if (p.peek().type == TokType.COLON) p.next();
                    if ("name".equals(k.text) && p.peek().type == TokType.BUILTIN) {
                        bName = p.next().text;
                    } else if ("contains".equals(k.text)) {
                        nodes = p.parseNodeArray(false, Collections.emptyMap(), map, new StyleTable());
                    } else {
                        p.skipValue();
                    }
                    p.eatOptional(TokType.COMMA);
                }
                p.eatOptional(TokType.RBRACE);
                if (bName != null) map.put(bName, nodes);
            }
            cachedBuiltins = map;
            return map;
        }
    }

    // ---------- style table ----------

    static final class StyleTable {
        final List<StyleDef> list = new ArrayList<>();
        final Map<String, StyleDef> byName = new LinkedHashMap<>();

        StyleTable() {
            for (Object[] row : DEFAULT_STYLES) {
                add((String) row[0], (Integer) row[1], (Integer) row[2], (Integer) row[3]);
            }
        }

        StyleDef add(String name, int day, int night, int flags) {
            StyleDef existing = byName.get(name);
            if (existing != null) {
                StyleDef updated = new StyleDef(existing.id, name, day, night, flags);
                list.set(existing.id, updated);
                byName.put(name, updated);
                return updated;
            }
            StyleDef created = new StyleDef(list.size(), name, day, night, flags);
            list.add(created);
            byName.put(name, created);
            return created;
        }

        StyleDef getOrDefault(String name) {
            if (name == null || name.isEmpty()) return byName.get("default");
            StyleDef s = byName.get(name);
            return s != null ? s : byName.get("default");
        }

        int resolveId(String name) {
            StyleDef s = getOrDefault(name);
            return s != null ? s.id : 0;
        }
    }

    // ---------- matcher AST & runtime ----------

    static final class Hit {
        final int start;
        final int end;
        final List<SpanRun> runs;

        Hit(int start, int end, List<SpanRun> runs) {
            this.start = start;
            this.end = end;
            this.runs = runs;
        }
    }

    static final class MatchState {
        private static final Hit NO_HIT = new Hit(-1, -1, Collections.emptyList());
        final CharSequence input;
        final int limit;
        final Map<String, List<Node>> defs;
        final Map<String, StyleDef> styles;
        private final java.util.IdentityHashMap<Node, Hit> cache = new java.util.IdentityHashMap<>();
        private final java.util.IdentityHashMap<Node, Integer> cacheFrom = new java.util.IdentityHashMap<>();

        MatchState(CharSequence input, int limit, Map<String, List<Node>> defs, Map<String, StyleDef> styles) {
            this.input = input;
            this.limit = limit;
            this.defs = defs;
            this.styles = styles;
        }

        Hit findCached(Node node, int from, int endLimit, int depth) {
            if (endLimit != limit || !(node instanceof RegexNode)) {
                return node.find(this, from, endLimit, depth);
            }
            Integer cf = cacheFrom.get(node);
            Hit h = cache.get(node);
            if (cf != null && h != null && from >= cf && (h == NO_HIT || h.start >= from)) {
                return h == NO_HIT ? null : h;
            }
            Hit next = node.find(this, from, endLimit, depth);
            cacheFrom.put(node, from);
            cache.put(node, next != null ? next : NO_HIT);
            return next;
        }
    }

    interface Node {
        Hit find(MatchState state, int from, int endLimit, int depth);
        Hit matchAt(MatchState state, int pos, int endLimit, int depth);
    }

    static final class NodeList {
        private final List<Node> nodes;
        private Hit[] cached;
        private MatchState state;
        private int endLimit;

        NodeList(List<Node> nodes) {
            this.nodes = nodes;
        }

        void reset(MatchState state, int depth) {
            this.state = state;
            this.endLimit = state.limit;
            this.cached = new Hit[nodes.size()];
            for (int i = 0; i < nodes.size(); i++) {
                cached[i] = nodes.get(i).find(state, 0, endLimit, depth);
            }
        }

        void resetRange(MatchState state, int from, int endLimit, int depth) {
            this.state = state;
            this.endLimit = endLimit;
            this.cached = new Hit[nodes.size()];
            for (int i = 0; i < nodes.size(); i++) {
                cached[i] = state.findCached(nodes.get(i), from, endLimit, depth);
            }
        }

        Hit next(int minPos) {
            return next(minPos, 0);
        }

        Hit next(int minPos, int depth) {
            int bestIdx = -1;
            Hit best = null;
            for (int i = 0; i < nodes.size(); i++) {
                Hit h = cached[i];
                if (h != null && h.start < minPos) {
                    h = state.findCached(nodes.get(i), minPos, endLimit, depth);
                    cached[i] = h;
                }
                if (h != null && (best == null || h.start < best.start)) {
                    best = h;
                    bestIdx = i;
                }
            }
            return bestIdx < 0 ? null : best;
        }
    }

    static final class RegexNode implements Node {
        private final Pattern pattern;
        private final Map<Integer, Integer> groupStyleIds;
        private final boolean recordAllGroups;

        RegexNode(Pattern pattern, Map<Integer, Integer> groupStyleIds, boolean recordAllGroups) {
            this.pattern = pattern;
            this.groupStyleIds = groupStyleIds;
            this.recordAllGroups = recordAllGroups;
        }

        private Hit buildHit(Matcher m) {
            int start = m.start();
            int end = m.end();
            if (groupStyleIds.isEmpty()) {
                return new Hit(start, end, Collections.emptyList());
            }
            List<SpanRun> runs = new ArrayList<>();
            int maxGroup = m.groupCount();
            for (Map.Entry<Integer, Integer> e : groupStyleIds.entrySet()) {
                int g = e.getKey();
                if (g < 0 || g > maxGroup) continue;
                int gs = m.start(g);
                int ge = m.end(g);
                if (gs >= 0 && ge > gs) {
                    runs.add(new SpanRun(gs, ge, e.getValue()));
                }
            }
            if (runs.size() > 1 && recordAllGroups) {
                runs.sort((a, b) -> {
                    int c = Integer.compare(a.start, b.start);
                    return c != 0 ? c : Integer.compare(b.end, a.end);
                });
            }
            return new Hit(start, end, runs);
        }

        @Override
        public Hit find(MatchState state, int from, int endLimit, int depth) {
            if (pattern == null || from >= endLimit) return null;
            Matcher m = pattern.matcher(state.input);
            m.region(from, endLimit);
            m.useTransparentBounds(true);
            m.useAnchoringBounds(true);
            return m.find() ? buildHit(m) : null;
        }

        @Override
        public Hit matchAt(MatchState state, int pos, int endLimit, int depth) {
            if (pattern == null || pos > endLimit) return null;
            Matcher m = pattern.matcher(state.input);
            m.region(pos, endLimit);
            m.useTransparentBounds(true);
            m.useAnchoringBounds(true);
            return m.lookingAt() ? buildHit(m) : null;
        }
    }

    static final class StartEndNode implements Node {
        private final Node startNode;
        private final Node endNode;
        private final List<Node> children;
        private final int styleId;
        private final boolean matchEndFirst;

        StartEndNode(Node startNode, Node endNode, List<Node> children, int styleId, boolean matchEndFirst) {
            this.startNode = startNode;
            this.endNode = endNode;
            this.children = children;
            this.styleId = styleId;
            this.matchEndFirst = matchEndFirst;
        }

        private Hit completeFromStart(MatchState state, Hit startHit, int endLimit, int depth) {
            if (depth >= MAX_INCLUDE_DEPTH) return startHit;
            List<SpanRun> runs = new ArrayList<>();
            int cur = startHit.start;
            if (startHit.runs.isEmpty() && styleId >= 0 && startHit.end > startHit.start) {
                runs.add(new SpanRun(startHit.start, startHit.end, styleId));
            } else {
                runs.addAll(startHit.runs);
            }
            cur = startHit.end;

            if (matchEndFirst) {
                Hit endHit = endNode != null ? endNode.find(state, cur, endLimit, depth + 1) : null;
                int bodyEnd = endHit != null ? endHit.start : endLimit;
                cur = runChildrenUntil(state, cur, bodyEnd, runs, depth + 1);
                if (bodyEnd > cur && styleId >= 0) runs.add(new SpanRun(cur, bodyEnd, styleId));
                if (endHit != null) {
                    if (endHit.runs.isEmpty() && styleId >= 0 && endHit.end > endHit.start) {
                        runs.add(new SpanRun(endHit.start, endHit.end, styleId));
                    } else {
                        runs.addAll(endHit.runs);
                    }
                    return new Hit(startHit.start, endHit.end, runs);
                }
                return new Hit(startHit.start, bodyEnd, runs);
            }

            // Standard MT order (C12322): end competes directly against children.
            List<Node> combined = new ArrayList<>(children.size() + 1);
            if (endNode != null) combined.add(endNode);
            combined.addAll(children);
            NodeList list = new NodeList(combined);
            list.resetRange(state, cur, endLimit, depth + 1);
            while (cur <= endLimit) {
                Hit next = list.next(cur, depth + 1);
                if (next == null) {
                    if (endLimit > cur && styleId >= 0) runs.add(new SpanRun(cur, endLimit, styleId));
                    return new Hit(startHit.start, endLimit, runs);
                }
                if (next.start > cur && styleId >= 0) {
                    runs.add(new SpanRun(cur, next.start, styleId));
                }
                if (endNode != null && next == list.cached[0]) {
                    if (next.runs.isEmpty() && styleId >= 0 && next.end > next.start) {
                        runs.add(new SpanRun(next.start, next.end, styleId));
                    } else {
                        runs.addAll(next.runs);
                    }
                    return new Hit(startHit.start, next.end, runs);
                }
                runs.addAll(next.runs);
                cur = next.end > cur ? next.end : cur + 1;
            }
            return new Hit(startHit.start, Math.min(cur, endLimit), runs);
        }

        private int runChildrenUntil(MatchState state, int start, int bodyEnd, List<SpanRun> runs, int depth) {
            if (children.isEmpty() || start >= bodyEnd) return start;
            NodeList list = new NodeList(children);
            list.resetRange(state, start, bodyEnd, depth);
            int cur = start;
            while (cur < bodyEnd) {
                Hit next = list.next(cur, depth);
                if (next == null || next.end > bodyEnd) break;
                if (next.start > cur && styleId >= 0) runs.add(new SpanRun(cur, next.start, styleId));
                runs.addAll(next.runs);
                cur = next.end > cur ? next.end : cur + 1;
            }
            return cur;
        }

        @Override
        public Hit find(MatchState state, int from, int endLimit, int depth) {
            if (startNode == null || from >= endLimit) return null;
            Hit s = startNode.find(state, from, endLimit, depth + 1);
            return s == null ? null : completeFromStart(state, s, endLimit, depth);
        }

        @Override
        public Hit matchAt(MatchState state, int pos, int endLimit, int depth) {
            if (startNode == null || pos > endLimit) return null;
            Hit s = startNode.matchAt(state, pos, endLimit, depth + 1);
            return s == null ? null : completeFromStart(state, s, endLimit, depth);
        }
    }

    static final class GroupNode implements Node {
        static final int LINK = 0;
        static final int LINK_ALL = 1;
        static final int SELECT = 2;

        private final int mode;
        private final int styleId;
        private final List<Node> children;

        GroupNode(int mode, int styleId, List<Node> children) {
            this.mode = mode;
            this.styleId = styleId;
            this.children = children;
        }

        private void appendWithDefault(List<SpanRun> dst, Hit h) {
            if (h.runs.isEmpty() && styleId >= 0 && h.end > h.start) {
                dst.add(new SpanRun(h.start, h.end, styleId));
            } else {
                dst.addAll(h.runs);
            }
        }

        @Override
        public Hit find(MatchState state, int from, int endLimit, int depth) {
            if (children.isEmpty() || depth >= MAX_INCLUDE_DEPTH) return null;
            if (mode == SELECT) {
                NodeList list = new NodeList(children);
                list.resetRange(state, from, endLimit, depth + 1);
                Hit h = list.next(from, depth + 1);
                if (h == null) return null;
                List<SpanRun> runs = new ArrayList<>();
                appendWithDefault(runs, h);
                return new Hit(h.start, h.end, runs);
            }
            int pos = from;
            while (pos < endLimit) {
                Hit first = children.get(0).find(state, pos, endLimit, depth + 1);
                if (first == null) return null;
                Hit chain = chainFromFirst(state, first, endLimit, depth + 1);
                if (chain != null) return chain;
                pos = first.start + 1;
            }
            return null;
        }

        @Override
        public Hit matchAt(MatchState state, int pos, int endLimit, int depth) {
            if (children.isEmpty() || depth >= MAX_INCLUDE_DEPTH) return null;
            if (mode == SELECT) {
                for (Node child : children) {
                    Hit h = child.matchAt(state, pos, endLimit, depth + 1);
                    if (h != null) {
                        List<SpanRun> runs = new ArrayList<>();
                        appendWithDefault(runs, h);
                        return new Hit(h.start, h.end, runs);
                    }
                }
                return null;
            }
            Hit first = children.get(0).matchAt(state, pos, endLimit, depth + 1);
            return first == null ? null : chainFromFirst(state, first, endLimit, depth + 1);
        }

        private Hit chainFromFirst(MatchState state, Hit first, int endLimit, int depth) {
            List<SpanRun> runs = new ArrayList<>();
            appendWithDefault(runs, first);
            int curEnd = first.end;
            for (int i = 1; i < children.size(); i++) {
                Hit next = children.get(i).matchAt(state, curEnd, endLimit, depth);
                if (next == null) {
                    return mode == LINK_ALL ? null : new Hit(first.start, curEnd, runs);
                }
                appendWithDefault(runs, next);
                curEnd = next.end;
            }
            return new Hit(first.start, curEnd, runs);
        }
    }

    static final class IncludeNode implements Node {
        private final String target;

        IncludeNode(String target) {
            this.target = target;
        }

        @Override
        public Hit find(MatchState state, int from, int endLimit, int depth) {
            if (depth >= MAX_INCLUDE_DEPTH) return null;
            List<Node> list = state.defs.get(target);
            if (list == null || list.isEmpty()) return null;
            NodeList nl = new NodeList(list);
            nl.resetRange(state, from, endLimit, depth + 1);
            return nl.next(from, depth + 1);
        }

        @Override
        public Hit matchAt(MatchState state, int pos, int endLimit, int depth) {
            if (depth >= MAX_INCLUDE_DEPTH) return null;
            List<Node> list = state.defs.get(target);
            if (list == null || list.isEmpty()) return null;
            for (Node n : list) {
                Hit h = n.matchAt(state, pos, endLimit, depth + 1);
                if (h != null) return h;
            }
            return null;
        }
    }

    // ---------- DSL tokenizer ----------

    enum TokType { IDENT, STRING, REGEX, COLOR, BUILTIN, FLAG, NUMBER, LBRACE, RBRACE, LBRACK, RBRACK, LPAREN, RPAREN, COLON, COMMA, PLUS, GT, EOF }

    static final class Tok {
        final TokType type;
        final String text;

        Tok(TokType type, String text) {
            this.type = type;
            this.text = text;
        }
    }

    private static List<Tok> tokenizeDsl(String s) {
        List<Tok> out = new ArrayList<>();
        int i = 0;
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c)) {
                i++;
                continue;
            }
            if (c == '/' && i + 1 < n && s.charAt(i + 1) == '/') {
                i += 2;
                while (i < n && s.charAt(i) != '\n') i++;
                continue;
            }
            if (c == '"') {
                StringBuilder sb = new StringBuilder();
                i++;
                while (i < n) {
                    char ch = s.charAt(i++);
                    if (ch == '\\' && i < n) {
                        char esc = s.charAt(i++);
                        switch (esc) {
                            case 'n' -> sb.append('\n');
                            case 'r' -> sb.append('\r');
                            case 't' -> sb.append('\t');
                            case 'b' -> sb.append('\b');
                            case 'f' -> sb.append('\f');
                            case '"' -> sb.append('"');
                            case '\'' -> sb.append('\'');
                            case '\\' -> sb.append('\\');
                            default -> { sb.append('\\'); sb.append(esc); }
                        }
                    } else if (ch == '"') {
                        break;
                    } else {
                        sb.append(ch);
                    }
                }
                out.add(new Tok(TokType.STRING, sb.toString()));
                continue;
            }
            if (c == '/') {
                StringBuilder sb = new StringBuilder();
                boolean inClass = false;
                i++;
                while (i < n) {
                    char ch = s.charAt(i++);
                    if (ch == '\\' && i < n) {
                        char next = s.charAt(i++);
                        if (next == '/') sb.append('/');
                        else { sb.append('\\'); sb.append(next); }
                    } else if (ch == '[') {
                        inClass = true;
                        sb.append(ch);
                    } else if (ch == ']') {
                        inClass = false;
                        sb.append(ch);
                    } else if (ch == '/' && !inClass) {
                        break;
                    } else {
                        sb.append(ch);
                    }
                }
                out.add(new Tok(TokType.REGEX, sb.toString()));
                continue;
            }
            if (c == '#') {
                int j = i + 1;
                int close = s.indexOf('#', j);
                if (close > j && isBuiltinName(s, j, close)) {
                    out.add(new Tok(TokType.BUILTIN, s.substring(i, close + 1)));
                    i = close + 1;
                    continue;
                }
                while (j < n && isHex(s.charAt(j))) j++;
                out.add(new Tok(TokType.COLOR, s.substring(i, j)));
                i = j;
                continue;
            }
            if (c == '@') {
                int j = i + 1;
                while (j < n && Character.isLetter(s.charAt(j))) j++;
                out.add(new Tok(TokType.FLAG, s.substring(i + 1, j)));
                i = j;
                continue;
            }
            if (Character.isDigit(c)) {
                int j = i;
                while (j < n && Character.isDigit(s.charAt(j))) j++;
                out.add(new Tok(TokType.NUMBER, s.substring(i, j)));
                i = j;
                continue;
            }
            if (Character.isLetter(c) || c == '_') {
                int j = i;
                while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                out.add(new Tok(TokType.IDENT, s.substring(i, j)));
                i = j;
                continue;
            }
            switch (c) {
                case '{' -> out.add(new Tok(TokType.LBRACE, "{"));
                case '}' -> out.add(new Tok(TokType.RBRACE, "}"));
                case '[' -> out.add(new Tok(TokType.LBRACK, "["));
                case ']' -> out.add(new Tok(TokType.RBRACK, "]"));
                case '(' -> out.add(new Tok(TokType.LPAREN, "("));
                case ')' -> out.add(new Tok(TokType.RPAREN, ")"));
                case ':' -> out.add(new Tok(TokType.COLON, ":"));
                case ',' -> out.add(new Tok(TokType.COMMA, ","));
                case '+' -> out.add(new Tok(TokType.PLUS, "+"));
                case '>' -> out.add(new Tok(TokType.GT, ">"));
                default -> { }
            }
            i++;
        }
        out.add(new Tok(TokType.EOF, ""));
        return out;
    }

    private static boolean isBuiltinName(String s, int start, int end) {
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (!Character.isLetterOrDigit(c) && c != '_') return false;
        }
        return true;
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static int parseHexArgb(String token) {
        String h = token.startsWith("#") ? token.substring(1) : token;
        if (h.length() == 6) return (int) (0xFF000000L | Long.parseLong(h, 16));
        if (h.length() == 8) return (int) Long.parseLong(h, 16);
        return 0xFF000000;
    }

    private static int parseFlags(String s) {
        int f = 0;
        if (s == null) return 0;
        for (int i = 0; i < s.length(); i++) {
            switch (Character.toUpperCase(s.charAt(i))) {
                case 'B' -> f |= FLAG_BOLD;
                case 'I' -> f |= FLAG_ITALIC;
                case 'U' -> f |= FLAG_UNDERLINE;
                case 'S' -> f |= FLAG_STRIKETHROUGH;
                default -> { }
            }
        }
        return f;
    }

    // ---------- parser ----------

    static final class Parser {
        private static final Tok EOF_TOK = new Tok(TokType.EOF, "");
        private final List<Tok> toks;
        private int pos;

        Parser(List<Tok> toks) {
            this.toks = toks;
        }

        Tok peek() {
            return pos < toks.size() ? toks.get(pos) : EOF_TOK;
        }

        Tok next() {
            Tok t = peek();
            if (pos < toks.size()) pos++;
            return t;
        }

        boolean eatOptional(TokType type) {
            if (peek().type == type) {
                next();
                return true;
            }
            return false;
        }

        void skipValue() {
            Tok t = next();
            if (t.type == TokType.LBRACE) {
                int d = 1;
                while (d > 0 && peek().type != TokType.EOF) {
                    TokType nt = next().type;
                    if (nt == TokType.LBRACE) d++;
                    else if (nt == TokType.RBRACE) d--;
                }
            } else if (t.type == TokType.LBRACK) {
                int d = 1;
                while (d > 0 && peek().type != TokType.EOF) {
                    TokType nt = next().type;
                    if (nt == TokType.LBRACK) d++;
                    else if (nt == TokType.RBRACK) d--;
                }
            } else if (t.type == TokType.LPAREN) {
                int d = 1;
                while (d > 0 && peek().type != TokType.EOF) {
                    TokType nt = next().type;
                    if (nt == TokType.LPAREN) d++;
                    else if (nt == TokType.RPAREN) d--;
                }
            }
        }

        Grammar parseGrammar(String fallbackName) {
            String name = stripExt(fallbackName);
            List<String> fileTypes = new ArrayList<>();
            boolean hide = false;
            boolean ignoreCase = false;
            StyleTable styles = new StyleTable();
            Map<String, String> regexDefs = new HashMap<>();
            Map<String, List<Node>> nodeDefs = new HashMap<>();
            Map<String, List<Node>> builtins = getBuiltins();
            String lineComment = null;
            List<TokRange> deferredDefines = new ArrayList<>();
            List<TokRange> deferredContains = new ArrayList<>();
            List<Node> rootNodes = new ArrayList<>();

            eatOptional(TokType.LBRACE);
            while (peek().type != TokType.RBRACE && peek().type != TokType.EOF) {
                Tok key = next();
                if (key.type != TokType.IDENT) {
                    eatOptional(TokType.COMMA);
                    continue;
                }
                eatOptional(TokType.COLON);
                switch (key.text) {
                    case "name" -> {
                        if (peek().type == TokType.LBRACK) {
                            next();
                            boolean first = true;
                            while (peek().type != TokType.RBRACK && peek().type != TokType.EOF) {
                                if (peek().type == TokType.STRING) {
                                    String v = next().text;
                                    if (first) {
                                        name = v;
                                        first = false;
                                    } else {
                                        String ext = v.startsWith(".") ? v.substring(1) : v;
                                        if (!ext.isEmpty()) fileTypes.add(ext);
                                    }
                                } else {
                                    next();
                                }
                                eatOptional(TokType.COMMA);
                            }
                            eatOptional(TokType.RBRACK);
                        } else if (peek().type == TokType.STRING) {
                            name = next().text;
                        } else {
                            skipValue();
                        }
                    }
                    case "hide" -> hide = "true".equals(next().text);
                    case "ignoreCase" -> ignoreCase = "true".equals(next().text);
                    case "styles", "colors" -> parseStyles(styles);
                    case "comment" -> {
                        String c = parseLineComment();
                        if (c != null && lineComment == null) lineComment = c;
                    }
                    case "defines" -> deferredDefines.add(captureBracketRange(TokType.LBRACK, TokType.RBRACK));
                    case "contains" -> deferredContains.add(captureBracketRange(TokType.LBRACK, TokType.RBRACK));
                    default -> skipValue();
                }
                eatOptional(TokType.COMMA);
            }

            if (lineComment != null) {
                Pattern cp = compileSafe(Pattern.quote(lineComment) + ".*$", ignoreCase);
                Map<Integer, Integer> caps = Collections.singletonMap(0, styles.resolveId("comment"));
                rootNodes.add(new RegexNode(cp, caps, false));
            }
            for (TokRange r : deferredDefines) {
                Parser sub = new Parser(toks.subList(r.start, r.end));
                sub.parseDefines(ignoreCase, regexDefs, nodeDefs, builtins, styles);
            }
            for (TokRange r : deferredContains) {
                Parser sub = new Parser(toks.subList(r.start, r.end));
                rootNodes.addAll(sub.parseNodeEntries(ignoreCase, regexDefs, builtins, styles));
            }

            if (rootNodes.isEmpty()) {
                throw new IllegalArgumentException("No valid syntax rules found in .mtsx file");
            }
            String slug = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
            if (slug.isEmpty()) slug = "custom";
            return new Grammar(name, "source.custom." + slug, fileTypes, hide, ignoreCase,
                    styles.list, styles.byName, lineComment, rootNodes, nodeDefs);
        }

        private static final class TokRange {
            final int start;
            final int end;
            TokRange(int start, int end) { this.start = start; this.end = end; }
        }

        private TokRange captureBracketRange(TokType open, TokType close) {
            if (peek().type != open) {
                int s = pos;
                skipValue();
                return new TokRange(s, pos);
            }
            next();
            int start = pos;
            int depth = 1;
            while (depth > 0 && peek().type != TokType.EOF) {
                TokType t = next().type;
                if (t == open) depth++;
                else if (t == close) depth--;
            }
            return new TokRange(start, Math.max(start, pos - 1));
        }

        private void parseStyles(StyleTable table) {
            if (!eatOptional(TokType.LBRACK)) {
                skipValue();
                return;
            }
            while (peek().type != TokType.RBRACK && peek().type != TokType.EOF) {
                if (peek().type != TokType.STRING) {
                    next();
                    continue;
                }
                String styleName = next().text;
                String parentName = null;
                List<Integer> colors = new ArrayList<>();
                int flags = 0;
                boolean hasExplicitFlags = false;
                if (eatOptional(TokType.GT) && peek().type == TokType.STRING) {
                    parentName = next().text;
                }
                while (peek().type != TokType.RBRACK && peek().type != TokType.EOF) {
                    if (peek().type == TokType.COMMA) {
                        next();
                        continue;
                    }
                    if (peek().type == TokType.COLOR) {
                        colors.add(parseHexArgb(next().text));
                    } else if (peek().type == TokType.FLAG) {
                        flags |= parseFlags(next().text);
                        hasExplicitFlags = true;
                    } else {
                        break;
                    }
                }
                StyleDef base = parentName != null ? table.getOrDefault(parentName) : table.byName.get(styleName);
                if (base == null) base = table.getOrDefault("default");
                int day = colors.size() >= 1 ? colors.get(0) : base.dayColor;
                int night = colors.size() >= 2 ? colors.get(1) : (colors.size() == 1 ? colors.get(0) : base.nightColor);
                int finalFlags = hasExplicitFlags ? flags : base.flags;
                table.add(styleName, day, night, finalFlags);
            }
            eatOptional(TokType.RBRACK);
        }

        private String parseLineComment() {
            if (!eatOptional(TokType.LBRACE)) {
                skipValue();
                return null;
            }
            String startsWith = null;
            String endsWith = null;
            while (peek().type != TokType.RBRACE && peek().type != TokType.EOF) {
                Tok k = next();
                eatOptional(TokType.COLON);
                if ("startsWith".equals(k.text) && peek().type == TokType.STRING) {
                    startsWith = next().text;
                } else if ("endsWith".equals(k.text) && peek().type == TokType.STRING) {
                    endsWith = next().text;
                } else {
                    skipValue();
                }
                eatOptional(TokType.COMMA);
            }
            eatOptional(TokType.RBRACE);
            return endsWith == null ? startsWith : null;
        }

        private void parseDefines(boolean ignoreCase, Map<String, String> regexDefs,
                                  Map<String, List<Node>> nodeDefs,
                                  Map<String, List<Node>> builtins, StyleTable styles) {
            while (peek().type != TokType.EOF) {
                if (peek().type != TokType.STRING) {
                    next();
                    continue;
                }
                String defName = next().text;
                eatOptional(TokType.COLON);
                if (peek().type == TokType.LBRACK) {
                    nodeDefs.put(defName, parseNodeArray(ignoreCase, regexDefs, builtins, styles));
                } else if (peek().type == TokType.LBRACE) {
                    Node n = parseNode(ignoreCase, regexDefs, builtins, styles);
                    if (n != null) nodeDefs.put(defName, Collections.singletonList(n));
                } else {
                    String rx = parseRegexExpr(regexDefs);
                    if (rx != null) regexDefs.put(defName, rx);
                }
                eatOptional(TokType.COMMA);
            }
        }

        List<Node> parseNodeArray(boolean ignoreCase, Map<String, String> regexDefs,
                                  Map<String, List<Node>> builtins, StyleTable styles) {
            if (!eatOptional(TokType.LBRACK)) {
                skipValue();
                return Collections.emptyList();
            }
            List<Node> out = new ArrayList<>();
            while (peek().type != TokType.RBRACK && peek().type != TokType.EOF) {
                if (peek().type == TokType.LBRACE) {
                    Node n = parseNode(ignoreCase, regexDefs, builtins, styles);
                    if (n != null) out.add(n);
                } else {
                    next();
                }
                eatOptional(TokType.COMMA);
            }
            eatOptional(TokType.RBRACK);
            return out;
        }

        List<Node> parseNodeEntries(boolean ignoreCase, Map<String, String> regexDefs,
                                    Map<String, List<Node>> builtins, StyleTable styles) {
            List<Node> out = new ArrayList<>();
            while (peek().type != TokType.EOF) {
                if (peek().type == TokType.LBRACE) {
                    Node n = parseNode(ignoreCase, regexDefs, builtins, styles);
                    if (n != null) out.add(n);
                } else {
                    next();
                }
                eatOptional(TokType.COMMA);
            }
            return out;
        }

        private Node parseNode(boolean ignoreCase, Map<String, String> regexDefs,
                               Map<String, List<Node>> builtins, StyleTable styles) {
            if (!eatOptional(TokType.LBRACE)) return null;
            String matchRx = null;
            boolean recordAllGroups = false;
            Map<Integer, Integer> groupStyles = new LinkedHashMap<>();
            Node startNode = null;
            Node endNode = null;
            boolean matchEndFirst = false;
            String styleName = null;
            String groupType = null;
            String includeTarget = null;
            String builtinTarget = null;
            String numberSpec = null;
            String iSuffixes = "";
            String fSuffixes = "";
            List<Node> children = null;

            while (peek().type != TokType.RBRACE && peek().type != TokType.EOF) {
                Tok k = next();
                if (k.type == TokType.NUMBER && eatOptional(TokType.COLON)) {
                    int g = Integer.parseInt(k.text);
                    if (peek().type == TokType.STRING) {
                        groupStyles.put(g, styles.resolveId(next().text));
                    } else {
                        skipValue();
                    }
                } else if (k.type == TokType.IDENT) {
                    eatOptional(TokType.COLON);
                    switch (k.text) {
                        case "match" -> matchRx = parseRegexExpr(regexDefs);
                        case "recordAllGroups" -> recordAllGroups = "true".equals(next().text);
                        case "start" -> startNode = parseNode(ignoreCase, regexDefs, builtins, styles);
                        case "end" -> endNode = parseNode(ignoreCase, regexDefs, builtins, styles);
                        case "matchEndFirst" -> matchEndFirst = "true".equals(next().text);
                        case "style", "color" -> {
                            if (peek().type == TokType.STRING) styleName = next().text;
                            else skipValue();
                        }
                        case "group" -> groupType = next().text;
                        case "include" -> {
                            if (peek().type == TokType.STRING) includeTarget = next().text;
                            else skipValue();
                        }
                        case "builtin" -> {
                            if (peek().type == TokType.BUILTIN) builtinTarget = next().text;
                            else skipValue();
                        }
                        case "number" -> {
                            if (peek().type == TokType.STRING) numberSpec = next().text;
                            else skipValue();
                        }
                        case "iSuffixes" -> {
                            if (peek().type == TokType.STRING) iSuffixes = next().text;
                            else skipValue();
                        }
                        case "fSuffixes" -> {
                            if (peek().type == TokType.STRING) fSuffixes = next().text;
                            else skipValue();
                        }
                        case "contains" -> children = parseNodeArray(ignoreCase, regexDefs, builtins, styles);
                        default -> skipValue();
                    }
                }
                eatOptional(TokType.COMMA);
            }
            eatOptional(TokType.RBRACE);

            if (builtinTarget != null) {
                List<Node> list = builtins.get(builtinTarget);
                if (list == null || list.isEmpty()) return null;
                return list.size() == 1 ? list.get(0) : new GroupNode(GroupNode.SELECT, -1, list);
            }
            if (includeTarget != null) {
                return new IncludeNode(includeTarget);
            }
            if (numberSpec != null) {
                Pattern np = compileSafe(buildNumberRegex(numberSpec, iSuffixes, fSuffixes), true);
                return new RegexNode(np, Collections.singletonMap(0, styles.resolveId("number")), false);
            }
            if (groupType != null) {
                int mode = "linkAll".equals(groupType) ? GroupNode.LINK_ALL
                        : "select".equals(groupType) ? GroupNode.SELECT : GroupNode.LINK;
                int sId = styleName != null ? styles.resolveId(styleName) : -1;
                return new GroupNode(mode, sId, children != null ? children : Collections.emptyList());
            }
            if (startNode != null) {
                int sId = styleName != null ? styles.resolveId(styleName) : styles.resolveId("default");
                return new StartEndNode(startNode, endNode,
                        children != null ? children : Collections.emptyList(), sId, matchEndFirst);
            }
            if (matchRx != null) {
                if (groupStyles.isEmpty() && styleName != null) {
                    groupStyles.put(0, styles.resolveId(styleName));
                }
                return new RegexNode(compileSafe(matchRx, ignoreCase), groupStyles, recordAllGroups);
            }
            return null;
        }

        private String parseRegexExpr(Map<String, String> regexDefs) {
            StringBuilder sb = new StringBuilder();
            while (peek().type != TokType.EOF) {
                Tok t = peek();
                if (t.type == TokType.REGEX || t.type == TokType.STRING) {
                    sb.append(next().text);
                } else if (t.type == TokType.IDENT && "keywordsToRegex".equals(t.text)) {
                    next();
                    sb.append(parseKeywordsToRegex());
                } else if (t.type == TokType.IDENT && "includeRegex".equals(t.text)) {
                    next();
                    if (eatOptional(TokType.LPAREN)) {
                        if (peek().type == TokType.STRING) {
                            String def = regexDefs.get(next().text);
                            if (def != null) sb.append(def);
                        }
                        eatOptional(TokType.RPAREN);
                    }
                } else {
                    break;
                }
                if (!eatOptional(TokType.PLUS)) break;
            }
            return sb.length() == 0 ? null : sb.toString();
        }

        private String parseKeywordsToRegex() {
            if (!eatOptional(TokType.LPAREN)) return "";
            List<String> words = new ArrayList<>();
            while (peek().type != TokType.RPAREN && peek().type != TokType.EOF) {
                if (peek().type == TokType.STRING) {
                    for (String w : next().text.trim().split("\\s+")) {
                        if (!w.isEmpty()) words.add(w);
                    }
                } else {
                    next();
                }
                eatOptional(TokType.COMMA);
            }
            eatOptional(TokType.RPAREN);
            if (words.isEmpty()) return "";
            words.sort((a, b) -> Integer.compare(b.length(), a.length()));
            StringBuilder sb = new StringBuilder("(?<![\\w-])(?:");
            for (int i = 0; i < words.size(); i++) {
                if (i > 0) sb.append('|');
                sb.append(Pattern.quote(words.get(i)));
            }
            sb.append(")(?![\\w/-])");
            return sb.toString();
        }
    }

    private static String buildNumberRegex(String spec, String iSuffixes, String fSuffixes) {
        List<String> alts = new ArrayList<>();
        boolean hasHex = spec.contains("16");
        boolean hasBin = spec.contains("2");
        boolean hasFloat = spec.contains("F");
        boolean hasExp = spec.contains("E");
        String sufI = iSuffixes != null && !iSuffixes.isEmpty() ? "(?:" + iSuffixes + ")?" : "";
        String sufF = fSuffixes != null && !fSuffixes.isEmpty() ? "(?:" + fSuffixes + ")?" : "";
        if (hasHex) alts.add("0x[0-9a-fA-F_']+" + sufI);
        if (hasBin) alts.add("0b[01_']+" + sufI);
        if (hasFloat || hasExp) {
            String exp = hasExp ? "(?:[eE][+-]?[0-9]+)?" : "";
            alts.add("[0-9][0-9_']*\\.[0-9_']*" + exp + sufF);
            alts.add("[0-9][0-9_']*[eE][+-]?[0-9]+" + sufF);
        }
        alts.add("[0-9][0-9_']*" + sufI);
        return "(?<![\\w.])-?(?:" + String.join("|", alts) + ")(?![\\w.])";
    }

    private static Pattern compileSafe(String regex, boolean ignoreCase) {
        if (regex == null || regex.isEmpty()) return null;
        try {
            int flags = Pattern.MULTILINE | (ignoreCase ? Pattern.CASE_INSENSITIVE : 0);
            return Pattern.compile(regex, flags);
        } catch (PatternSyntaxException ignored) {
            return null;
        }
    }

    private static String stripExt(String name) {
        if (name == null || name.isEmpty()) return "Custom";
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
