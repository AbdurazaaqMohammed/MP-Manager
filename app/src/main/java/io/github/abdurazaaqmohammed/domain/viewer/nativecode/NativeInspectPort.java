package io.github.abdurazaaqmohammed.domain.viewer.nativecode;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Read-only inspection port for native ELF binaries and ARM/Thumb functions.
 * Covers ELF header/section/symbol/string/relocation/version/JNI queries,
 * whole-binary function and xref analysis, function discovery, instruction
 * decoding, hex windows, control-flow snapshots, decompilation, Dart metadata,
 * and pure byte assembly previews.
 *
 * <p>Static analysis only: inspected files are read and decoded, never loaded
 * or executed. Privileged write-back, file saving and navigation intents stay
 * with the calling screen.</p>
 */
public interface NativeInspectPort {

    /** Call cross-reference kind (same value for jump/call tab constants below). */
    int XREF_CALL = 0;
    /** Direct branch cross-reference kind. */
    int XREF_BRANCH = 1;
    /** Intra-function jump reference kind (same numeric value as XREF_BRANCH). */
    int XREF_JUMP = 1;
    /** Data cross-reference kind. */
    int XREF_DATA = 2;
    /** Default function byte window size for hex previews. */
    int DEFAULT_HEX_WINDOW_BYTES = 256;

    /** Progress callback for long-running native analysis. */
    interface Progress {
        void onProgress(String stage, int percent);
    }

    /** Cooperative cancellation handle produced by {@link #newCancelToken()}. */
    interface CancelToken {
        void cancel();

        boolean isCancelled();
    }

    /**
     * An open read-only ELF analysis session. Holds parser resources open
     * across screen recreation until {@link #close()} is called.
     */
    interface ElfSession {
        void close();

        boolean isClosed();

        File file();

        String archName();

        String abiName();

        String entryHex();

        long entryAddress();

        int machine();

        boolean is64();

        /** GNU build ID hex string, or null when unavailable. */
        String buildId();

        int sectionCount();

        int segmentCount();

        int jniCount();

        List<ElfSectionInfo> sections() throws IOException;

        List<ElfSegmentInfo> segments() throws IOException;

        Map<String, String> dynamicInfo() throws IOException;

        List<ElfStringInfo> allStrings(int minLen, int maxResults) throws IOException;

        List<ElfSymbolInfo> symbols(String sectionName) throws IOException;

        List<ElfSymbolInfo> dynamicSymbols() throws IOException;

        List<ElfSymbolInfo> importedSymbols() throws IOException;

        List<ElfSymbolInfo> exportedSymbols() throws IOException;

        List<String> neededLibraries() throws IOException;

        List<ElfRelocationInfo> relocations() throws IOException;

        List<ElfVersionNeedInfo> versionNeeds() throws IOException;

        List<ElfVersionDefinitionInfo> versionDefinitions() throws IOException;

        List<ElfJniSymbolInfo> jniSymbols() throws IOException;

        /** Maps a virtual address to its file offset, or -1 when unmapped. */
        long vaddrToFileOffset(long vaddr);

        /** Reads up to length bytes from the given file offset. */
        byte[] readBytes(long fileOffset, int length) throws IOException;

        /** Runs function, basic-block and cross-reference discovery on this session. */
        NativeAnalysisResult analyze(Progress progress, CancelToken cancelToken)
                throws IOException;
    }

    // ------------------------------------------------------- ELF hub sessions

    /** Opens a read-only ELF analysis session; caller must close it. */
    ElfSession openElfSession(File file) throws IOException;

    /** Computes MD5, SHA-1, SHA-256 and byte entropy in one streaming pass. */
    NativeFileFacts computeFileFacts(File file) throws IOException;

    /** Creates a cooperative cancellation token for {@link ElfSession#analyze}. */
    CancelToken newCancelToken();

    /** Display name of the active instruction decoder engine. */
    String decoderEngineName();

    /** True when the native Capstone bridge is loaded. */
    boolean capstoneAvailable();

    /** True for exported JNI entry-point names (Java_*, JNI_OnLoad, JNI_OnUnload). */
    boolean isJniSymbol(String name);

    /** Decodes a JNI symbol name, or returns null when not a JNI name. */
    JniNameInfo parseJniName(String name);

    /** Demangles a C++ symbol, returning the input unchanged when not mangled. */
    String demangle(String name);

    /** Decodes a raw byte snippet at an address into instruction lines. */
    List<DisasmLine> decodeInstructions(int machine, byte[] bytes, long address,
                                        boolean thumb, int limit);

    // ---------------------------------------------- ARM/Thumb function detail

    /** Reads header architecture and decoder support flags in one file open. */
    ElfProbeInfo probeElf(File file) throws IOException;

    /** True when the ELF class and machine pair is supported by the disassembler. */
    boolean isSupportedElf(boolean is64, int machine);

    /** Normalizes a symbol address (clears Thumb bit when not AArch64). */
    long normalizeSymbolAddress(long rawAddress, boolean arm64);

    /** Discovers functions across the ELF binary; never returns null. */
    List<ArmFunction> discoverFunctions(File file) throws IOException;

    /** Finds a function by exact or nearest preceding address for a target VA. */
    ArmFunction findFunctionForAddress(List<ArmFunction> functions, long va);

    /** Finds a function with an exact start address match, or null. */
    ArmFunction findExactFunction(List<ArmFunction> functions, long va);

    /** Finds the function containing a VA, or null. */
    ArmFunction findContainingFunction(List<ArmFunction> functions, long va);

    /** Decodes one function's instructions, disassembly model and consumed bytes. */
    FunctionCode decodeFunction(File file, ArmFunction target, boolean arm64)
            throws IOException;

    /** Decodes a byte chunk of a function at the given file offset and VA. */
    FunctionCode decodeChunk(File file, long startOffset, long startVaddr,
                             int numBytes, boolean arm64, boolean thumbMode,
                             boolean isLastChunk) throws IOException;

    /** Converts decoded instructions to the compact address/size/text model. */
    List<DisasmLine> buildDisasmModel(List<ArmInstruction> instructions);

    /** Resolves a direct branch target from an instruction, or -1. */
    long branchTarget(ArmInstruction insn);

    /** Maximum bytes decoded in one initial function chunk. */
    int defaultMaxDisasmBytes();

    boolean isBranchMnemonic(String mnemonic);

    boolean isReturnMnemonic(String mnemonic, String fullAsm);

    /** Collects outgoing branch and call references from decoded instructions. */
    List<BranchXref> collectBranchXrefs(List<ArmInstruction> instructions, boolean arm64);

    /** Builds a read-only control-flow snapshot from instruction lines. */
    CfgSnapshot buildCfg(long baseAddress, List<DisasmLine> instructions);

    /** Returns an empty control-flow snapshot. */
    CfgSnapshot emptyCfg();

    // ------------------------------------------------------ hex and raw bytes

    /**
     * Reads a surrounding-context byte window around a function file range.
     * Aligns the start back by 0x50 bytes and the end forward by 0x40 bytes
     * within file bounds, capped by maxBytes + 0x100.
     */
    HexWindow readHexWindow(File file, long functionFileOffset, long functionSize,
                            int maxBytes) throws IOException;

    /** Reads exactly length bytes at offset, or throws IOException on bounds/EOF errors. */
    byte[] readFileBytes(File file, long offset, int length) throws IOException;

    /** Formats raw bytes as uppercase hex pairs separated by spaces. */
    String bytesToHex(byte[] data);

    // ------------------------------------------------- decompile, Dart and JNI

    /** Runs the structural pseudo-C / Dart decompiler for one function. */
    DecompileResult decompileFunction(DecompileRequest request);

    /**
     * Loads Dart AOT pool annotations and function names. Never throws; returns
     * an unsupported empty result when the file is not a Dart AOT binary or on error.
     */
    DartMetadata loadDartMetadata(File file);

    /** Looks up an AArch64 JNIEnv function-table entry name by byte offset. */
    String lookupJniEnv64(long byteOffset);

    // ------------------------------------------------------- assembly preview

    /**
     * Assembles instruction text into raw bytes without writing to any file.
     * Supports ARM64 instructions or ARM32/Thumb data directives (.word/.hword)
     * with optional NOP fill up to maxBytes. Failures throw IOException whose
     * message is the assembler diagnostic.
     */
    byte[] assembleInstructionBytes(String text, long pc, int maxBytes, boolean nopFill,
                                    boolean arm64, boolean thumb) throws IOException;
}
