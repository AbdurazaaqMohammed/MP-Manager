package io.github.abdurazaaqmohammed.re.impl.viewers;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.BranchXref;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DartMetadata;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DecompileRequest;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DecompileResult;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfProbeInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.FunctionCode;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.HexWindow;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.JniNameInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFileFacts;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeInspectPort;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Assembler;
import io.github.abdurazaaqmohammed.re.arm64.Arm64Instruction;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDisassembler;
import io.github.abdurazaaqmohammed.re.arm64.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.arm64.Elf32DisasmSupport;
import io.github.abdurazaaqmohammed.re.arm64.decoder.Arm32DisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.decoder.ArmDisasmDecoder;
import io.github.abdurazaaqmohammed.re.arm64.util.CppDemangler;
import io.github.abdurazaaqmohammed.re.cfg.CfgGraph;
import io.github.abdurazaaqmohammed.re.dart.DartAotParser;
import io.github.abdurazaaqmohammed.re.dart.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.disasm.NativeDisassembler;
import io.github.abdurazaaqmohammed.re.elf.ElfAnalysis;
import io.github.abdurazaaqmohammed.re.elf.ElfPatchQueue;
import io.github.abdurazaaqmohammed.re.elf.FileFacts;
import io.github.abdurazaaqmohammed.re.elf.JniEnvTable;
import io.github.abdurazaaqmohammed.re.elf.JniNames;
import io.github.abdurazaaqmohammed.re.pseudocode.DecompilerEngine;

/**
 * Stateless bridge from the native inspection port to the existing ELF,
 * native analyzer, ARM disassembler, CFG, decompiler and Dart AOT engines.
 * Only reads files and computes pure values; never writes to disk.
 */
public final class NativeInspectBridge implements NativeInspectPort {

    public NativeInspectBridge() {
    }

    @Override
    public ElfSession openElfSession(File file) throws IOException {
        return new ElfSessionHandle(file);
    }

    @Override
    public NativeFileFacts computeFileFacts(File file) throws IOException {
        FileFacts f = FileFacts.compute(file);
        return new NativeFileFacts(f.size, f.md5, f.sha1, f.sha256, f.entropy,
                f.entropyText());
    }

    @Override
    public CancelToken newCancelToken() {
        return new NativeInspectMapper.TokenHandle();
    }

    @Override
    public String decoderEngineName() {
        return NativeDisassembler.engineName();
    }

    @Override
    public boolean capstoneAvailable() {
        return NativeDisassembler.capstoneAvailable();
    }

    @Override
    public boolean isJniSymbol(String name) {
        return ElfAnalysis.isJniSymbol(name);
    }

    @Override
    public JniNameInfo parseJniName(String name) {
        JniNames.Parsed p = JniNames.parse(name);
        if (p == null) return null;
        return new JniNameInfo(p.rawName, p.className, p.methodName, p.signature,
                p.parameterTypes, p.returnType, p.special, p.display(), p.shortClassName());
    }

    @Override
    public String demangle(String name) {
        return CppDemangler.demangle(name);
    }

    @Override
    public List<DisasmLine> decodeInstructions(int machine, byte[] bytes, long address,
                                               boolean thumb, int limit) {
        return NativeInspectMapper.toDisasmLines(
                NativeDisassembler.decode(machine, bytes, address, thumb, limit));
    }

    @Override
    public ElfProbeInfo probeElf(File file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             ElfParser elf = new ElfParser(raf)) {
            boolean arm64 = ArmFunctionDiscovery.isArm64Elf(elf);
            boolean supported = Elf32DisasmSupport.isSupportedElf(elf.is64, elf.machine);
            return new ElfProbeInfo(arm64, supported, elf.machine, elf.is64, elf.entry);
        }
    }

    @Override
    public boolean isSupportedElf(boolean is64, int machine) {
        return Elf32DisasmSupport.isSupportedElf(is64, machine);
    }

    @Override
    public long normalizeSymbolAddress(long rawAddress, boolean arm64) {
        return Elf32DisasmSupport.normalizeSymbolAddress(rawAddress, arm64);
    }

    @Override
    public List<ArmFunction> discoverFunctions(File file) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r");
             ElfParser elf = new ElfParser(raf)) {
            return NativeInspectMapper.toArmFunctionList(
                    ArmFunctionDiscovery.discover(raf, elf));
        }
    }

    @Override
    public ArmFunction findFunctionForAddress(List<ArmFunction> functions, long va) {
        return NativeInspectMapper.toArmFunction(ArmFunctionDiscovery.findForAddress(
                NativeInspectMapper.toEngineFunctionList(functions), va));
    }

    @Override
    public ArmFunction findExactFunction(List<ArmFunction> functions, long va) {
        return NativeInspectMapper.toArmFunction(ArmFunctionDiscovery.findExact(
                NativeInspectMapper.toEngineFunctionList(functions), va));
    }

    @Override
    public ArmFunction findContainingFunction(List<ArmFunction> functions, long va) {
        return NativeInspectMapper.toArmFunction(ArmFunctionDiscovery.findContaining(
                NativeInspectMapper.toEngineFunctionList(functions), va));
    }

    @Override
    public FunctionCode decodeFunction(File file, ArmFunction target, boolean arm64)
            throws IOException {
        if (file == null || target == null) return new FunctionCode(null, null, 0);
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            int[] consumed = new int[1];
            List<Arm64Instruction> decoded = ArmFunctionDisassembler.decodeFunction(raf,
                    NativeInspectMapper.toEngineFunction(target), arm64,
                    Collections.<Long, byte[]>emptyMap(), new ArmDisasmDecoder(),
                    new Arm32DisasmDecoder(), ArmFunctionDisassembler.DEFAULT_MAX_BYTES,
                    consumed);
            List<ArmInstruction> items = NativeInspectMapper.toArmInstructionList(decoded);
            return new FunctionCode(items,
                    NativeInspectMapper.buildDisasmModel(items), consumed[0]);
        }
    }

    @Override
    public FunctionCode decodeChunk(File file, long startOffset, long startVaddr,
                                    int numBytes, boolean arm64, boolean thumbMode,
                                    boolean isLastChunk) throws IOException {
        if (file == null) return new FunctionCode(null, null, 0);
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            int[] consumed = new int[1];
            List<Arm64Instruction> extra = ArmFunctionDisassembler.decodeChunk(raf,
                    startOffset, startVaddr, numBytes, arm64, thumbMode, isLastChunk,
                    Collections.<Long, byte[]>emptyMap(), new ArmDisasmDecoder(),
                    new Arm32DisasmDecoder(), consumed);
            List<ArmInstruction> items = NativeInspectMapper.toArmInstructionList(extra);
            return new FunctionCode(items,
                    NativeInspectMapper.buildDisasmModel(items), consumed[0]);
        }
    }

    @Override
    public List<DisasmLine> buildDisasmModel(List<ArmInstruction> instructions) {
        return NativeInspectMapper.buildDisasmModel(instructions);
    }

    @Override
    public long branchTarget(ArmInstruction insn) {
        if (insn == null) return -1L;
        return ArmFunctionDisassembler.branchTarget(
                NativeInspectMapper.toEngineInstruction(insn));
    }

    @Override
    public int defaultMaxDisasmBytes() {
        return ArmFunctionDisassembler.DEFAULT_MAX_BYTES;
    }

    @Override
    public boolean isBranchMnemonic(String mnemonic) {
        return Elf32DisasmSupport.isBranchMnemonic(mnemonic);
    }

    @Override
    public boolean isReturnMnemonic(String mnemonic, String fullAsm) {
        return Elf32DisasmSupport.isReturnMnemonic(mnemonic, fullAsm);
    }

    @Override
    public List<BranchXref> collectBranchXrefs(List<ArmInstruction> instructions,
                                               boolean arm64) {
        List<BranchXref> out = new ArrayList<>();
        if (instructions == null) return out;
        for (ArmInstruction inst : instructions) {
            if (inst == null) continue;
            long target = inst.branchTarget;
            if (target <= 0) continue;
            long normalized = Elf32DisasmSupport.normalizeSymbolAddress(target, arm64);
            boolean call = inst.mnemonic != null
                    && (inst.mnemonic.equalsIgnoreCase("BL")
                    || inst.mnemonic.equalsIgnoreCase("BLX"));
            out.add(new BranchXref(inst.address, normalized,
                    call ? XREF_CALL : XREF_JUMP));
        }
        return out;
    }

    @Override
    public CfgSnapshot buildCfg(long baseAddress, List<DisasmLine> instructions) {
        CfgGraph cfg = CfgGraph.fromInstructions(baseAddress,
                NativeInspectMapper.toEngineInsnList(instructions));
        return NativeInspectMapper.toCfgSnapshot(cfg, baseAddress);
    }

    @Override
    public CfgSnapshot emptyCfg() {
        return NativeInspectMapper.toCfgSnapshot(CfgGraph.empty(), 0L);
    }

    @Override
    public HexWindow readHexWindow(File file, long functionFileOffset,
                                   long functionSize, int maxBytes) throws IOException {
        long fnStart = functionFileOffset;
        long fnEnd = fnStart + Math.min(functionSize, maxBytes);
        long baseAligned = Math.max(0L, (fnStart - 0x50L) & ~0xFL);
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            long fileLen = raf.length();
            long windowEnd = Math.min(fileLen, ((fnEnd + 0x40L) + 0xFL) & ~0xFL);
            int total = (int) Math.min(Math.max(0L, windowEnd - baseAligned),
                    maxBytes + 0x100);
            if (total <= 0) {
                return new HexWindow(baseAligned, new byte[0], 0, fnStart, fnEnd);
            }
            raf.seek(baseAligned);
            byte[] buf = new byte[total];
            int read = raf.read(buf);
            if (read <= 0) {
                return new HexWindow(baseAligned, new byte[0], 0, fnStart, fnEnd);
            }
            byte[] data = read == total ? buf : Arrays.copyOf(buf, read);
            return new HexWindow(baseAligned, data, read, fnStart, fnEnd);
        }
    }

    @Override
    public byte[] readFileBytes(File file, long offset, int length) throws IOException {
        if (file == null) throw new IOException("Source file is missing");
        if (length < 0) throw new IOException("Negative read length");
        byte[] out = new byte[length];
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (offset < 0 || offset > raf.length() - length) {
                throw new IOException("Patch exceeds end of file");
            }
            raf.seek(offset);
            raf.readFully(out);
        }
        return out;
    }

    @Override
    public String bytesToHex(byte[] data) {
        return ElfPatchQueue.toHex(data);
    }

    @Override
    public DecompileResult decompileFunction(DecompileRequest request) {
        if (request == null) throw new IllegalArgumentException("request == null");
        DecompilerEngine.Result res = DecompilerEngine.decompile(
                new DecompilerEngine.Request(request.functionName, request.rawName,
                        request.libraryUri, request.va, request.size, request.arch,
                        request.isDart,
                        NativeInspectMapper.toEngineInsnList(request.instructions),
                        request.symbolNames, request.stringLiterals,
                        request.poolAnnotations));
        return new DecompileResult(res.code, res.language, res.instructionCount,
                res.blockCount, res.elapsedMs, res.fallback);
    }

    @Override
    public DartMetadata loadDartMetadata(File file) {
        if (file == null || !file.isFile()) return new DartMetadata(false, null, null);
        try (RandomAccessFile dRaf = new RandomAccessFile(file, "r");
             ElfParser dElf = new ElfParser(dRaf)) {
            DartAotParser.ParseResult dr = DartAotParser.parse(dRaf, dElf);
            if (dr.supported && dr.objectPool != null) {
                Map<Long, String> pool = dr.objectPool.buildDecompilerAnnotations();
                Map<Long, String> names = new HashMap<>();
                for (DartFunctionInfo df : dr.functions) {
                    if (df.displayName != null && !df.displayName.isEmpty()) {
                        names.put(df.va, df.displayName);
                    }
                }
                return new DartMetadata(true, pool, names);
            }
        } catch (Exception ignored) {
        }
        return new DartMetadata(false, null, null);
    }

    @Override
    public String lookupJniEnv64(long byteOffset) {
        return JniEnvTable.lookup64(byteOffset);
    }

    @Override
    public byte[] assembleInstructionBytes(String text, long pc, int maxBytes,
                                           boolean nopFill, boolean arm64, boolean thumb)
            throws IOException {
        try {
            if (arm64) {
                return Arm64Assembler.assemble(pc, text, maxBytes, nopFill);
            }
            byte[] raw = Arm64Assembler.assembleData(text, maxBytes, false);
            if (!nopFill || raw.length == maxBytes) return raw;
            if (raw.length > maxBytes) {
                throw new Arm64Assembler.AssemblyException(
                        "Bytes do not fit in " + maxBytes + " bytes");
            }
            int unit = thumb ? 2 : 4;
            if (raw.length % unit != 0 || maxBytes % unit != 0) {
                throw new Arm64Assembler.AssemblyException(
                        "NOP fill needs a multiple of " + unit + " bytes");
            }
            byte[] padded = Arrays.copyOf(raw, maxBytes);
            for (int off = raw.length; off < maxBytes; off += unit) {
                if (thumb) {
                    padded[off] = 0x00;
                    padded[off + 1] = (byte) 0xBF;
                } else {
                    padded[off] = 0x00;
                    padded[off + 1] = (byte) 0xF0;
                    padded[off + 2] = 0x20;
                    padded[off + 3] = (byte) 0xE3;
                }
            }
            return padded;
        } catch (Arm64Assembler.AssemblyException e) {
            throw new IOException(e.getMessage(), e);
        }
    }
}
