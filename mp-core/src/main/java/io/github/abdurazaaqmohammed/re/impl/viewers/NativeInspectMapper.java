package io.github.abdurazaaqmohammed.re.impl.viewers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgBlock;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgEdge;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgEdgeKind;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfRelocationInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSectionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSegmentInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfStringInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfSymbolInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeAnalysisResult;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFunctionInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeXrefInfo;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.Arm64Function;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Instruction;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDisassembler;
import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.elf.ElfRelocation;

/** Pure field-mapping helpers between engine models and domain value objects. */
final class NativeInspectMapper {

    private NativeInspectMapper() {
    }

    static final class TokenHandle implements NativeInspectPort.CancelToken {
        final NativeAnalyzer.CancelToken delegate = new NativeAnalyzer.CancelToken();

        @Override
        public void cancel() {
            delegate.cancel();
        }

        @Override
        public boolean isCancelled() {
            return delegate.isCancelled();
        }
    }

    static ArmFunction toArmFunction(Arm64Function f) {
        if (f == null) return null;
        return new ArmFunction(f.name, f.demangledName, f.vaddr, f.fileOffset, f.size,
                f.bindName, f.isExported, f.isArm32, f.isThumb, f.hasSymbol, f.isPltStub);
    }

    /** Maps one source list to one target list; null maps to an empty list. */
    private static <S, T> List<T> toList(List<S> list, java.util.function.Function<S, T> mapper) {
        List<T> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (S item : list) out.add(mapper.apply(item));
        }
        return out;
    }

    static List<ArmFunction> toArmFunctionList(List<Arm64Function> list) {
        return toList(list, NativeInspectMapper::toArmFunction);
    }

    static Arm64Function toEngineFunction(ArmFunction f) {
        if (f == null) return null;
        Arm64Function e = new Arm64Function();
        e.name = f.name;
        e.demangledName = f.demangledName;
        e.vaddr = f.vaddr;
        e.fileOffset = f.fileOffset;
        e.size = f.size;
        e.bindName = f.bindName;
        e.isExported = f.isExported;
        e.isArm32 = f.isArm32;
        e.isThumb = f.isThumb;
        e.hasSymbol = f.hasSymbol;
        e.isPltStub = f.isPltStub;
        return e;
    }

    static List<Arm64Function> toEngineFunctionList(List<ArmFunction> list) {
        List<Arm64Function> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (ArmFunction f : list) {
                if (f != null) out.add(toEngineFunction(f));
            }
        }
        return out;
    }

    static ArmInstruction toArmInstruction(Arm64Instruction inst) {
        if (inst == null) return null;
        return new ArmInstruction(inst.address, inst.fileOffset, inst.opcode, inst.rawBytes,
                inst.mnemonic, inst.fullAsm, inst.isThumb,
                ArmFunctionDisassembler.branchTarget(inst), inst.getHexBytes());
    }

    static List<ArmInstruction> toArmInstructionList(List<Arm64Instruction> list) {
        return toList(list, NativeInspectMapper::toArmInstruction);
    }

    static Arm64Instruction toEngineInstruction(ArmInstruction inst) {
        if (inst == null) return null;
        Arm64Instruction e = new Arm64Instruction();
        e.address = inst.address;
        e.fileOffset = inst.fileOffset;
        e.opcode = inst.opcode;
        e.rawBytes = inst.rawBytes == null ? null : inst.rawBytes.clone();
        e.mnemonic = inst.mnemonic;
        e.fullAsm = inst.fullAsm;
        e.isThumb = inst.isThumb;
        return e;
    }

    static List<DisasmLine> buildDisasmModel(List<ArmInstruction> list) {
        List<DisasmLine> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (ArmInstruction inst : list) {
                if (inst == null) continue;
                int size = inst.rawBytes != null && inst.rawBytes.length > 0
                        ? inst.rawBytes.length : (inst.isThumb ? 2 : 4);
                String text = inst.fullAsm != null && !inst.fullAsm.isEmpty()
                        ? inst.fullAsm : (inst.mnemonic != null ? inst.mnemonic : ".inst");
                out.add(new DisasmLine(inst.address, size, text));
            }
        }
        return out;
    }

    static List<DisasmLine> toDisasmLines(List<DisasmInsn> list) {
        List<DisasmLine> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (DisasmInsn d : list) {
                if (d != null) out.add(new DisasmLine(d.address, d.size, d.text));
            }
        }
        return out;
    }

    static List<DisasmInsn> toEngineInsnList(List<DisasmLine> list) {
        List<DisasmInsn> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (DisasmLine l : list) {
                if (l != null) out.add(new DisasmInsn(l.address, l.size, l.text));
            }
        }
        return out;
    }

    static ElfSectionInfo toSectionInfo(ElfParser.Section s) {
        return new ElfSectionInfo(s.index, s.name, s.type, s.flags, s.addr,
                s.offset, s.size, s.entsize, s.flagsToString());
    }

    static ElfSegmentInfo toSegmentInfo(ElfParser.ProgramHeader ph) {
        return new ElfSegmentInfo(ph.type, ph.typeName(), ph.flags, ph.offset,
                ph.vaddr, ph.paddr, ph.filesz, ph.memsz, ph.align);
    }

    static ElfSymbolInfo toSymbolInfo(ElfParser.Symbol s) {
        if (s == null) return null;
        return new ElfSymbolInfo(s.name, s.value, s.size, s.type, s.bind,
                s.shndx, s.typeName(), s.bindName());
    }

    static List<ElfSymbolInfo> toSymbolInfoList(List<ElfParser.Symbol> list) {
        List<ElfSymbolInfo> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (ElfParser.Symbol s : list) {
                ElfSymbolInfo mapped = toSymbolInfo(s);
                if (mapped != null) out.add(mapped);
            }
        }
        return out;
    }

    static List<ElfStringInfo> toStringInfoList(List<ElfParser.ElfString> list) {
        List<ElfStringInfo> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (ElfParser.ElfString s : list) {
                if (s != null) {
                    out.add(new ElfStringInfo(s.vaddr, s.fileOffset, s.value, s.length));
                }
            }
        }
        return out;
    }

    static List<ElfRelocationInfo> toRelocationInfoList(List<ElfRelocation> list) {
        List<ElfRelocationInfo> out = new ArrayList<>(list == null ? 0 : list.size());
        if (list != null) {
            for (ElfRelocation r : list) {
                if (r != null) {
                    out.add(new ElfRelocationInfo(r.sectionName, r.offset, r.type,
                            r.typeName, r.symbolIndex, r.symbolName, r.addend,
                            r.hasAddend, r.targetSection));
                }
            }
        }
        return out;
    }

    static NativeFunctionInfo toFunctionInfo(NativeAnalyzer.Function f) {
        if (f == null) return null;
        return new NativeFunctionInfo(f.address, f.size, f.rawName, f.displayName,
                f.exported, f.jni, f.blocks == null ? 0 : f.blocks.size(),
                f.instructionCount);
    }

    static NativeAnalysisResult toAnalysisResult(NativeAnalyzer.Result r) {
        if (r == null) return null;
        List<NativeFunctionInfo> functions = new ArrayList<>(r.functions.size());
        for (NativeAnalyzer.Function f : r.functions) functions.add(toFunctionInfo(f));
        List<NativeXrefInfo> xrefs = new ArrayList<>(r.xrefs.size());
        for (NativeAnalyzer.Xref x : r.xrefs) {
            xrefs.add(new NativeXrefInfo(x.from, x.to, x.kind));
        }
        Map<Long, NativeFunctionInfo> byAddress = new LinkedHashMap<>();
        for (Map.Entry<Long, NativeAnalyzer.Function> e : r.byAddress.entrySet()) {
            byAddress.put(e.getKey(), toFunctionInfo(e.getValue()));
        }
        return new NativeAnalysisResult(functions, xrefs, byAddress, r.instructionCount,
                r.executableBytes, r.truncated, r.limitations, r.armModeUncertain);
    }

    static CfgSnapshot toCfgSnapshot(CfgGraph cfg, long baseAddress) {
        if (cfg == null) return new CfgSnapshot(null, 0, 0, baseAddress);
        List<CfgBlock> blocks = new ArrayList<>(cfg.nodes.size());
        for (CfgGraph.Node n : cfg.nodes) {
            List<CfgEdge> outgoing = new ArrayList<>(n.outgoing.size());
            for (CfgGraph.Edge e : n.outgoing) outgoing.add(toEdge(e));
            List<CfgEdge> incoming = new ArrayList<>(n.incoming.size());
            for (CfgGraph.Edge e : n.incoming) incoming.add(toEdge(e));
            blocks.add(new CfgBlock(n.start, n.end, toDisasmLines(n.instructions),
                    outgoing, incoming));
        }
        return new CfgSnapshot(blocks, cfg.backEdgeCount, cfg.edgeCount(), baseAddress);
    }

    private static CfgEdge toEdge(CfgGraph.Edge e) {
        CfgEdge.Ref from = e.from == null ? null : new CfgEdge.Ref(e.from.start, e.from.end);
        CfgEdge.Ref to = e.to == null ? null : new CfgEdge.Ref(e.to.start, e.to.end);
        CfgEdgeKind kind = e.kind == null ? null : CfgEdgeKind.valueOf(e.kind.name());
        return new CfgEdge(from, to, kind, e.back);
    }
}
