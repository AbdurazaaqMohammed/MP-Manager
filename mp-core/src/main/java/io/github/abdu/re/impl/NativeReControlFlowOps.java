package io.github.abdu.re.impl;

// Control-flow JSON assembly, split out of DefaultNativeReFacade.controlFlow.

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdu.nativelib.ElfParser;
import io.github.abdu.re.api.CfgGraph;
import io.github.abdu.re.api.DartAotParser;
import io.github.abdu.re.api.DartFunctionInfo;
import io.github.abdu.re.api.DisasmInsn;
import io.github.abdu.re.disasm.NativeDisassembler;

final class NativeReControlFlowOps {

    private NativeReControlFlowOps() {
    }

    static JsonObject controlFlow(File file, ElfParser elf, String libLabel, int machine,
                                  boolean thumb, @Nullable String symbolArg,
                                  @Nullable String addrArg, long sizeHint,
                                  List<ElfParser.Symbol> all) throws IOException {
        long base;
        long size = sizeHint;
        String fnName = null;
        String source = "elf_symbol";

        if (addrArg != null && !addrArg.isEmpty()) {
            long raw = DefaultNativeReFacade.parseAddr(addrArg);
            base = machine == 0x28 && thumb ? (raw & ~1L) : raw;
            source = "address";
        } else if (symbolArg != null && !symbolArg.isEmpty()) {
            Long found = findSymbol(all, symbolArg);
            if (found != null) {
                base = machine == 0x28 && thumb ? (found & ~1L) : found;
                fnName = symbolArg;
            } else {
                base = -1L;
            }
        } else {
            throw new IllegalArgumentException("Provide symbol or address");
        }

        // Try Dart AOT metadata to recover exact function name and boundaries on stripped libapp.so.
        try (RandomAccessFile dRaf = new RandomAccessFile(file, "r");
             ElfParser dElf = new ElfParser(dRaf)) {
            DartAotParser.ParseResult dr = DartAotParser.parse(dRaf, dElf);
            if (dr.supported && dr.functions != null && !dr.functions.isEmpty()) {
                for (DartFunctionInfo df : dr.functions) {
                    boolean match = false;
                    if (base >= 0) {
                        match = (df.va == base) || (df.size > 0 && base >= df.va && base < df.va + df.size);
                    } else if (symbolArg != null && !symbolArg.isEmpty()) {
                        match = symbolArg.equals(df.displayName) || symbolArg.equals(df.rawName);
                    }
                    if (match) {
                        base = df.va;
                        if (size <= 0 && df.size > 0) size = df.size;
                        fnName = (df.displayName != null && !df.displayName.isEmpty()) ? df.displayName : df.rawName;
                        source = "dart_aot";
                        break;
                    }
                }
            }
        } catch (Exception ignored) {
        }

        if (base < 0) {
            throw new IllegalArgumentException("Symbol not found: " + symbolArg);
        }

        if (size <= 0) {
            size = 512;
            for (ElfParser.Symbol sym : all) {
                if (sym.value == base && sym.size > 0) {
                    size = sym.size;
                    if (fnName == null && sym.name != null && !sym.name.isEmpty()) fnName = sym.name;
                    break;
                }
            }
            long nearest = Long.MAX_VALUE;
            for (ElfParser.Symbol sym : all) {
                if (sym.value > base && sym.value - base < nearest) nearest = sym.value - base;
            }
            if (nearest != Long.MAX_VALUE) size = Math.min(size, nearest);
        }

        long offset = elf.addrToOffset(base);
        if (offset < 0) throw new IllegalArgumentException("Address not mapped: 0x" + Long.toHexString(base));
        byte[] code = elf.readBytes(offset, (int) Math.min(size, 512 * 1024));
        List<DisasmInsn> insns = NativeDisassembler.decode(machine, code, base, thumb, 5000);
        CfgGraph cfg = CfgGraph.fromInstructions(base, insns);

        Map<Long, String> byAddr = new LinkedHashMap<>();
        for (ElfParser.Symbol sym : all) {
            if (sym.value != 0 && !sym.name.isEmpty()) byAddr.putIfAbsent(sym.value, sym.name);
        }

        JsonArray blocksArr = new JsonArray();
        JsonArray edgesArr = new JsonArray();
        for (CfgGraph.Node node : cfg.nodes) {
            JsonObject bObj = new JsonObject();
            bObj.addProperty("startVirtualAddress", "0x" + Long.toHexString(node.start));
            bObj.addProperty("endVirtualAddress", "0x" + Long.toHexString(node.end));
            bObj.addProperty("size", Math.max(0L, node.end - node.start));
            bObj.addProperty("instructionCount", node.instructions.size());
            bObj.addProperty("reachable", node.reachable);
            bObj.addProperty("mergePoint", node.mergePoint);
            bObj.addProperty("loopHeader", node.loopHeader);
            bObj.addProperty("loopDepth", node.loopDepth);
            bObj.addProperty("hasCall", node.hasCall);
            bObj.addProperty("tailCall", node.tailCall);
            bObj.addProperty("indirectBranch", node.indirectBranch);
            bObj.addProperty("switchBranch", node.switchBranch);
            if (node.immediateDominator != null) {
                bObj.addProperty("immediateDominator", "0x" + Long.toHexString(node.immediateDominator.start));
            }
            if (node.immediatePostDominator != null) {
                bObj.addProperty("immediatePostDominator", "0x" + Long.toHexString(node.immediatePostDominator.start));
            }
            blocksArr.add(bObj);
            for (CfgGraph.Edge e : node.outgoing) {
                JsonObject eObj = new JsonObject();
                eObj.addProperty("fromVirtualAddress", "0x" + Long.toHexString(e.from.start));
                eObj.addProperty("toVirtualAddress", "0x" + Long.toHexString(e.to.start));
                eObj.addProperty("kind", e.kind.name().toLowerCase(Locale.ROOT));
                eObj.addProperty("back", e.back);
                edgesArr.add(eObj);
            }
        }

        JsonArray loopsArr = new JsonArray();
        for (CfgGraph.NaturalLoop lp : cfg.loops) {
            JsonObject lObj = new JsonObject();
            lObj.addProperty("id", lp.id);
            lObj.addProperty("header", "0x" + Long.toHexString(lp.header.start));
            lObj.addProperty("depth", lp.depth);
            lObj.addProperty("blockCount", lp.body.size());
            loopsArr.add(lObj);
        }

        JsonArray switchesArr = new JsonArray();
        for (CfgGraph.SwitchTable sw : cfg.switches) {
            JsonObject swObj = new JsonObject();
            swObj.addProperty("branchAddress", "0x" + Long.toHexString(sw.branchAddress));
            swObj.addProperty("tableBase", "0x" + Long.toHexString(sw.tableBase));
            swObj.addProperty("bound", sw.bound);
            swObj.addProperty("entrySize", sw.entrySize);
            swObj.addProperty("boundsChecked", sw.boundsChecked);
            JsonArray tgts = new JsonArray();
            for (Long t : sw.targets) tgts.add("0x" + Long.toHexString(t));
            swObj.add("targets", tgts);
            switchesArr.add(swObj);
        }

        JsonArray calls = new JsonArray();
        JsonArray branches = new JsonArray();
        for (DisasmInsn insn : insns) {
            String text = insn.text == null ? "" : insn.text.toLowerCase(Locale.ROOT);
            if (text.startsWith("bl ") || text.startsWith("bl\t") || text.startsWith("blx ")) {
                int sp = text.indexOf(' ') >= 0 ? text.indexOf(' ') : text.indexOf('\t');
                String target = sp >= 0 ? text.substring(sp + 1).trim() : "";
                JsonObject obj = new JsonObject();
                obj.addProperty("addr", "0x" + Long.toHexString(insn.address));
                obj.addProperty("target", target);
                try {
                    String name = byAddr.get(Long.parseLong(target.substring(2), 16));
                    if (name != null) obj.addProperty("target_symbol", name);
                } catch (Exception ignored) {
                }
                calls.add(obj);
            } else if (text.startsWith("b ") || text.startsWith("b\t") || text.startsWith("b.")
                    || text.startsWith("cbz") || text.startsWith("cbnz")
                    || text.startsWith("tbz") || text.startsWith("tbnz")) {
                JsonObject obj = new JsonObject();
                obj.addProperty("addr", "0x" + Long.toHexString(insn.address));
                obj.addProperty("insn", insn.text);
                branches.add(obj);
            }
        }

        JsonObject result = new JsonObject();
        result.addProperty("lib", libLabel);
        if (fnName != null) result.addProperty("symbol", fnName);
        result.addProperty("source", source);
        result.addProperty("start", "0x" + Long.toHexString(base));
        result.addProperty("end", "0x" + Long.toHexString(base + size));
        result.addProperty("size", size);
        result.addProperty("instructions", insns.size());
        result.addProperty("blockCount", cfg.nodes.size());
        result.addProperty("edgeCount", cfg.edgeCount());
        result.addProperty("loopCount", cfg.loops.size());
        result.addProperty("switchCount", cfg.switches.size());
        result.addProperty("truncated", cfg.truncated);
        result.add("blocks", blocksArr);
        result.add("edges", edgesArr);
        result.add("loops", loopsArr);
        result.add("switches", switchesArr);
        result.addProperty("calls", calls.size());
        result.addProperty("branches", branches.size());
        result.add("call_sites", calls);
        result.add("branch_sites", branches);
        return result;
    }

    private static Long findSymbol(List<ElfParser.Symbol> symbols, String name) {
        for (ElfParser.Symbol sym : symbols) {
            if (sym.name.equals(name)) return sym.value;
        }
        for (ElfParser.Symbol sym : symbols) {
            if (sym.name.endsWith(name)) return sym.value;
        }
        return null;
    }
}