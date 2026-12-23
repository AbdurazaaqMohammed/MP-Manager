package io.github.abdurazaaqmohammed.re.cfg;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;

/**
 * Control-flow graph built from decoded instructions.
 *
 * <p>Edges come from direct branch operands and from indirect branch
 * metadata. The graph stores incoming edges, immediate dominators,
 * immediate post-dominators, natural loops, merge points, switch tables,
 * and call or tail-call classification. All graph walks are iterative so
 * large functions do not hit the Java stack limit.
 */
public final class CfgGraph {

    /** Hard bound on rendered blocks; larger functions show the analysed prefix. */
    public static final int MAX_BLOCKS = 800;
    private static final int MAX_LAYERS = 400;

    public enum EdgeKind {
        FALLTHROUGH, TRUE, FALSE, UNCONDITIONAL, SWITCH
    }

    public static final class Edge {
        public final Node from;
        public final Node to;
        public final EdgeKind kind;
        public boolean back;

        Edge(Node from, Node to, EdgeKind kind) {
            this.from = from;
            this.to = to;
            this.kind = kind;
        }
    }

    public static final class NaturalLoop {
        public int id;
        public final Node header;
        public final Set<Node> body = new LinkedHashSet<>();
        public final List<Node> latches = new ArrayList<>();
        public int depth = 1;

        NaturalLoop(int id, Node header) {
            this.id = id;
            this.header = header;
            this.body.add(header);
        }

        public boolean contains(Node node) {
            return body.contains(node);
        }
    }

    public static final class SwitchTable {
        public final long branchAddress;
        public final long tableBase;
        public final long bound;
        public final int entrySize;
        public final String indexRegister;
        public final String targetRegister;
        public final boolean boundsChecked;
        public final List<Long> targets = new ArrayList<>();

        SwitchTable(long branchAddress, long tableBase, long bound, int entrySize,
                    String indexRegister, String targetRegister, boolean boundsChecked) {
            this.branchAddress = branchAddress;
            this.tableBase = tableBase;
            this.bound = bound;
            this.entrySize = entrySize;
            this.indexRegister = indexRegister == null ? "" : indexRegister;
            this.targetRegister = targetRegister == null ? "" : targetRegister;
            this.boundsChecked = boundsChecked;
        }
    }

    public static final class Node {
        public final long start;
        public long end;
        public final List<DisasmInsn> instructions = new ArrayList<>();
        public final List<Edge> outgoing = new ArrayList<>();
        public final List<Edge> incoming = new ArrayList<>();
        public int layer;
        public int orderInLayer;
        public boolean reachable;
        public boolean mergePoint;
        public boolean loopHeader;
        public int loopDepth;
        public boolean indirectBranch;
        public boolean switchBranch;
        public boolean hasCall;
        public boolean tailCall;
        public long callTarget = -1;
        public long tailCallTarget = -1;
        public Node immediateDominator;
        public Node immediatePostDominator;

        Node(long start) {
            this.start = start;
            this.end = start;
        }

        public String label() {
            return "L_" + Long.toHexString(start);
        }

        public int predecessorCount() {
            Set<Node> preds = new HashSet<>();
            for (Edge e : incoming) preds.add(e.from);
            return preds.size();
        }
    }

    public final List<Node> nodes = new ArrayList<>();
    public final Map<Long, Node> byStart = new LinkedHashMap<>();
    public final Node entry;
    public final int backEdgeCount;
    public final int exitEdgeCount;
    public final boolean truncated;
    public final Map<Node, Node> immediateDominators = new LinkedHashMap<>();
    public final Map<Node, Node> immediatePostDominators = new LinkedHashMap<>();
    public final List<NaturalLoop> loops = new ArrayList<>();
    public final List<Node> mergePoints = new ArrayList<>();
    public final List<SwitchTable> switches = new ArrayList<>();

    private CfgGraph(List<Node> built, Node entry, int backEdges, int exitEdges,
                     boolean truncated, List<NaturalLoop> naturalLoops,
                     List<SwitchTable> switchTables) {
        this.nodes.addAll(built);
        for (Node node : built) byStart.put(node.start, node);
        this.entry = entry;
        this.backEdgeCount = backEdges;
        this.exitEdgeCount = exitEdges;
        this.truncated = truncated;
        this.loops.addAll(naturalLoops);
        this.switches.addAll(switchTables);
        for (Node node : built) {
            if (node.immediateDominator != null) {
                immediateDominators.put(node, node.immediateDominator);
            }
            if (node.immediatePostDominator != null) {
                immediatePostDominators.put(node, node.immediatePostDominator);
            }
            if (node.mergePoint) mergePoints.add(node);
        }
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public Node blockContaining(long address) {
        Node found = null;
        for (Node node : nodes) {
            if (node.start > address) break;
            if (address >= node.start && address < node.end) found = node;
        }
        return found;
    }

    public int edgeCount() {
        int count = 0;
        for (Node node : nodes) count += node.outgoing.size();
        return count;
    }

    public NaturalLoop loopFor(Node node) {
        if (node == null) return null;
        NaturalLoop best = null;
        for (NaturalLoop loop : loops) {
            if (loop.contains(node) && (best == null || loop.body.size() < best.body.size())) {
                best = loop;
            }
        }
        return best;
    }

    // --------------------------------------------------------------- builders

    /** Builds a graph from the blocks already discovered by {@link NativeAnalyzer}. */
    public static CfgGraph fromFunction(NativeAnalyzer.Function function) {
        if (function == null) return empty();
        List<DisasmInsn> flat = new ArrayList<>();
        for (NativeAnalyzer.BasicBlock block : function.blocks) {
            if (block == null) continue;
            for (DisasmInsn insn : block.instructions) {
                if (insn != null) flat.add(insn);
            }
        }
        if (flat.isEmpty()) return empty();
        flat.sort(Comparator.comparingLong(i -> i.address));
        return build(flat);
    }

    /** Builds a graph from a flat instruction list (for screens that decode directly). */
    public static CfgGraph fromInstructions(long ignoredBaseAddress, List<DisasmInsn> instructions) {
        if (instructions == null || instructions.isEmpty()) return empty();
        List<DisasmInsn> flat = new ArrayList<>(instructions.size());
        for (DisasmInsn insn : instructions) if (insn != null) flat.add(insn);
        if (flat.isEmpty()) return empty();
        flat.sort(Comparator.comparingLong(i -> i.address));
        return build(flat);
    }

    public static CfgGraph empty() {
        return new CfgGraph(Collections.<Node>emptyList(), null, 0, 0, false,
                Collections.<NaturalLoop>emptyList(), Collections.<SwitchTable>emptyList());
    }

    private static CfgGraph build(List<DisasmInsn> flat) {
        // Deduplicate by address; keep the first decode.
        TreeMap<Long, DisasmInsn> unique = new TreeMap<>();
        for (DisasmInsn insn : flat) {
            if (!unique.containsKey(insn.address)) unique.put(insn.address, insn);
        }
        if (unique.isEmpty()) return empty();

        TreeSet<Long> addresses = new TreeSet<>(unique.keySet());
        TreeSet<Long> leaders = new TreeSet<>();
        leaders.add(unique.firstKey());
        for (DisasmInsn insn : unique.values()) {
            String mnemonic = NativeAnalyzer.mnemonic(insn.text);
            if (mnemonic == null) continue;
            if (NativeAnalyzer.endsBlock(mnemonic)) {
                long next = insn.address + Math.max(1, insn.size);
                Long ceil = addresses.ceiling(next);
                if (ceil != null) leaders.add(ceil);
            }
            if (!NativeAnalyzer.isCall(mnemonic)) {
                long target = NativeAnalyzer.branchTarget(insn.text);
                if (target > 0 && addresses.contains(target)) leaders.add(target);
            }
        }

        List<Node> nodes = new ArrayList<>();
        Node current = null;
        boolean truncated = false;
        for (DisasmInsn insn : unique.values()) {
            if (current == null || leaders.contains(insn.address)) {
                if (current != null && current.start == insn.address) {
                    // Keep the existing node for the same leader.
                } else {
                    if (nodes.size() >= MAX_BLOCKS) {
                        truncated = true;
                        break;
                    }
                    current = new Node(insn.address);
                    nodes.add(current);
                }
            }
            current.instructions.add(insn);
            current.end = Math.max(current.end, insn.address + Math.max(1, insn.size));
        }
        if (nodes.isEmpty()) return empty();

        Map<Long, Node> byStart = new HashMap<>();
        for (Node node : nodes) byStart.put(node.start, node);

        int exitEdges = 0;
        for (Node node : nodes) {
            if (node.instructions.isEmpty()) continue;
            classifyBlockMetadata(node, byStart);
            DisasmInsn last = node.instructions.get(node.instructions.size() - 1);
            String mnemonic = NativeAnalyzer.mnemonic(last.text);
            if (mnemonic == null) continue;
            long target = NativeAnalyzer.branchTarget(last.text);
            boolean targetInside = target > 0 && byStart.containsKey(target);
            if (isReturn(mnemonic, last.text)) continue;
            if (isIndirectBranch(mnemonic)) {
                node.indirectBranch = true;
                exitEdges++;
                continue;
            }
            if (isUnconditional(mnemonic)) {
                if (targetInside) {
                    edge(node, byStart.get(target), EdgeKind.UNCONDITIONAL);
                } else {
                    exitEdges++;
                    if (target > 0) {
                        node.tailCall = true;
                        node.tailCallTarget = target;
                    }
                }
                continue;
            }
            if (isConditional(mnemonic)) {
                if (targetInside) {
                    edge(node, byStart.get(target), EdgeKind.TRUE);
                } else {
                    exitEdges++;
                }
                Node fall = byStart.get(last.address + Math.max(1, last.size));
                if (fall != null) {
                    edge(node, fall, EdgeKind.FALSE);
                } else {
                    exitEdges++;
                }
                continue;
            }
            if (NativeAnalyzer.endsBlock(mnemonic)) {
                // Terminal instruction without a usable direct target.
                exitEdges++;
                continue;
            }
            Node fall = byStart.get(last.address + Math.max(1, last.size));
            if (fall != null) edge(node, fall, EdgeKind.FALLTHROUGH);
        }

        Node entry = nodes.get(0);
        List<SwitchTable> switches = detectSwitchTables(unique.values(), nodes);
        for (SwitchTable table : switches) {
            for (Node node : nodes) {
                if (table.branchAddress >= node.start && table.branchAddress < node.end) {
                    node.switchBranch = true;
                    node.indirectBranch = true;
                }
            }
        }

        // Reachability, dominators, natural loops, and layering.
        markReachable(entry, nodes);
        List<Node> reachable = new ArrayList<>();
        for (Node node : nodes) if (node.reachable) reachable.add(node);
        computeDominators(entry, reachable);
        List<Node> allRoots = new ArrayList<>();
        if (entry != null) allRoots.add(entry);
        for (Node node : nodes) if (!node.reachable) allRoots.add(node);
        List<NaturalLoop> naturalLoops = new ArrayList<>();
        int backEdges = computeNaturalLoops(nodes, allRoots, naturalLoops);
        assignLayers(entry, nodes);
        computePostDominators(reachable);
        detectMergePoints(nodes);

        return new CfgGraph(nodes, entry, backEdges, exitEdges, truncated,
                naturalLoops, switches);
    }

    private static void edge(Node from, Node to, EdgeKind kind) {
        if (from == null || to == null || from == to && kind == EdgeKind.FALLTHROUGH) return;
        Edge edge = new Edge(from, to, kind);
        from.outgoing.add(edge);
        to.incoming.add(edge);
    }

    private static boolean isReturn(String mnemonic, String text) {
        if (mnemonic.startsWith("ret")) return true;
        if ("bx".equals(mnemonic)) {
            String low = text == null ? "" : text.toLowerCase(Locale.ROOT);
            return low.contains("lr") || low.contains("x30");
        }
        if ("br".equals(mnemonic)) {
            String low = text == null ? "" : text.toLowerCase(Locale.ROOT);
            return low.contains("x30");
        }
        return "hlt".equals(mnemonic) || "ud2".equals(mnemonic) || "trap".equals(mnemonic);
    }

    private static boolean isIndirectBranch(String mnemonic) {
        return "br".equals(mnemonic) || "braa".equals(mnemonic) || "brab".equals(mnemonic)
                || "braaz".equals(mnemonic) || "brabz".equals(mnemonic);
    }

    private static boolean isUnconditional(String mnemonic) {
        return "b".equals(mnemonic) || "jmp".equals(mnemonic) || "b.al".equals(mnemonic)
                || "bal".equals(mnemonic) || "bnv".equals(mnemonic);
    }

    private static boolean isConditional(String mnemonic) {
        if (isUnconditional(mnemonic)) return false;
        if (mnemonic.startsWith("b.")) return true;
        if (mnemonic.length() == 3 && mnemonic.charAt(0) == 'b'
                && ARM_CONDITIONS.contains(mnemonic.substring(1))) return true;
        if (mnemonic.startsWith("cbz") || mnemonic.startsWith("cbnz")
                || mnemonic.startsWith("tbz") || mnemonic.startsWith("tbnz")) return true;
        return mnemonic.length() > 1 && mnemonic.charAt(0) == 'j' && !"jmp".equals(mnemonic);
    }

    private static final Set<String> ARM_CONDITIONS = new HashSet<>(java.util.Arrays.asList(
            "eq", "ne", "cs", "hs", "cc", "lo", "mi", "pl", "vs", "vc", "hi", "ls",
            "ge", "lt", "gt", "le", "al", "nv"));

    private static void classifyBlockMetadata(Node node, Map<Long, Node> byStart) {
        for (DisasmInsn insn : node.instructions) {
            String mnemonic = NativeAnalyzer.mnemonic(insn.text);
            if (mnemonic == null) continue;
            if (NativeAnalyzer.isCall(mnemonic)) {
                node.hasCall = true;
                long target = NativeAnalyzer.branchTarget(insn.text);
                if (target > 0) node.callTarget = target;
            }
            if (mnemonic.equals("br") && !isReturn(mnemonic, insn.text)) {
                node.indirectBranch = true;
            }
            if (isUnconditional(mnemonic)) {
                long target = NativeAnalyzer.branchTarget(insn.text);
                if (target > 0 && !byStart.containsKey(target)) {
                    node.tailCall = true;
                    node.tailCallTarget = target;
                }
            }
        }
    }

    // ------------------------------------------------------- switch detection

    private static final Pattern REG_AND_IMM = Pattern.compile(
            "^\\s*([a-z][a-z0-9]*)\\s+([xw]\\d+),\\s*#?(-?0x[0-9a-f]+|-?\\d+)");
    private static final Pattern ADD_REG = Pattern.compile(
            "^\\s*add\\s+([xw]\\d+),\\s*([xw]\\d+),\\s*#?(-?0x[0-9a-f]+|-?\\d+)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TABLE_LOAD = Pattern.compile(
            "^\\s*(ldrsw|ldr|ldrh|ldrb|ldrsb|ldrsh)\\s+([xw]\\d+),\\s*\\[([xw]\\d+),\\s*([xw]\\d+)(?:,\\s*lsl\\s*#(\\d+))?\\]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CMP_REG = Pattern.compile(
            "^\\s*cmp\\s+([xw]\\d+),\\s*#?(-?0x[0-9a-f]+|-?\\d+)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BRANCH_REG = Pattern.compile(
            "^\\s*(br|braa|brab|braaz|brabz)\\s+([xw]\\d+)\\s*$",
            Pattern.CASE_INSENSITIVE);

    private static List<SwitchTable> detectSwitchTables(Iterable<DisasmInsn> ordered,
                                                        List<Node> nodes) {
        List<SwitchTable> out = new ArrayList<>();
        Map<String, Long> constants = new HashMap<>();
        String tableTargetReg = null;
        String tableIndexReg = null;
        String tableBaseReg = null;
        int tableShift = 2;
        long tableBound = -1;
        boolean tableBoundsChecked = false;
        long pendingBound = -1;
        String pendingReg = null;
        boolean pendingChecked = false;

        for (DisasmInsn insn : ordered) {
            String text = insn.text == null ? "" : insn.text.trim();
            String mnemonic = NativeAnalyzer.mnemonic(text);
            if (mnemonic == null) continue;

            if (mnemonic.equals("adrp") || mnemonic.equals("adr")) {
                Matcher m = REG_AND_IMM.matcher(text);
                long target = NativeAnalyzer.branchTarget(text);
                if (m.find() && target > 0) {
                    constants.put(normalizeReg(m.group(2)), target);
                }
                continue;
            }
            if (mnemonic.equals("add")) {
                Matcher m = ADD_REG.matcher(text);
                if (m.find()) {
                    String dst = normalizeReg(m.group(1));
                    String src = normalizeReg(m.group(2));
                    Long base = constants.get(src);
                    if (base != null) {
                        Long imm = parseNumber(m.group(3));
                        if (imm != null) constants.put(dst, base + imm);
                    }
                }
                continue;
            }
            Matcher load = TABLE_LOAD.matcher(text);
            if (load.find()) {
                tableTargetReg = normalizeReg(load.group(2));
                tableBaseReg = normalizeReg(load.group(3));
                tableIndexReg = normalizeReg(load.group(4));
                tableShift = load.group(5) == null ? 2 : parseInt(load.group(5), 2);
                if (pendingReg != null && pendingReg.equals(tableIndexReg)) {
                    tableBound = pendingBound;
                    tableBoundsChecked = pendingChecked;
                } else {
                    tableBound = -1;
                    tableBoundsChecked = false;
                }
                pendingReg = null;
                pendingBound = -1;
                pendingChecked = false;
                continue;
            }
            Matcher cmp = CMP_REG.matcher(text);
            if (cmp.find()) {
                String reg = normalizeReg(cmp.group(1));
                if (tableIndexReg == null || reg.equals(tableIndexReg)) {
                    Long bound = parseNumber(cmp.group(2));
                    long value = bound == null ? -1 : bound;
                    if (tableIndexReg != null && reg.equals(tableIndexReg)) {
                        tableBound = value;
                        tableBoundsChecked = false;
                    } else {
                        pendingBound = value;
                        pendingReg = reg;
                        pendingChecked = false;
                    }
                }
                continue;
            }
            if (mnemonic.startsWith("b.") && isBoundsCheckCondition(mnemonic)) {
                if (pendingReg != null) {
                    pendingChecked = true;
                }
                if (tableIndexReg != null) {
                    tableBoundsChecked = true;
                }
                continue;
            }
            Matcher br = BRANCH_REG.matcher(text);
            if (br.find()) {
                String reg = normalizeReg(br.group(2));
                if (tableTargetReg != null && reg.equals(tableTargetReg)) {
                    long base = 0;
                    Long resolved = constants.get(tableBaseReg);
                    if (resolved != null) base = resolved;
                    out.add(new SwitchTable(
                            insn.address, base & 0xFFFFFFFFL,
                            tableBound,
                            1 << Math.max(0, Math.min(4, tableShift)),
                            tableIndexReg, tableTargetReg, tableBoundsChecked));
                    tableTargetReg = null;
                    tableBaseReg = null;
                    tableIndexReg = null;
                    tableBound = -1;
                    tableBoundsChecked = false;
                }
            }
        }
        return out;
    }

    private static boolean isBoundsCheckCondition(String mnemonic) {
        return mnemonic.equals("b.hs") || mnemonic.equals("b.hi")
                || mnemonic.equals("b.ls") || mnemonic.equals("b.lo")
                || mnemonic.equals("b.cs") || mnemonic.equals("b.cc");
    }

    private static String normalizeReg(String reg) {
        if (reg == null) return "";
        String low = reg.toLowerCase(Locale.ROOT);
        if (low.length() > 1 && (low.charAt(0) == 'x' || low.charAt(0) == 'w')) {
            return low.substring(1);
        }
        return low;
    }

    private static Long parseNumber(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replace("#", "");
        try {
            boolean neg = s.startsWith("-");
            if (neg) s = s.substring(1);
            long value;
            if (s.startsWith("0x") || s.startsWith("0X")) {
                value = Long.parseLong(s.substring(2), 16);
            } else {
                value = Long.parseLong(s, 10);
            }
            return neg ? -value : value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int parseInt(String raw, int fallback) {
        Long v = parseNumber(raw);
        return v == null ? fallback : (int) Math.max(0, v);
    }

    // ------------------------------------------------------ dominators & loops

    private static void markReachable(Node entry, List<Node> nodes) {
        for (Node node : nodes) node.reachable = false;
        if (entry == null) return;
        ArrayDeque<Node> queue = new ArrayDeque<>();
        entry.reachable = true;
        queue.add(entry);
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            for (Edge edge : node.outgoing) {
                if (!edge.to.reachable) {
                    edge.to.reachable = true;
                    queue.add(edge.to);
                }
            }
        }
    }

    private static List<Node> reversePostorder(Node root, Set<Node> allowed) {
        List<Node> post = new ArrayList<>();
        Set<Node> visited = new HashSet<>();
        if (root == null) return post;
        ArrayDeque<Node> nodeStack = new ArrayDeque<>();
        ArrayDeque<Integer> edgeStack = new ArrayDeque<>();
        visited.add(root);
        nodeStack.push(root);
        edgeStack.push(0);
        while (!nodeStack.isEmpty()) {
            Node node = nodeStack.peek();
            int index = edgeStack.pop();
            if (index < node.outgoing.size()) {
                edgeStack.push(index + 1);
                Node next = node.outgoing.get(index).to;
                if ((allowed == null || allowed.contains(next)) && visited.add(next)) {
                    nodeStack.push(next);
                    edgeStack.push(0);
                }
            } else {
                nodeStack.pop();
                post.add(node);
            }
        }
        Collections.reverse(post);
        return post;
    }

    private static void computeDominators(Node entry, List<Node> reachable) {
        for (Node node : reachable) node.immediateDominator = null;
        if (entry == null) return;
        Set<Node> allowed = new HashSet<>(reachable);
        List<Node> rpo = reversePostorder(entry, allowed);
        Map<Node, Integer> postNumber = new HashMap<>();
        // reversePostorder returns entry first; dominance intersection uses
        // postorder numbers where the entry has the largest value.
        for (int i = 0; i < rpo.size(); i++) {
            postNumber.put(rpo.get(i), rpo.size() - 1 - i);
        }
        Map<Node, Node> idom = new HashMap<>();
        idom.put(entry, entry);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int i = 1; i < rpo.size(); i++) {
                Node node = rpo.get(i);
                Node newIdom = null;
                for (Edge edge : node.incoming) {
                    Node pred = edge.from;
                    if (!idom.containsKey(pred)) continue;
                    if (newIdom == null) newIdom = pred;
                    else newIdom = intersectDominators(pred, newIdom, idom, postNumber);
                }
                if (newIdom != null && idom.get(node) != newIdom) {
                    idom.put(node, newIdom);
                    changed = true;
                }
            }
        }
        for (Node node : rpo) {
            if (node == entry) {
                node.immediateDominator = null;
            } else {
                Node dom = idom.get(node);
                node.immediateDominator = dom == node ? null : dom;
            }
        }
    }

    private static Node intersectDominators(Node a, Node b, Map<Node, Node> idom,
                                            Map<Node, Integer> postNumber) {
        while (a != b) {
            while (postNumber.get(a) < postNumber.get(b)) {
                a = idom.get(a);
                if (a == null) return b;
            }
            while (postNumber.get(b) < postNumber.get(a)) {
                b = idom.get(b);
                if (b == null) return a;
            }
        }
        return a;
    }

    private static boolean dominates(Node a, Node b, Map<Node, Node> idom) {
        if (a == null || b == null) return false;
        Node cur = b;
        Set<Node> seen = new HashSet<>();
        while (cur != null && seen.add(cur)) {
            if (cur == a) return true;
            Node next = idom.get(cur);
            if (next == cur) break;
            cur = next;
        }
        return false;
    }

    /**
     * Marks back edges with the dominator relation and builds natural loops.
     * Unreachable islands get their own root dominator pass.
     */
    private static int computeNaturalLoops(List<Node> nodes, List<Node> roots,
                                           List<NaturalLoop> outLoops) {
        int backEdges = 0;
        Set<Node> processed = new HashSet<>();
        for (Node root : roots) {
            if (!processed.add(root)) continue;
            // Collect the component reachable from this root without crossing
            // into already processed nodes.
            List<Node> component = new ArrayList<>();
            ArrayDeque<Node> queue = new ArrayDeque<>();
            queue.add(root);
            Set<Node> seen = new HashSet<>();
            seen.add(root);
            while (!queue.isEmpty()) {
                Node n = queue.poll();
                component.add(n);
                for (Edge e : n.outgoing) {
                    if (!processed.contains(e.to) && seen.add(e.to)) {
                        queue.add(e.to);
                    }
                }
            }
            processed.addAll(component);
            Map<Node, Node> idom = new HashMap<>();
            computeDominators(root, component);
            for (Node n : component) {
                if (n.immediateDominator != null) idom.put(n, n.immediateDominator);
                else if (n == root) idom.put(n, n);
            }

            Map<Node, NaturalLoop> byHeader = new HashMap<>();
            for (Node from : component) {
                for (Edge e : from.outgoing) {
                    if (!seen.contains(e.to)) continue;
                    boolean isBack = e.to == from || dominates(e.to, from, idom);
                    if (!isBack) continue;
                    e.back = true;
                    backEdges++;
                    Node header = e.to;
                    NaturalLoop loop = byHeader.get(header);
                    if (loop == null) {
                        loop = new NaturalLoop(outLoops.size() + 1, header);
                        byHeader.put(header, loop);
                        outLoops.add(loop);
                    }
                    if (!loop.latches.contains(from)) loop.latches.add(from);
                    if (loop.body.add(from) && from != header) {
                        ArrayDeque<Node> work = new ArrayDeque<>();
                        work.add(from);
                        while (!work.isEmpty()) {
                            Node cur = work.poll();
                            for (Edge incoming : cur.incoming) {
                                Node pred = incoming.from;
                                if (!seen.contains(pred)) continue;
                                if (loop.body.add(pred) && pred != header) {
                                    work.add(pred);
                                }
                            }
                        }
                    }
                }
            }
        }
        // Compute loop nesting depth and node depth values.
        for (NaturalLoop loop : outLoops) {
            int depth = 1;
            for (NaturalLoop other : outLoops) {
                if (other == loop) continue;
                if (other.body.size() > loop.body.size()
                        && other.body.containsAll(loop.body)) {
                    depth++;
                }
            }
            loop.depth = depth;
            loop.header.loopHeader = true;
        }
        for (Node node : nodes) {
            int depth = 0;
            for (NaturalLoop loop : outLoops) {
                if (loop.contains(node)) depth++;
            }
            node.loopDepth = depth;
        }
        return backEdges;
    }

    private static void assignLayers(Node entry, List<Node> nodes) {
        for (Node node : nodes) {
            node.layer = 0;
            node.reachable = node.reachable && entry != null;
        }
        if (entry == null) return;
        List<Node> reachable = new ArrayList<>();
        for (Node node : nodes) if (node.reachable) reachable.add(node);
        int maxReachableLayer = layerComponent(reachable, entry, 0);

        // Group unreachable nodes into weakly connected components and place
        // each island below the reachable graph, in ascending address order.
        Set<Node> remaining = new LinkedHashSet<>();
        for (Node node : nodes) if (!node.reachable) remaining.add(node);
        int nextLayer = maxReachableLayer + 2;
        while (!remaining.isEmpty()) {
            Node seed = null;
            for (Node node : remaining) {
                seed = node;
                break;
            }
            if (seed == null) break;
            Set<Node> component = new LinkedHashSet<>();
            ArrayDeque<Node> queue = new ArrayDeque<>();
            queue.add(seed);
            component.add(seed);
            while (!queue.isEmpty()) {
                Node n = queue.poll();
                for (Edge e : n.outgoing) {
                    if (remaining.contains(e.to) && component.add(e.to)) queue.add(e.to);
                }
                for (Edge e : n.incoming) {
                    if (remaining.contains(e.from) && component.add(e.from)) queue.add(e.from);
                }
            }
            remaining.removeAll(component);
            // Choose a root with no incoming edge from the same component.
            Node componentRoot = null;
            long bestStart = Long.MAX_VALUE;
            for (Node n : component) {
                boolean hasLocalPred = false;
                for (Edge e : n.incoming) {
                    if (component.contains(e.from)) {
                        hasLocalPred = true;
                        break;
                    }
                }
                if (!hasLocalPred && n.start < bestStart) {
                    bestStart = n.start;
                    componentRoot = n;
                }
            }
            if (componentRoot == null) {
                for (Node n : component) {
                    if (n.start < bestStart) {
                        bestStart = n.start;
                        componentRoot = n;
                    }
                }
            }
            int islandMax = layerComponent(new ArrayList<>(component), componentRoot, nextLayer);
            nextLayer = islandMax + 2;
        }

        Map<Integer, List<Node>> byLayer = new TreeMap<>();
        for (Node node : nodes) {
            byLayer.computeIfAbsent(node.layer, k -> new ArrayList<>()).add(node);
        }
        for (List<Node> layerNodes : byLayer.values()) {
            layerNodes.sort(Comparator.comparingLong(n -> n.start));
            for (int i = 0; i < layerNodes.size(); i++) {
                layerNodes.get(i).orderInLayer = i;
            }
        }
    }

    private static int layerComponent(List<Node> component, Node root, int baseLayer) {
        if (component.isEmpty()) return baseLayer;
        Set<Node> inComponent = new HashSet<>(component);
        for (Node node : component) node.layer = baseLayer;
        // Kahn longest-path layering over non-back edges.
        Map<Node, Integer> indegree = new HashMap<>();
        for (Node node : component) {
            int count = 0;
            for (Edge e : node.incoming) {
                if (e.back || !inComponent.contains(e.from)) continue;
                // Ignore self-edges that were not marked back yet.
                if (e.from == node) continue;
                count++;
            }
            indegree.put(node, count);
        }
        ArrayDeque<Node> queue = new ArrayDeque<>();
        for (Node node : component) {
            if (indegree.get(node) == 0) queue.add(node);
        }
        int maxLayer = baseLayer;
        int processed = 0;
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            processed++;
            if (root != null && node == root) node.layer = baseLayer;
            if (node.layer > maxLayer) maxLayer = node.layer;
            for (Edge e : node.outgoing) {
                if (e.back || !inComponent.contains(e.to)) continue;
                if (e.from == e.to) continue;
                Node target = e.to;
                int candidate = Math.min(baseLayer + MAX_LAYERS - 1, node.layer + 1);
                if (candidate > target.layer) target.layer = candidate;
                int deg = indegree.get(target) - 1;
                indegree.put(target, deg);
                if (deg == 0) queue.add(target);
            }
        }
        // A cycle without a dominator-marked back edge can remain. Lay out the
        // residual nodes below the current layers in address order.
        if (processed < component.size()) {
            List<Node> residual = new ArrayList<>();
            for (Node node : component) if (indegree.get(node) > 0) residual.add(node);
            residual.sort(Comparator.comparingLong(n -> n.start));
            int layer = maxLayer + 1;
            for (Node node : residual) {
                node.layer = Math.min(baseLayer + MAX_LAYERS - 1, layer);
                if (node.layer > maxLayer) maxLayer = node.layer;
            }
        }
        return maxLayer;
    }

    private static void computePostDominators(List<Node> reachable) {
        if (reachable.isEmpty()) return;
        Set<Node> set = new HashSet<>(reachable);
        int n = reachable.size();
        int exitBit = n;
        Map<Node, Integer> index = new HashMap<>();
        for (int i = 0; i < n; i++) index.put(reachable.get(i), i);
        Map<Node, BitSet> pdom = new HashMap<>();
        for (int i = 0; i < n; i++) {
            Node node = reachable.get(i);
            BitSet initial = new BitSet(n + 1);
            initial.set(0, n + 1);
            pdom.put(node, initial);
        }
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Node node : reachable) {
                BitSet next = new BitSet(n + 1);
                next.set(0, n + 1);
                List<Edge> outs = node.outgoing;
                boolean hasSuccessor = false;
                for (Edge e : outs) {
                    if (!set.contains(e.to)) continue;
                    hasSuccessor = true;
                    next.and(pdom.get(e.to));
                }
                if (!hasSuccessor) {
                    BitSet exitSet = new BitSet(n + 1);
                    exitSet.set(exitBit);
                    next.and(exitSet);
                }
                next.set(index.get(node));
                if (!next.equals(pdom.get(node))) {
                    pdom.put(node, next);
                    changed = true;
                }
            }
        }
        for (Node node : reachable) {
            BitSet bits = pdom.get(node);
            Node best = null;
            int bestSize = -1;
            for (int i = bits.nextSetBit(0); i >= 0; i = bits.nextSetBit(i + 1)) {
                if (i == exitBit) continue;
                Node candidate = reachable.get(i);
                if (candidate == node) continue;
                int size = pdom.get(candidate).cardinality();
                if (size > bestSize) {
                    bestSize = size;
                    best = candidate;
                }
            }
            node.immediatePostDominator = best;
        }
    }

    private static void detectMergePoints(List<Node> nodes) {
        for (Node node : nodes) {
            node.mergePoint = node.predecessorCount() >= 2;
        }
    }

    // ------------------------------------------------------------------- views

    /**
     * Converts the graph back into the analyzer's function model, so the
     * pseudocode renderer can format directly decoded instructions from another
     * screen without duplicating its block walker.
     */
    public NativeAnalyzer.Function asFunction(String name) {
        if (nodes.isEmpty()) {
            return new NativeAnalyzer.Function(0, 0,
                    name == null ? "sub_0" : name, name == null ? "sub_0" : name,
                    false, false);
        }
        long start = nodes.get(0).start;
        long end = nodes.get(nodes.size() - 1).end;
        NativeAnalyzer.Function function = new NativeAnalyzer.Function(start,
                Math.max(0, end - start), name, name, false, false);
        for (Node node : nodes) {
            NativeAnalyzer.BasicBlock block = new NativeAnalyzer.BasicBlock(node.start);
            block.instructions.addAll(node.instructions);
            block.end = node.end;
            function.blocks.add(block);
            function.instructionCount += node.instructions.size();
        }
        return function;
    }

    /** DOT text for external graph tooling. Escape-free label text only. */
    public String toDot(String title) {
        StringBuilder sb = new StringBuilder(1024 + nodes.size() * 64);
        sb.append("digraph \"").append(dotEscape(title == null ? "function" : title)).append("\" {\n");
        sb.append("  rankdir=TB;\n  node [shape=box, fontname=\"monospace\", fontsize=9];\n");
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            String first = node.instructions.isEmpty()
                    ? "" : shorten(node.instructions.get(0).text, 48);
            sb.append("  n").append(i).append(" [label=\"")
                    .append(dotEscape(node.label())).append("\\n")
                    .append(dotEscape(first)).append("\"];\n");
        }
        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);
            for (Edge edge : node.outgoing) {
                int target = nodes.indexOf(edge.to);
                if (target < 0) continue;
                String label = edge.kind == EdgeKind.TRUE ? "T"
                        : edge.kind == EdgeKind.FALSE ? "F" : "";
                sb.append("  n").append(i).append(" -> n").append(target)
                        .append(" [label=\"").append(label).append('"');
                if (edge.back) sb.append(", style=dashed, color=\"#C62828\"");
                else if (edge.kind == EdgeKind.FALLTHROUGH) sb.append(", color=\"#78909C\"");
                sb.append("];\n");
            }
        }
        sb.append("}\n");
        return sb.toString();
    }

    private static String dotEscape(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String shorten(String text, int max) {
        String clean = text == null ? "" : text.replace('\t', ' ').trim();
        return clean.length() <= max ? clean : clean.substring(0, max - 1) + "\u2026";
    }

    /** Addresses of all blocks in reading order; useful for tests and export. */
    public List<Long> blockStarts() {
        List<Long> out = new ArrayList<>(nodes.size());
        for (Node node : nodes) out.add(node.start);
        return out;
    }

    public String summary() {
        return String.format(Locale.US, "%d blocks, %d edges, %d loops",
                nodes.size(), edgeCount(), backEdgeCount);
    }
}
