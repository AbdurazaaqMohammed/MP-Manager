package io.github.abdurazaaqmohammed.feature.re.cfg;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import io.github.abdurazaaqmohammed.feature.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.feature.re.disasm.NativeAnalyzer;

/**
 * Control-flow graph built from decoded instructions.
 *
 * <p>Edges are derived from direct branch operands only. Indirect calls,
 * indirect jumps and returns terminate a path without inventing a target.
 * Back edges are detected with a depth-first traversal so a loop closes at its
 * true header rather than at any lower address.
 */
public final class CfgGraph {

    /** Hard bound on rendered blocks; larger functions show the analysed prefix. */
    public static final int MAX_BLOCKS = 800;
    private static final int MAX_LAYERS = 400;

    public enum EdgeKind {
        FALLTHROUGH, TRUE, FALSE, UNCONDITIONAL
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

    public static final class Node {
        public final long start;
        public long end;
        public final List<DisasmInsn> instructions = new ArrayList<>();
        public final List<Edge> outgoing = new ArrayList<>();
        public int layer;
        public int orderInLayer;
        public boolean reachable;

        Node(long start) {
            this.start = start;
            this.end = start;
        }

        public String label() {
            return "L_" + Long.toHexString(start);
        }
    }

    public final List<Node> nodes = new ArrayList<>();
    public final Map<Long, Node> byStart = new LinkedHashMap<>();
    public final Node entry;
    public final int backEdgeCount;
    public final int exitEdgeCount;
    public final boolean truncated;

    private CfgGraph(List<Node> built, Node entry, int backEdges, int exitEdges, boolean truncated) {
        this.nodes.addAll(built);
        for (Node node : built) byStart.put(node.start, node);
        this.entry = entry;
        this.backEdgeCount = backEdges;
        this.exitEdgeCount = exitEdges;
        this.truncated = truncated;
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
        return new CfgGraph(Collections.<Node>emptyList(), null, 0, 0, false);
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
            DisasmInsn last = node.instructions.get(node.instructions.size() - 1);
            String mnemonic = NativeAnalyzer.mnemonic(last.text);
            if (mnemonic == null) continue;
            long target = NativeAnalyzer.branchTarget(last.text);
            boolean targetInside = target > 0 && byStart.containsKey(target);
            if (isReturn(mnemonic)) continue;
            if (isUnconditional(mnemonic)) {
                if (targetInside) {
                    edge(node, byStart.get(target), EdgeKind.UNCONDITIONAL);
                } else {
                    exitEdges++;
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
        int backEdges = markBackEdges(entry, nodes);
        assignLayers(entry, nodes);
        return new CfgGraph(nodes, entry, backEdges, exitEdges, truncated);
    }

    private static void edge(Node from, Node to, EdgeKind kind) {
        if (from == null || to == null || from == to && kind == EdgeKind.FALLTHROUGH) return;
        from.outgoing.add(new Edge(from, to, kind));
    }

    private static boolean isReturn(String mnemonic) {
        return mnemonic.startsWith("ret") || "bx".equals(mnemonic) || "br".equals(mnemonic)
                || "hlt".equals(mnemonic) || "ud2".equals(mnemonic) || "trap".equals(mnemonic);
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

    /** DFS back-edge marking. Returns the number of edges that close a loop. */
    private static int markBackEdges(Node entry, List<Node> nodes) {
        Map<Node, Integer> state = new HashMap<>();
        int[] count = {0};
        if (entry != null) markBackEdges(entry, state, count, 0);
        for (Node node : nodes) {
            if (state.get(node) == null) markBackEdges(node, state, count, 0);
        }
        return count[0];
    }

    private static void markBackEdges(Node node, Map<Node, Integer> state, int[] count, int depth) {
        if (depth > MAX_BLOCKS) return;
        state.put(node, 1);
        for (Edge edge : node.outgoing) {
            Integer targetState = state.get(edge.to);
            if (targetState != null && targetState == 1) {
                edge.back = true;
                count[0]++;
            } else if (targetState == null) {
                markBackEdges(edge.to, state, count, depth + 1);
            }
        }
        state.put(node, 2);
    }

    private static void assignLayers(Node entry, List<Node> nodes) {
        for (Node node : nodes) {
            node.layer = 0;
            node.reachable = false;
        }
        ArrayDeque<Node> queue = new ArrayDeque<>();
        if (entry != null) {
            entry.layer = 0;
            entry.reachable = true;
            queue.add(entry);
        }
        while (!queue.isEmpty()) {
            Node node = queue.poll();
            for (Edge edge : node.outgoing) {
                if (edge.back) continue;
                Node target = edge.to;
                int next = Math.min(MAX_LAYERS - 1, node.layer + 1);
                if (!target.reachable) {
                    target.reachable = true;
                    target.layer = next;
                    queue.add(target);
                } else if (next > target.layer) {
                    target.layer = next;
                }
            }
        }
        // Unreachable islands keep layer 0; the view labels them as unreachable.
        Map<Integer, Integer> nextOrder = new HashMap<>();
        for (Node node : nodes) {
            Integer order = nextOrder.get(node.layer);
            if (order == null) order = 0;
            node.orderInLayer = order;
            nextOrder.put(node.layer, order + 1);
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
