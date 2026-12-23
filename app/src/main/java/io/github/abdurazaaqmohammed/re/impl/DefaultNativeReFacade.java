package io.github.abdurazaaqmohammed.re.impl;

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.apk.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.NativeReFacade;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Function;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Instruction;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDisassembler;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.decoder.ArmDisasmDecoder;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.dart.DartAotParser;
import io.github.abdurazaaqmohammed.re.dart.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.dart.DartObjectPool;
import io.github.abdurazaaqmohammed.re.disasm.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeDisassembler;
import io.github.abdurazaaqmohammed.re.pseudocode.DecompilerEngine;
import io.github.abdurazaaqmohammed.re.strings.MultiEncodingStringScanner;
import java.nio.channels.FileChannel;

/**
 * In-module implementation of {@link NativeReFacade}. Lives inside
 * {@code re.impl} so callers outside the {@code re/} domain depend only on
 * {@code re.api.*}.
 */
public final class DefaultNativeReFacade implements NativeReFacade {

    @Override
    public void addInspectAnalysis(File file, ElfParser elf, JsonObject result) {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            result.addProperty("is_dart", dartRes.isDartSnapshot);
            if (dartRes.isDartSnapshot) {
                result.addProperty("dart_supported", dartRes.supported);
                if (!dartRes.dartVersion.isEmpty()) result.addProperty("dart_version", dartRes.dartVersion);
                if (!dartRes.snapshotHash.isEmpty()) result.addProperty("snapshot_hash", dartRes.snapshotHash);
                if (!dartRes.errorMessage.isEmpty()) result.addProperty("dart_error", dartRes.errorMessage);
                if (dartRes.supported) {
                    int named = 0, unnamed = 0, anonClosures = 0;
                    for (DartFunctionInfo f : dartRes.functions) {
                        if (f.isAnonymous) unnamed++;
                        else named++;
                        if (f.isAnonymousClosure) anonClosures++;
                    }
                    JsonObject counts = new JsonObject();
                    counts.addProperty("all", dartRes.functions.size());
                    counts.addProperty("named", named);
                    counts.addProperty("unnamed", unnamed);
                    counts.addProperty("anonymous_closures", anonClosures);
                    result.add("dart_counts", counts);
                }
            } else {
                List<Arm64Function> fns = ArmFunctionDiscovery.discover(raf, elf);
                int plt = 0, sym = 0;
                for (Arm64Function f : fns) {
                    if (f.isPltStub) plt++;
                    else if (f.hasSymbol) sym++;
                }
                JsonObject counts = new JsonObject();
                counts.addProperty("all", fns.size());
                counts.addProperty("without_plt", fns.size() - plt);
                counts.addProperty("with_symbols", sym);
                counts.addProperty("without_symbols", fns.size() - plt - sym);
                counts.addProperty("plt_stubs", plt);
                result.add("native_function_counts", counts);
            }
        } catch (Exception ignored) {
            // Keep base ELF inspection result if optional discovery fails.
        }
    }

    @Override
    public JsonArray disassemble(int machine, byte[] code, long startAddr,
                                 boolean thumb, int count, Map<Long, String> byAddr) {
        List<DisasmInsn> insns = NativeDisassembler.decode(machine, code, startAddr,
                thumb, count);
        JsonArray list = new JsonArray();
        for (DisasmInsn insn : insns) {
            JsonObject obj = new JsonObject();
            obj.addProperty("addr", "0x" + Long.toHexString(insn.address));
            obj.addProperty("size", insn.size);
            String text = insn.text;
            String comment = byAddr.containsKey(insn.address) ? byAddr.get(insn.address) : null;
            if (text.startsWith("bl\t") || text.startsWith("b\t") || text.startsWith("b.w")) {
                String target = text.substring(text.indexOf('\t') + 1).trim();
                try {
                    String targetName = byAddr.get(Long.parseLong(target.substring(2), 16));
                    if (targetName != null) text += "  ; " + targetName;
                } catch (Exception ignored) {
                }
            }
            if (comment != null) text += "  ; " + comment;
            obj.addProperty("text", text);
            list.add(obj);
        }
        return list;
    }

    @Override
    public JsonObject controlFlow(File file, ElfParser elf, String libLabel, int machine,
                                  boolean thumb, @Nullable String symbolArg,
                                  @Nullable String addrArg, long sizeHint,
                                  List<ElfParser.Symbol> all) throws IOException {
        long base;
        long size = sizeHint;
        String fnName = null;
        String source = "elf_symbol";

        if (addrArg != null && !addrArg.isEmpty()) {
            long raw = parseAddr(addrArg);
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

    @Override
    public JsonObject listFunctions(File file, ElfParser elf, String libLabel,
                                    String filter, String qLower, int offset, int max)
            throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            JsonObject result = new JsonObject();
            result.addProperty("lib", libLabel);
            if (dartRes.isDartSnapshot && dartRes.supported) {
                return buildDartListResponse(result, dartRes, filter, qLower, offset, max);
            }
            List<Arm64Function> discovered = ArmFunctionDiscovery.discover(raf, elf);
            int cAll = discovered.size(), cPlt = 0, cSym = 0;
            for (Arm64Function f : discovered) {
                if (f.isPltStub) cPlt++;
                else if (f.hasSymbol) cSym++;
            }
            JsonObject counts = new JsonObject();
            counts.addProperty("all", cAll);
            counts.addProperty("without_plt", cAll - cPlt);
            counts.addProperty("with_symbols", cSym);
            counts.addProperty("without_symbols", cAll - cPlt - cSym);
            counts.addProperty("plt_stubs", cPlt);

            JsonArray items = new JsonArray();
            int matched = 0;
            for (Arm64Function f : discovered) {
                if ("without_plt".equals(filter) && f.isPltStub) continue;
                if ("with_symbols".equals(filter) && (!f.hasSymbol || f.isPltStub)) continue;
                if ("without_symbols".equals(filter) && (f.hasSymbol || f.isPltStub)) continue;
                if ("plt_stubs".equals(filter) && !f.isPltStub) continue;
                String name = f.name != null ? f.name : "";
                String hexVa = Long.toHexString(f.vaddr);
                if (!qLower.isEmpty() && !name.toLowerCase(Locale.US).contains(qLower)
                        && !hexVa.toLowerCase(Locale.US).contains(qLower)) {
                    continue;
                }
                if (matched >= offset && items.size() < max) {
                    JsonObject obj = new JsonObject();
                    obj.addProperty("name", name);
                    if (f.demangledName != null && !f.demangledName.isEmpty() && !f.demangledName.equals(name)) {
                        obj.addProperty("demangled_name", f.demangledName);
                    }
                    obj.addProperty("va", "0x" + hexVa);
                    obj.addProperty("size", f.size);
                    obj.addProperty("has_symbol", f.hasSymbol);
                    obj.addProperty("is_plt_stub", f.isPltStub);
                    obj.addProperty("is_arm32", f.isArm32);
                    items.add(obj);
                }
                matched++;
            }
            result.addProperty("is_dart", false);
            result.addProperty("filter", filter);
            result.add("counts", counts);
            result.addProperty("total_matching", matched);
            result.addProperty("offset", offset);
            result.addProperty("returned", items.size());
            result.add("items", items);
            return result;
        }
    }

    @Override
    public JsonObject searchDart(File file, ElfParser elf, String libLabel,
                                 String category, String qLower, int offset, int max)
            throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            JsonObject result = new JsonObject();
            result.addProperty("lib", libLabel);
            if (!dartRes.isDartSnapshot) {
                result.addProperty("is_dart", false);
                result.addProperty("supported", false);
                result.addProperty("error", "Not a Dart AOT snapshot");
                return result;
            }
            if (!dartRes.supported) {
                result.addProperty("is_dart", true);
                result.addProperty("supported", false);
                result.addProperty("snapshot_hash", dartRes.snapshotHash);
                result.addProperty("error", dartRes.errorMessage);
                return result;
            }
            return buildDartListResponse(result, dartRes, category, qLower, offset, max);
        }
    }

    @Override
    public JsonObject decompile(File file, ElfParser elf, String libLabel,
                                @Nullable String symbolArg, @Nullable String addrArg,
                                long sizeOverride) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            boolean isArm64 = elf.machine == 0xB7;
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            boolean isDart = dartRes.isDartSnapshot && dartRes.supported;
            Map<Long, String> symMap = new HashMap<>();
            long targetVa = -1L;
            long targetSize = 0L;
            String targetName = "";
            String targetRaw = "";
            String targetLib = "";

            if (isDart) {
                for (DartFunctionInfo f : dartRes.functions) {
                    if (f.displayName != null && !f.displayName.isEmpty()) {
                        symMap.put(f.va, f.displayName);
                    }
                }
                long wantVa = (addrArg != null && !addrArg.isEmpty()) ? parseAddr(addrArg) : -1L;
                for (DartFunctionInfo f : dartRes.functions) {
                    boolean hit = (wantVa > 0 && f.va == wantVa)
                            || (symbolArg != null && !symbolArg.isEmpty() && symbolArg.equals(f.displayName));
                    if (hit) {
                        targetVa = f.va;
                        targetSize = f.size;
                        targetName = f.displayName;
                        targetRaw = f.rawName != null ? f.rawName : "";
                        targetLib = f.libraryUri != null ? f.libraryUri : "";
                        break;
                    }
                }
            } else {
                List<Arm64Function> fns = ArmFunctionDiscovery.discover(raf, elf);
                for (Arm64Function f : fns) {
                    if (f.name != null && !f.name.isEmpty()) symMap.put(f.vaddr, f.name);
                }
                long wantVa = (addrArg != null && !addrArg.isEmpty()) ? parseAddr(addrArg) : -1L;
                for (Arm64Function f : fns) {
                    boolean hit = (wantVa > 0 && f.vaddr == wantVa)
                            || (symbolArg != null && !symbolArg.isEmpty() && symbolArg.equals(f.name));
                    if (hit) {
                        targetVa = f.vaddr;
                        targetSize = f.size;
                        targetName = f.name != null ? f.name : "";
                        targetRaw = targetName;
                        break;
                    }
                }
            }

            if (targetVa < 0 && addrArg != null && !addrArg.isEmpty()) {
                targetVa = parseAddr(addrArg);
                targetSize = sizeOverride > 0 ? sizeOverride : 256L;
                targetName = symMap.containsKey(targetVa) ? symMap.get(targetVa) : ("sub_" + Long.toHexString(targetVa));
            }
            if (targetVa < 0) {
                throw new IllegalArgumentException("Function not found; provide symbol or address");
            }
            if (sizeOverride > 0) targetSize = sizeOverride;
            if (targetSize <= 0) targetSize = 256L;
            long fileOff = elf.addrToOffset(targetVa);
            if (fileOff < 0) {
                throw new IllegalArgumentException("Address 0x" + Long.toHexString(targetVa) + " is not mapped");
            }
            int[] consumed = new int[1];
            List<Arm64Instruction> insns = ArmFunctionDisassembler.decodeChunk(
                    raf, fileOff, targetVa, (int) Math.min(targetSize, 64 * 1024),
                    isArm64, !isArm64, true, Collections.emptyMap(),
                    new ArmDisasmDecoder(), new Arm32DisasmDecoder(), consumed);
            List<DisasmInsn> model = new ArrayList<>(insns.size());
            for (Arm64Instruction inst : insns) {
                int sz = inst.rawBytes != null && inst.rawBytes.length > 0 ? inst.rawBytes.length : (inst.isThumb ? 2 : 4);
                String text = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                        ? inst.fullAsm : (inst.mnemonic != null ? inst.mnemonic : ".inst");
                model.add(new DisasmInsn(inst.address, sz, text));
            }
            String arch = isArm64 ? "AArch64" : ElfParser.machineName(elf.machine);
            Map<Long, String> poolNotes = (isDart && dartRes.objectPool != null)
                    ? dartRes.objectPool.buildDecompilerAnnotations()
                    : Collections.emptyMap();
            DecompilerEngine.Result dec = DecompilerEngine.decompile(
                    new DecompilerEngine.Request(targetName, targetRaw, targetLib, targetVa, targetSize,
                            arch, isDart, model, symMap, Collections.emptyMap(), poolNotes));

            JsonObject result = new JsonObject();
            result.addProperty("lib", libLabel);
            result.addProperty("function_name", targetName);
            result.addProperty("va", "0x" + Long.toHexString(targetVa));
            result.addProperty("size", targetSize);
            result.addProperty("library_uri", targetLib);
            result.addProperty("is_dart", isDart);
            result.addProperty("language", dec.language);
            result.addProperty("instructions", dec.instructionCount);
            result.addProperty("blocks", dec.blockCount);
            result.addProperty("elapsed_ms", dec.elapsedMs);
            result.addProperty("code", dec.code);
            return result;
        }
    }

    @Override
    public JsonObject listStrings(File file, ElfParser elf, String libLabel,
                                  @Nullable String filter, int minLen, int offset, int max)
            throws IOException {
        String qLower = filter != null ? filter.trim().toLowerCase(Locale.ROOT) : "";
        JsonArray items = new JsonArray();
        int total = 0;
        int matched = 0;
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            if (dartRes.isDartSnapshot && dartRes.supported && dartRes.objectPool != null) {
                List<DartObjectPool.DartStringEntry> all = dartRes.objectPool.allStrings();
                java.util.HashSet<String> seenDart = new java.util.HashSet<>(all.size() * 2);
                int withPool = 0, withIndirect = 0, fromVm = 0, unicode = 0, extraElf = 0;
                for (DartObjectPool.DartStringEntry de : all) {
                    seenDart.add(de.value);
                    total++;
                    if (de.hasDirectPool()) withPool++;
                    if (de.hasIndirectPool()) withIndirect++;
                    if (de.isVm) fromVm++;
                    if (de.isTwoByte) unicode++;
                    if (de.value.length() < minLen) continue;
                    if (!qLower.isEmpty() && !de.value.toLowerCase(Locale.ROOT).contains(qLower)) continue;
                    if (matched >= offset && items.size() < max) {
                        JsonObject o = new JsonObject();
                        if (de.va >= 0) o.addProperty("addr", "0x" + Long.toHexString(de.va));
                        if (de.fileOffset >= 0) o.addProperty("file_offset", "0x" + Long.toHexString(de.fileOffset));
                        o.addProperty("byte_length", de.byteLength);
                        o.addProperty("encoding", de.isTwoByte ? "utf16le" : "onebyte");
                        o.addProperty("source", de.isVm ? "dart_vm" : "dart_iso");
                        o.addProperty("pool_count", de.directPoolOffsets.length);
                        o.addProperty("indirect_count", de.indirectPoolCount);
                        if (!de.indirectOwner.isEmpty()) o.addProperty("indirect_owner", de.indirectOwner);
                        o.addProperty("tag", MultiEncodingStringScanner.classifyTag(de.value));
                        o.addProperty("score", MultiEncodingStringScanner.scoreString(
                                de.value, de.hasDirectPool() || de.hasIndirectPool(), false));
                        o.addProperty("value", de.value);
                        items.add(o);
                    }
                    matched++;
                }
                // Augment with multi-encoding raw ELF scan (deduped) to capture VM/built-in/.rodata extras.
                FileChannel ch = raf.getChannel();
                for (ElfParser.Section sec : elf.sections()) {
                    if (sec.name == null || sec.size <= 0) continue;
                    String sn = sec.name;
                    if (!sn.equals(".dynstr") && !sn.equals(".rodata")
                            && !sn.equals(".comment") && !sn.equals(".data")
                            && !sn.equals(".data.rel.ro") && !sn.equals(".shstrtab")) {
                        continue;
                    }
                    List<MultiEncodingStringScanner.Hit> hits = MultiEncodingStringScanner.scanSection(
                            ch, sec.offset, sec.addr, sec.size, sn,
                            Math.max(4, minLen), 100000, 64L * 1024 * 1024);
                    for (MultiEncodingStringScanner.Hit h : hits) {
                        if (!seenDart.add(h.text)) continue;
                        total++;
                        extraElf++;
                        if (h.text.length() < minLen) continue;
                        if (!qLower.isEmpty() && !h.text.toLowerCase(Locale.ROOT).contains(qLower)) continue;
                        if (matched >= offset && items.size() < max) {
                            JsonObject o = new JsonObject();
                            if (h.hasVa) o.addProperty("addr", "0x" + Long.toHexString(h.va));
                            o.addProperty("file_offset", "0x" + Long.toHexString(h.fileOffset));
                            o.addProperty("byte_length", h.byteLength);
                            o.addProperty("section", h.section);
                            o.addProperty("encoding", h.encoding);
                            o.addProperty("source", "elf_scan");
                            o.addProperty("tag", h.tag);
                            o.addProperty("score", h.score);
                            o.addProperty("value", h.text);
                            items.add(o);
                        }
                        matched++;
                    }
                }
                JsonObject result = new JsonObject();
                result.addProperty("lib", libLabel);
                result.addProperty("kind", "strings");
                result.addProperty("is_dart", true);
                result.addProperty("total", total);
                result.addProperty("total_matching", matched);
                result.addProperty("dart_strings", all.size());
                result.addProperty("extra_elf_strings", extraElf);
                result.addProperty("with_direct_pool", withPool);
                result.addProperty("with_indirect_pool", withIndirect);
                result.addProperty("from_vm_snapshot", fromVm);
                result.addProperty("two_byte_unicode", unicode);
                result.addProperty("offset", offset);
                result.addProperty("returned", items.size());
                result.add("items", items);
                return result;
            }
            FileChannel ch = raf.getChannel();
            for (ElfParser.Section sec : elf.sections()) {
                if (sec.name == null || sec.size <= 0) continue;
                String sn = sec.name;
                if (!sn.equals(".dynstr") && !sn.equals(".rodata")
                        && !sn.equals(".comment") && !sn.equals(".data")
                        && !sn.equals(".data.rel.ro") && !sn.equals(".shstrtab")) {
                    continue;
                }
                List<MultiEncodingStringScanner.Hit> hits = MultiEncodingStringScanner.scanSection(
                        ch, sec.offset, sec.addr, sec.size, sn,
                        Math.max(1, minLen), 100000, 64L * 1024 * 1024);
                for (MultiEncodingStringScanner.Hit h : hits) {
                    total++;
                    if (!qLower.isEmpty() && !h.text.toLowerCase(Locale.ROOT).contains(qLower)) continue;
                    if (matched >= offset && items.size() < max) {
                        JsonObject o = new JsonObject();
                        if (h.hasVa) o.addProperty("addr", "0x" + Long.toHexString(h.va));
                        o.addProperty("file_offset", "0x" + Long.toHexString(h.fileOffset));
                        o.addProperty("byte_length", h.byteLength);
                        o.addProperty("section", h.section);
                        o.addProperty("encoding", h.encoding);
                        o.addProperty("tag", h.tag);
                        o.addProperty("score", h.score);
                        o.addProperty("value", h.text);
                        items.add(o);
                    }
                    matched++;
                }
            }
            JsonObject result = new JsonObject();
            result.addProperty("lib", libLabel);
            result.addProperty("kind", "strings");
            result.addProperty("is_dart", false);
            result.addProperty("total", total);
            result.addProperty("total_matching", matched);
            result.addProperty("offset", offset);
            result.addProperty("returned", items.size());
            result.add("items", items);
            return result;
        }
    }

    @Override
    public JsonObject readDartObject(File file, ElfParser elf, String libLabel,
                                     long poolOffset) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, elf);
            if (!dartRes.isDartSnapshot || !dartRes.supported || dartRes.objectPool == null) {
                throw new IllegalArgumentException(dartRes.errorMessage.isEmpty()
                        ? "Not a supported Dart AOT snapshot" : dartRes.errorMessage);
            }
            DartObjectPool.ObjectView ov = dartRes.objectPool.resolveByOffset(poolOffset);
            if (ov == null) {
                throw new IllegalArgumentException("Pool offset out of range: 0x" + Long.toHexString(poolOffset)
                        + " (pool entries=" + dartRes.objectPool.poolSize() + ")");
            }
            JsonObject result = new JsonObject();
            result.addProperty("lib", libLabel);
            result.addProperty("pool_offset", "0x" + Long.toHexString(ov.poolOffset));
            result.addProperty("pool_index", ov.poolIndex);
            result.addProperty("kind", ov.kind);
            if (ov.objectId >= 0) result.addProperty("object_id", ov.objectId);
            if (ov.classId >= 0) result.addProperty("class_id", ov.classId);
            if (!ov.className.isEmpty()) result.addProperty("class_name", ov.className);
            if (!ov.stringValue.isEmpty()) result.addProperty("string_value", ov.stringValue);
            if (!ov.functionName.isEmpty()) result.addProperty("function_name", ov.functionName);
            result.addProperty("summary", ov.summary);
            if (!ov.hierarchy.isEmpty()) {
                JsonArray hier = new JsonArray();
                for (DartObjectPool.HierarchyEntry h : ov.hierarchy) {
                    JsonObject ho = new JsonObject();
                    ho.addProperty("class_id", h.classId);
                    ho.addProperty("class_name", h.className);
                    hier.add(ho);
                }
                result.add("hierarchy", hier);
            }
            if (!ov.fields.isEmpty()) {
                JsonArray fields = new JsonArray();
                for (DartObjectPool.FieldView f : ov.fields) {
                    JsonObject fo = new JsonObject();
                    fo.addProperty("index", f.index);
                    fo.addProperty("offset", "0x" + Integer.toHexString(f.offsetBytes));
                    fo.addProperty("unboxed", f.unboxed);
                    fo.addProperty("value", f.value);
                    fields.add(fo);
                }
                result.add("fields", fields);
            }
            return result;
        }
    }

    private static JsonObject buildDartListResponse(
            JsonObject result, DartAotParser.ParseResult dartRes,
            String category, String qLower, int offset, int max) {
        int named = 0, unnamed = 0, anonClosures = 0;
        for (DartFunctionInfo f : dartRes.functions) {
            if (f.isAnonymous) unnamed++;
            else named++;
            if (f.isAnonymousClosure) anonClosures++;
        }
        JsonObject counts = new JsonObject();
        counts.addProperty("all", dartRes.functions.size());
        counts.addProperty("named", named);
        counts.addProperty("unnamed", unnamed);
        counts.addProperty("anonymous_closures", anonClosures);

        JsonArray items = new JsonArray();
        int matched = 0;
        for (DartFunctionInfo f : dartRes.functions) {
            if ("named".equals(category) && f.isAnonymous) continue;
            if ("unnamed".equals(category) && !f.isAnonymous) continue;
            if ("anonymous_closures".equals(category) && !f.isAnonymousClosure) continue;
            String name = f.displayName != null ? f.displayName : "";
            String libUri = f.libraryUri != null ? f.libraryUri : "";
            String hexVa = Long.toHexString(f.va);
            if (!qLower.isEmpty()
                    && !name.toLowerCase(Locale.US).contains(qLower)
                    && !libUri.toLowerCase(Locale.US).contains(qLower)
                    && !hexVa.toLowerCase(Locale.US).contains(qLower)) {
                continue;
            }
            if (matched >= offset && items.size() < max) {
                JsonObject obj = new JsonObject();
                obj.addProperty("name", name);
                obj.addProperty("raw_name", f.rawName != null ? f.rawName : "");
                obj.addProperty("library_uri", libUri);
                obj.addProperty("va", "0x" + hexVa);
                obj.addProperty("size", f.size);
                obj.addProperty("scope", f.scope != null ? f.scope : "");
                obj.addProperty("is_anonymous", f.isAnonymous);
                obj.addProperty("is_anonymous_closure", f.isAnonymousClosure);
                items.add(obj);
            }
            matched++;
        }
        result.addProperty("is_dart", true);
        result.addProperty("supported", true);
        result.addProperty("dart_version", dartRes.dartVersion);
        result.addProperty("snapshot_hash", dartRes.snapshotHash);
        result.addProperty("category", category);
        result.add("counts", counts);
        result.addProperty("total_matching", matched);
        result.addProperty("offset", offset);
        result.addProperty("returned", items.size());
        result.add("items", items);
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

    private static long parseAddr(String value) {
        try {
            String v = value.trim().toLowerCase(Locale.ROOT);
            if (v.startsWith("0x")) v = v.substring(2);
            return Long.parseLong(v, 16);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid address: " + value);
        }
    }
}
