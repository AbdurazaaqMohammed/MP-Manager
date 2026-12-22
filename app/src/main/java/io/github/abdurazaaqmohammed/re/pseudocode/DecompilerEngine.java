package io.github.abdurazaaqmohammed.re.pseudocode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.elf.JniEnvTable;

/**
 * Pure-Java static lifter producing structured pseudo-C (native ELF) or
 * Dart-like pseudocode (Dart AOT libapp.so) with ABI register annotations,
 * inline ObjectPool resolution, call-argument inference, prologue folding,
 * and basic structured if-blocks.
 */
public final class DecompilerEngine {
    private static final Pattern HEX_PATTERN = Pattern.compile("0x([0-9a-fA-F]+)");
    private static final Pattern IMM_PATTERN = Pattern.compile("#(-?(?:0x[0-9a-fA-F]+|\\d+))");
    private static final Pattern LSL_PATTERN = Pattern.compile("lsl\\s+#?(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern REG_PATTERN = Pattern.compile("^[xwWX]\\d+$");

    public static final class Request {
        public final String functionName;
        public final String rawName;
        public final String libraryUri;
        public final long va;
        public final long size;
        public final String arch;
        public final boolean isDart;
        public final List<DisasmInsn> instructions;
        public final Map<Long, String> symbolNames;
        public final Map<Long, String> stringLiterals;
        public final Map<Long, String> poolAnnotations;

        public Request(String functionName, String rawName, String libraryUri,
                       long va, long size, String arch, boolean isDart,
                       List<DisasmInsn> instructions,
                       Map<Long, String> symbolNames,
                       Map<Long, String> stringLiterals) {
            this(functionName, rawName, libraryUri, va, size, arch, isDart,
                    instructions, symbolNames, stringLiterals, Collections.emptyMap());
        }

        public Request(String functionName, String rawName, String libraryUri,
                       long va, long size, String arch, boolean isDart,
                       List<DisasmInsn> instructions,
                       Map<Long, String> symbolNames,
                       Map<Long, String> stringLiterals,
                       Map<Long, String> poolAnnotations) {
            this.functionName = functionName != null ? functionName : "";
            this.rawName = rawName != null ? rawName : "";
            this.libraryUri = libraryUri != null ? libraryUri : "";
            this.va = va;
            this.size = size;
            this.arch = arch != null ? arch : "AArch64";
            this.isDart = isDart;
            this.instructions = instructions != null ? instructions : Collections.emptyList();
            this.symbolNames = symbolNames != null ? symbolNames : Collections.emptyMap();
            this.stringLiterals = stringLiterals != null ? stringLiterals : Collections.emptyMap();
            this.poolAnnotations = poolAnnotations != null ? poolAnnotations : Collections.emptyMap();
        }
    }

    public static final class Result {
        public final String code;
        public final String language;
        public final int instructionCount;
        public final int blockCount;
        public final long elapsedMs;
        public final boolean fallback;

        public Result(String code, String language, int instructionCount,
                      int blockCount, long elapsedMs, boolean fallback) {
            this.code = code;
            this.language = language;
            this.instructionCount = instructionCount;
            this.blockCount = blockCount;
            this.elapsedMs = elapsedMs;
            this.fallback = fallback;
        }
    }

    private static final class Block {
        final long start;
        final List<DisasmInsn> insns = new ArrayList<>();
        boolean isLoopHeader;
        boolean folded;

        Block(long start) {
            this.start = start;
        }
    }

    private DecompilerEngine() {}

    public static Result decompile(Request req) {
        long t0 = System.currentTimeMillis();
        String lang = req.isDart ? "Dart" : "C";
        if (req.instructions.isEmpty()) {
            String msg = "// No instructions decoded for " + safeName(req.functionName, req.va) + ".\n"
                    + "// Function size: " + req.size + " B, arch: " + req.arch + "\n";
            return new Result(msg, lang, 0, 0, System.currentTimeMillis() - t0, true);
        }

        List<Block> blocks = buildBlocks(req.instructions);
        StringBuilder sb = new StringBuilder(Math.max(1024, req.instructions.size() * 48));

        if (req.isDart) {
            sb.append("// Dart AOT pseudocode (static ARM64 lifter)\n");
            if (!req.libraryUri.isEmpty()) {
                sb.append("// Library: ").append(req.libraryUri).append('\n');
            }
            sb.append("// ABI: PP=x27, THR=x26, DISPATCH=x21, HEAP_BASE=x28, NULL=x22, SP=x15\n");
        } else {
            sb.append("// Pseudo-C (static ").append(req.arch).append(" lifter)\n");
        }
        sb.append("// VA: 0x").append(hex(req.va))
                .append("  Size: ").append(req.size).append(" B")
                .append("  Instructions: ").append(req.instructions.size())
                .append("  Blocks: ").append(blocks.size()).append("\n\n");

        String dispName = safeName(req.functionName, req.va);
        if (req.isDart) {
            sb.append("dynamic ").append(dispName).append("() {\n");
        } else {
            sb.append("int64_t ").append(sanitizeCId(dispName)).append("() {\n");
        }

        Lifter lifter = new Lifter(req, blocks);
        Map<Long, Integer> blockIndex = new HashMap<>();
        for (int i = 0; i < blocks.size(); i++) blockIndex.put(blocks.get(i).start, i);

        // Emit structured body.
        List<String> lines = new ArrayList<>();
        for (int bi = 0; bi < blocks.size(); bi++) {
            Block b = blocks.get(bi);
            if (b.folded) continue;
            if (bi > 0 && !b.insns.isEmpty()) {
                // Only emit label if referenced and not folded as a structured if target.
                if (b.isLoopHeader || lifter.isReferenced(b.start)) {
                    lines.add("L_" + hex(b.start) + ":" + (b.isLoopHeader ? " // loop" : ""));
                }
            }
            lifter.beginBlock();
            for (int i = 0; i < b.insns.size(); i++) {
                DisasmInsn insn = b.insns.get(i);
                String lifted = lifter.lift(insn, b, i, blockIndex, blocks);
                if (lifted != null && !lifted.isEmpty()) {
                    for (String sub : lifted.split("\n")) {
                        lines.add("    " + sub);
                    }
                }
            }
        }

        // Peephole fold: temp-register swap (`x16 = x0; x0 = x1; x1 = x16;` -> `swap(x0, x1);`).
        List<String> folded = new ArrayList<>(lines.size());
        for (int i = 0; i < lines.size(); i++) {
            if (i + 2 < lines.size()) {
                String a = lines.get(i).trim();
                String b = lines.get(i + 1).trim();
                String c = lines.get(i + 2).trim();
                if (a.startsWith("x16 = ") && a.endsWith(";")
                        && c.endsWith(" = x16;")) {
                    String v1 = a.substring(6, a.length() - 1).trim();
                    String v2 = c.substring(0, c.length() - 7).trim();
                    if (b.equals(v1 + " = " + v2 + ";")) {
                        folded.add("    swap(" + v1 + ", " + v2 + ");");
                        i += 2;
                        continue;
                    }
                }
            }
            folded.add(lines.get(i));
        }
        lines = folded;

        // Peephole fold: `x0 = expr;` immediately followed by `return x0;` -> `return expr;`
        for (int i = 0; i < lines.size(); i++) {
            String cur = lines.get(i);
            if (i + 1 < lines.size()) {
                String next = lines.get(i + 1).trim();
                String ct = cur.trim();
                if (ct.startsWith("x0 = ") && ct.endsWith(";") && "return x0;".equals(next)) {
                    int commentIdx = ct.indexOf(" //");
                    String expr, comment;
                    if (commentIdx >= 0) {
                        expr = ct.substring(5, commentIdx).trim();
                        if (expr.endsWith(";")) expr = expr.substring(0, expr.length() - 1);
                        comment = ct.substring(commentIdx);
                    } else {
                        expr = ct.substring(5, ct.length() - 1).trim();
                        comment = "";
                    }
                    sb.append("    return ").append(expr).append(";").append(comment).append('\n');
                    i++;
                    continue;
                }
                // Fold identical `x0 = call();` followed by `return x0;` already handled above.
            }
            sb.append(cur).append('\n');
        }
        sb.append("}\n");

        return new Result(sb.toString(), lang, req.instructions.size(), blocks.size(),
                System.currentTimeMillis() - t0, false);
    }

    private static List<Block> buildBlocks(List<DisasmInsn> insns) {
        Set<Long> insnAddrs = new HashSet<>(insns.size() * 2);
        for (DisasmInsn insn : insns) insnAddrs.add(insn.address);

        TreeSet<Long> leaders = new TreeSet<>();
        leaders.add(insns.get(0).address);
        Set<Long> loopHeaders = new HashSet<>();

        for (int i = 0; i < insns.size(); i++) {
            DisasmInsn insn = insns.get(i);
            String m = mnemonic(insn.text);
            if (isBranch(m)) {
                long tgt = parseBranchTarget(insn.text);
                if (tgt > 0 && insnAddrs.contains(tgt)) {
                    leaders.add(tgt);
                    if (tgt <= insn.address) loopHeaders.add(tgt);
                }
                if (i + 1 < insns.size()) leaders.add(insns.get(i + 1).address);
            } else if ("ret".equals(m) || m.startsWith("ret.")) {
                if (i + 1 < insns.size()) leaders.add(insns.get(i + 1).address);
            }
        }

        List<Block> blocks = new ArrayList<>();
        Block cur = null;
        for (DisasmInsn insn : insns) {
            if (leaders.contains(insn.address) || cur == null) {
                cur = new Block(insn.address);
                cur.isLoopHeader = loopHeaders.contains(insn.address);
                blocks.add(cur);
            }
            cur.insns.add(insn);
        }
        return blocks;
    }

    private static final class Lifter {
        private final Request req;
        private final Set<Long> referencedLabels = new HashSet<>();
        private final Map<String, Long> regPage = new HashMap<>();
        private final Set<String> dirtyArgRegs = new HashSet<>();
        private String flagLeft;
        private String flagRight;
        private boolean flagIsTest;

        Lifter(Request req, List<Block> blocks) {
            this.req = req;
            for (Block b : blocks) {
                for (DisasmInsn insn : b.insns) {
                    String m = mnemonic(insn.text);
                    if (isBranch(m)) {
                        long t = parseBranchTarget(insn.text);
                        if (t > 0) referencedLabels.add(t);
                    }
                }
            }
        }

        boolean isReferenced(long addr) {
            return referencedLabels.contains(addr);
        }

        void beginBlock() {
            flagLeft = null;
            flagRight = null;
            flagIsTest = false;
        }

        String lift(DisasmInsn insn, Block block, int idxInBlock,
                    Map<Long, Integer> blockIndex, List<Block> blocks) {
            String text = insn.text != null ? insn.text.trim() : "";
            if (text.isEmpty()) return null;
            String m = mnemonic(text);
            String ops = operands(text);
            List<String> args = splitOperands(ops);

            if (!isCondBranch(m)) {
                if (!"cmp".equals(m) && !"cmn".equals(m) && !"tst".equals(m) && !"test".equals(m)) {
                    // Only clear flags on non-compare instructions.
                    if ("bl".equals(m) || "blr".equals(m) || "blx".equals(m)) {
                        flagLeft = null;
                        flagRight = null;
                        flagIsTest = false;
                    }
                }
            }

            // Skip standard prologue/epilogue and hints.
            if ("nop".equals(m) || "bti".equals(m) || "hint".equals(m)
                    || "paciasp".equals(m) || "autiasp".equals(m)) {
                return null;
            }
            if (isPrologueOrEpilogue(m, args)) {
                return null;
            }

            // Return.
            if ("ret".equals(m) || m.startsWith("ret.")) {
                return "return x0;";
            }

            // Calls with inferred argument list.
            if ("bl".equals(m) || "blx".equals(m) || "call".equals(m)) {
                long target = parseBranchTarget(ops);
                String argList = inferCallArgs();
                dirtyArgRegs.clear();
                if (target > 0) {
                    String name = req.symbolNames.get(target);
                    if (name == null || name.isEmpty()) name = "sub_" + hex(target);
                    return "x0 = " + (req.isDart ? name : sanitizeCId(name)) + "(" + argList + ");";
                }
                return "call(" + ops + ");";
            }
            if ("blr".equals(m)) {
                String target = args.isEmpty() ? ops : args.get(0);
                String argList = inferCallArgs();
                dirtyArgRegs.clear();
                return "x0 = " + regName(target) + "(" + argList + ");"
                        + (req.isDart ? " // indirect Dart call" : "");
            }

            // Unconditional branch.
            if ("b".equals(m) || "br".equals(m) || "jmp".equals(m)) {
                long target = parseBranchTarget(ops);
                if (target > 0) {
                    if (target < insn.address) {
                        return "continue; // -> L_" + hex(target) + " (loop)";
                    }
                    String sym = req.symbolNames.get(target);
                    if (sym != null && !sym.isEmpty() && target != insn.address) {
                        String argList = inferCallArgs();
                        dirtyArgRegs.clear();
                        return "return " + (req.isDart ? sym : sanitizeCId(sym)) + "(" + argList + "); // tail call";
                    }
                    return "goto L_" + hex(target) + ";";
                }
                return "goto *" + regName(args.isEmpty() ? ops : args.get(0)) + ";";
            }

            // Conditional branches — structure single-block cold/if-targets cleanly.
            if (isCondBranch(m) || "cbz".equals(m) || "cbnz".equals(m) || "tbz".equals(m) || "tbnz".equals(m)) {
                String cond = null;
                long target = -1;
                if ("cbz".equals(m) || "cbnz".equals(m)) {
                    if (args.size() >= 2) {
                        target = parseBranchTarget(args.get(1));
                        cond = regName(args.get(0)) + ("cbz".equals(m) ? " == 0" : " != 0");
                    }
                } else if ("tbz".equals(m) || "tbnz".equals(m)) {
                    if (args.size() >= 3) {
                        target = parseBranchTarget(args.get(2));
                        cond = "((" + regName(args.get(0)) + " >> " + cleanImm(args.get(1)) + ") & 1)"
                                + ("tbnz".equals(m) ? " != 0" : " == 0");
                    }
                } else {
                    target = parseBranchTarget(ops);
                    cond = buildCond(m);
                }
                if (cond != null && target > 0) {
                    // Check if target is a short single-block stub ending with a back-edge or return.
                    Integer tgtIdx = blockIndex.get(target);
                    if (tgtIdx != null && tgtIdx > 0 && tgtIdx < blocks.size()) {
                        Block tb = blocks.get(tgtIdx);
                        if (!tb.folded && tb.insns.size() <= 4 && idxInBlock == block.insns.size() - 1) {
                            DisasmInsn lastIn = tb.insns.get(tb.insns.size() - 1);
                            String lm = mnemonic(lastIn.text);
                            long backTgt = "b".equals(lm) ? parseBranchTarget(lastIn.text) : -1;
                            boolean endsReturn = "ret".equals(lm) || lm.startsWith("ret.");
                            boolean returnsToNext = (tgtIdx > 0 && backTgt == block.start + block.insns.size() * 4L)
                                    || (blockIndex.containsKey(backTgt) && blockIndex.get(backTgt) == blockIndex.get(block.start) + 1);
                            if (returnsToNext || endsReturn) {
                                tb.folded = true;
                                referencedLabels.remove(target);
                                StringBuilder ifSb = new StringBuilder();
                                ifSb.append("if (").append(cond).append(") {\n");
                                for (int ti = 0; ti < tb.insns.size(); ti++) {
                                    DisasmInsn tins = tb.insns.get(ti);
                                    if (returnsToNext && ti == tb.insns.size() - 1 && "b".equals(mnemonic(tins.text))) {
                                        continue;
                                    }
                                    String body = lift(tins, tb, ti, blockIndex, blocks);
                                    if (body != null && !body.isEmpty()) {
                                        ifSb.append("    ").append(body).append('\n');
                                    }
                                }
                                ifSb.append("}");
                                flagLeft = null;
                                flagRight = null;
                                return ifSb.toString();
                            }
                        }
                    }
                    flagLeft = null;
                    flagRight = null;
                    return "if (" + cond + ") goto L_" + hex(target) + ";";
                }
            }

            // Comparisons (silent — consumed by next conditional branch).
            if ("cmp".equals(m) || "cmn".equals(m)) {
                if (args.size() >= 2) {
                    flagLeft = regName(args.get(0));
                    flagRight = regName(args.get(1));
                    flagIsTest = false;
                    return null;
                }
            }
            if ("tst".equals(m) || "test".equals(m)) {
                if (args.size() >= 2) {
                    flagLeft = regName(args.get(0));
                    flagRight = regName(args.get(1));
                    flagIsTest = true;
                    return null;
                }
            }

            // ADRP / ADR page tracking.
            if ("adrp".equals(m) && args.size() >= 2) {
                long page = parseBranchTarget(args.get(1));
                if (page > 0) {
                    regPage.put(args.get(0).toLowerCase(Locale.US), page);
                    return regName(args.get(0)) + " = 0x" + hex(page) + ";";
                }
            }
            if ("adr".equals(m) && args.size() >= 2) {
                long tgt = parseBranchTarget(args.get(1));
                if (tgt > 0) {
                    return formatAddrAssign(regName(args.get(0)), tgt);
                }
            }

            // Loads & stores.
            if (m.startsWith("ldr") || m.equals("ldur") || m.equals("ldurb") || m.equals("ldurh")) {
                return liftLoad(m, args);
            }
            if (m.startsWith("str") || m.equals("stur") || m.equals("sturb") || m.equals("sturh")) {
                return liftStore(m, args);
            }
            if ("ldp".equals(m) && args.size() >= 3) {
                String base = formatMem(args.get(2));
                markArgDirty(args.get(0));
                markArgDirty(args.get(1));
                return regName(args.get(0)) + " = " + base + "; " + regName(args.get(1)) + " = " + base + " + 8;";
            }
            if ("stp".equals(m) && args.size() >= 3) {
                String base = formatMem(args.get(2));
                return "*" + base + " = " + regName(args.get(0)) + ";";
            }

            // Moves.
            if (("mov".equals(m) || "movz".equals(m) || "movs".equals(m)) && args.size() >= 2) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " = " + regName(args.get(1)) + ";";
            }
            if ("movk".equals(m) && args.size() >= 2) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " |= " + cleanImm(args.get(1)) + ";";
            }
            if (("movn".equals(m) || "mvn".equals(m) || "mvns".equals(m)) && args.size() >= 2) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " = ~" + regName(args.get(1)) + ";";
            }

            // Arithmetic / Bitwise (handles shifted operand like `add x4, x4, x28, lsl #32`).
            String binOp = binaryOp(m);
            if (binOp != null && args.size() >= 3) {
                String dst = regName(args.get(0));
                String src1 = args.get(1);
                String src2 = args.get(2);
                String shiftStr = (args.size() >= 4) ? args.get(3) : null;
                markArgDirty(args.get(0));

                if ("add".equals(m)) {
                    Long page = regPage.get(src1.toLowerCase(Locale.US));
                    Long off = parseImm(src2);
                    if (page != null && off != null) {
                        regPage.remove(src1.toLowerCase(Locale.US));
                        return formatAddrAssign(dst, page + off);
                    }
                    // Dart compressed pointer: `add x4, x4, x28, lsl #32`
                    if (req.isDart && "x28".equalsIgnoreCase(src2) && shiftStr != null
                            && shiftStr.toLowerCase(Locale.US).contains("32")) {
                        return dst + " = decompress(" + regName(src1) + ");";
                    }
                }
                String rhs2 = regName(src2);
                if (shiftStr != null) {
                    Matcher sm = LSL_PATTERN.matcher(shiftStr);
                    if (sm.find()) {
                        rhs2 = "(" + rhs2 + " << " + sm.group(1) + ")";
                    }
                }
                return dst + " = " + regName(src1) + " " + binOp + " " + rhs2 + ";";
            }
            if (binOp != null && args.size() == 2) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " " + binOp + "= " + regName(args.get(1)) + ";";
            }

            if ("ubfx".equals(m) && args.size() >= 4) {
                Long lsb = parseImm(args.get(2));
                Long width = parseImm(args.get(3));
                if (lsb != null && width != null && width > 0 && width <= 32) {
                    long mask = (width == 32) ? 0xFFFFFFFFL : ((1L << width) - 1L);
                    String note = (req.isDart && lsb == 12 && width == 20) ? " // class_id" : "";
                    markArgDirty(args.get(0));
                    return regName(args.get(0)) + " = (" + regName(args.get(1))
                            + " >> " + lsb + ") & 0x" + Long.toHexString(mask).toUpperCase(Locale.US)
                            + ";" + note;
                }
            }
            if (("neg".equals(m) || "negs".equals(m)) && args.size() >= 2) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " = -" + regName(args.get(1)) + ";";
            }
            if ("cset".equals(m) && args.size() >= 2) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " = (" + condFromCode(args.get(1)) + ") ? 1 : 0;";
            }
            if ("csel".equals(m) && args.size() >= 4) {
                markArgDirty(args.get(0));
                return regName(args.get(0)) + " = (" + condFromCode(args.get(3)) + ") ? "
                        + regName(args.get(1)) + " : " + regName(args.get(2)) + ";";
            }

            return "// " + text;
        }

        private boolean isPrologueOrEpilogue(String m, List<String> args) {
            if (args.size() < 2) return false;
            String joined = String.join(",", args).toLowerCase(Locale.US);
            // Dart frame setup/teardown: stp x29, x30, [x15, -0x10]! / ldp x29, x30, [x15], 0x10
            if (("stp".equals(m) || "ldp".equals(m))
                    && (joined.contains("x29,x30,[x15") || joined.contains("x29,x30,[sp"))) {
                return true;
            }
            // mov x29, x15 / mov x15, x29 / mov x29, sp / mov sp, x29
            if ("mov".equals(m) && (joined.equals("x29,x15") || joined.equals("x15,x29")
                    || joined.equals("x29,sp") || joined.equals("sp,x29"))) {
                return true;
            }
            // Frame stack reservation: sub x15, x15, #imm / sub sp, sp, #imm
            if ("sub".equals(m) && args.size() == 3
                    && ((args.get(0).equalsIgnoreCase("x15") && args.get(1).equalsIgnoreCase("x15"))
                    || (args.get(0).equalsIgnoreCase("sp") && args.get(1).equalsIgnoreCase("sp")))) {
                return true;
            }
            return false;
        }

        private String liftLoad(String m, List<String> args) {
            if (args.size() < 2) return "// " + m;
            String dstRaw = args.get(0);
            String dst = regName(dstRaw);
            String mem = args.get(1);
            markArgDirty(dstRaw);

            // Handle 3-operand split mem? (should already be inside brackets).
            if (mem.startsWith("[") && mem.endsWith("]")) {
                String inner = mem.substring(1, mem.length() - 1).trim();
                List<String> parts = splitOperands(inner);
                String base = parts.get(0);
                // Dart ObjectPool load: ldr dst, [x27, #offset]
                if (req.isDart && base.equalsIgnoreCase("x27") && parts.size() == 2) {
                    Long off = parseImm(parts.get(1));
                    if (off != null) {
                        String note = req.poolAnnotations.get(off);
                        String suffix = (note != null && !note.isEmpty()) ? (" // " + note) : " // ObjectPool";
                        return dst + " = PP[0x" + hex(off) + "];" + suffix;
                    }
                }
                // Dart Thread load: ldr dst, [x26, #offset]
                if (req.isDart && base.equalsIgnoreCase("x26") && parts.size() == 2) {
                    Long off = parseImm(parts.get(1));
                    if (off != null) {
                        String field = (off == 0x48L) ? "stack_limit" : ("field_0x" + hex(off));
                        return dst + " = THR." + field + ";";
                    }
                }
                // Dart Dispatch table load: ldr x30, [x21, x30, lsl #3]
                if (req.isDart && base.equalsIgnoreCase("x21") && parts.size() >= 2) {
                    if (REG_PATTERN.matcher(parts.get(1)).matches()) {
                        return dst + " = DISPATCH_TABLE[" + regName(parts.get(1)) + "];";
                    }
                    Long off = parseImm(parts.get(1));
                    if (off != null) {
                        return dst + " = DISPATCH_TABLE[0x" + hex(off) + "];";
                    }
                }
            }

            // Fuse adrp + ldr for resolved address.
            String baseReg = extractBaseReg(mem);
            if (baseReg != null) {
                Long page = regPage.get(baseReg.toLowerCase(Locale.US));
                Long off = parseImm(mem);
                if (page != null && off != null) {
                    long full = page + off;
                    String str = req.stringLiterals.get(full);
                    if (str != null) return dst + " = \"" + escape(str) + "\";";
                    String sym = req.symbolNames.get(full);
                    if (sym != null && !sym.isEmpty()) return dst + " = " + sym + ";";
                    return dst + " = *(" + loadType(m, dstRaw) + " *)0x" + hex(full) + ";";
                }
            }

            if (!req.isDart && (mem.contains("x0") || mem.contains("X0"))) {
                Long off = parseImm(mem);
                String jni = (off != null) ? JniEnvTable.lookup64(off) : null;
                if (jni != null) {
                    return dst + " = JNIEnv->" + jni + ";";
                }
            }
            return dst + " = *(" + loadType(m, dstRaw) + " *)" + formatMem(mem) + ";";
        }

        private String liftStore(String m, List<String> args) {
            if (args.size() < 2) return "// " + m;
            String srcRaw = args.get(0);
            String src = regName(srcRaw);
            String mem = args.get(1);
            if (req.isDart && mem.contains("x26") || (req.isDart && mem.contains("X26"))) {
                Long off = parseImm(mem);
                if (off != null) {
                    return "THR.field_0x" + hex(off) + " = " + src + ";";
                }
            }
            return "*(" + loadType(m.replace("str", "ldr").replace("stur", "ldur"), srcRaw) + " *)"
                    + formatMem(mem) + " = " + src + ";";
        }

        private String formatAddrAssign(String dst, long addr) {
            String str = req.stringLiterals.get(addr);
            if (str != null) return dst + " = \"" + escape(str) + "\";";
            String sym = req.symbolNames.get(addr);
            if (sym != null && !sym.isEmpty()) return dst + " = &" + sym + ";";
            return dst + " = (void *)0x" + hex(addr) + ";";
        }

        private void markArgDirty(String reg) {
            String r = reg.trim().toLowerCase(Locale.US);
            if (r.startsWith("w")) r = "x" + r.substring(1);
            if (r.length() == 2 && r.charAt(0) == 'x' && r.charAt(1) >= '0' && r.charAt(1) <= '7') {
                dirtyArgRegs.add(r);
            }
        }

        private String inferCallArgs() {
            if (dirtyArgRegs.isEmpty()) return "";
            int maxArg = -1;
            for (String r : dirtyArgRegs) {
                maxArg = Math.max(maxArg, r.charAt(1) - '0');
            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i <= Math.min(maxArg, 5); i++) {
                if (i > 0) sb.append(", ");
                sb.append('x').append(i);
            }
            return sb.toString();
        }

        private String regName(String raw) {
            String s = raw.trim();
            if (s.startsWith("#")) return cleanImm(s);
            if ("xzr".equalsIgnoreCase(s) || "wzr".equalsIgnoreCase(s)) return "0";
            String low = s.toLowerCase(Locale.US);
            if (req.isDart) {
                if ("x27".equals(low)) return "PP";
                if ("x26".equals(low)) return "THR";
                if ("x21".equals(low)) return "DISPATCH_TABLE";
                if ("x28".equals(low)) return "HEAP_BASE";
                if ("x22".equals(low)) return "null";
                if ("x15".equals(low)) return "SP";
            }
            if (REG_PATTERN.matcher(s).matches()) return low;
            return s;
        }

        private String buildCond(String m) {
            String code = m.startsWith("b.") ? m.substring(2) : m;
            return condFromCode(code);
        }

        private String condFromCode(String code) {
            if (flagLeft == null || flagRight == null) return "cond_" + code;
            String l = flagLeft, r = flagRight;
            if (flagIsTest) {
                if ("eq".equalsIgnoreCase(code)) return "(" + l + " & " + r + ") == 0";
                if ("ne".equalsIgnoreCase(code)) return "(" + l + " & " + r + ") != 0";
                return "(" + l + " & " + r + ") /* " + code + " */";
            }
            switch (code.toLowerCase(Locale.US)) {
                case "eq": return l + " == " + r;
                case "ne": return l + " != " + r;
                case "lt": return l + " < " + r;
                case "le": return l + " <= " + r;
                case "gt": return l + " > " + r;
                case "ge": return l + " >= " + r;
                case "lo": case "cc": return "(uint)" + l + " < (uint)" + r;
                case "ls": return "(uint)" + l + " <= (uint)" + r;
                case "hi": return "(uint)" + l + " > (uint)" + r;
                case "hs": case "cs": return "(uint)" + l + " >= (uint)" + r;
                default: return l + " " + code + " " + r;
            }
        }
    }

    private static String loadType(String m, String reg) {
        if (m.contains("ldrb") || m.contains("ldurb") || m.contains("ldrsb")) return "uint8_t";
        if (m.contains("ldrh") || m.contains("ldurh") || m.contains("ldrsh")) return "uint16_t";
        if (m.contains("ldrsw")) return "int32_t";
        if (reg != null && (reg.startsWith("w") || reg.startsWith("W"))) return "uint32_t";
        return "uint64_t";
    }

    private static String binaryOp(String m) {
        switch (m) {
            case "add": case "adds": return "+";
            case "sub": case "subs": return "-";
            case "mul": return "*";
            case "udiv": case "sdiv": return "/";
            case "and": case "ands": return "&";
            case "orr": return "|";
            case "eor": return "^";
            case "lsl": return "<<";
            case "lsr": case "asr": return ">>";
            default: return null;
        }
    }

    private static boolean isBranch(String m) {
        return "b".equals(m) || "br".equals(m) || "jmp".equals(m)
                || "cbz".equals(m) || "cbnz".equals(m)
                || "tbz".equals(m) || "tbnz".equals(m)
                || isCondBranch(m);
    }

    private static boolean isCondBranch(String m) {
        return m.startsWith("b.");
    }

    private static String mnemonic(String text) {
        int sp = text.indexOf(' ');
        int tab = text.indexOf('\t');
        int end = text.length();
        if (sp >= 0 && sp < end) end = sp;
        if (tab >= 0 && tab < end) end = tab;
        return text.substring(0, end).toLowerCase(Locale.US);
    }

    private static String operands(String text) {
        int sp = text.indexOf(' ');
        int tab = text.indexOf('\t');
        int start = -1;
        if (sp >= 0 && (tab < 0 || sp < tab)) start = sp;
        else if (tab >= 0) start = tab;
        return start < 0 ? "" : text.substring(start + 1).trim();
    }

    private static List<String> splitOperands(String ops) {
        if (ops.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        for (int i = 0; i < ops.length(); i++) {
            char c = ops.charAt(i);
            if (c == '[') depth++;
            else if (c == ']' && depth > 0) depth--;
            else if (c == ',' && depth == 0) {
                out.add(ops.substring(start, i).trim());
                start = i + 1;
            }
        }
        out.add(ops.substring(start).trim());
        return out;
    }

    private static long parseBranchTarget(String text) {
        Matcher m = HEX_PATTERN.matcher(text);
        if (m.find()) {
            try { return Long.parseUnsignedLong(m.group(1), 16); }
            catch (NumberFormatException ignored) { return -1L; }
        }
        return -1L;
    }

    private static Long parseImm(String text) {
        Matcher m = IMM_PATTERN.matcher(text);
        if (m.find()) {
            String v = m.group(1);
            try {
                if (v.startsWith("0x") || v.startsWith("0X")) return Long.parseUnsignedLong(v.substring(2), 16);
                if (v.startsWith("-0x") || v.startsWith("-0X")) return -Long.parseUnsignedLong(v.substring(3), 16);
                return Long.parseLong(v);
            } catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    private static String extractBaseReg(String mem) {
        int l = mem.indexOf('[');
        if (l < 0) return null;
        int end = mem.indexOf(',', l + 1);
        if (end < 0) end = mem.indexOf(']', l + 1);
        if (end < 0) return null;
        return mem.substring(l + 1, end).trim();
    }

    private static String formatMem(String mem) {
        String s = mem.trim();
        if (s.startsWith("[") && s.endsWith("]")) {
            String inner = s.substring(1, s.length() - 1).trim();
            List<String> parts = splitOperands(inner);
            String base = parts.get(0).toLowerCase(Locale.US);
            if (parts.size() >= 2) {
                String off = cleanImm(parts.get(1));
                if (off.startsWith("-")) return "(" + base + " - " + off.substring(1) + ")";
                return "(" + base + " + " + off.toLowerCase(Locale.US) + ")";
            }
            return base;
        }
        return s.toLowerCase(Locale.US);
    }

    private static String cleanImm(String s) {
        return s.startsWith("#") ? s.substring(1) : s;
    }

    private static String safeName(String name, long va) {
        if (name != null && !name.trim().isEmpty()) return name.trim();
        return "sub_" + hex(va);
    }

    private static String sanitizeCId(String name) {
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_') sb.append(c);
            else sb.append('_');
        }
        return sb.length() == 0 ? "func" : sb.toString();
    }

    private static String hex(long v) {
        return Long.toHexString(v).toUpperCase(Locale.US);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }
}
