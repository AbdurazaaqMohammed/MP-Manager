package io.github.abdurazaaqmohammed.re.api;

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import io.github.abdurazaaqmohammed.domain.mcp.tools.McpNativeRePort;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;

/**
 * Domain-boundary facade exposing native ELF / Dart AOT / CFG / decompiler
 * analysis to callers outside {@code re/} (such as MCP tools).
 *
 * <p>All {@code re.*} internal types ({@code re.dart}, {@code re.cfg},
 * {@code re.disasm}, {@code re.arm64}, {@code re.pseudocode}) remain behind
 * this interface and its implementation under {@code re.impl}.</p>
 */
public interface NativeReFacade extends McpNativeRePort {

    /** Populates Dart AOT or native function counts on {@code result}. */
    void addInspectAnalysis(File file, ElfParser elf, JsonObject result);

    /** Decodes machine code into instruction JSON objects. */
    JsonArray disassemble(int machine, byte[] code, long startAddr,
                          boolean thumb, int count, Map<Long, String> byAddr);

    /** Builds a CFG analysis JSON payload for a function by symbol or address. */
    JsonObject controlFlow(File file, ElfParser elf, String libLabel, int machine,
                           boolean thumb, @Nullable String symbolArg,
                           @Nullable String addrArg, long sizeHint,
                           List<ElfParser.Symbol> all) throws IOException;

    /** Lists Dart AOT or discovered native functions with filter/query pagination. */
    JsonObject listFunctions(File file, ElfParser elf, String libLabel,
                             String filter, String qLower, int offset, int max)
            throws IOException;

    /** Searches Dart AOT snapshot functions by category and query. */
    JsonObject searchDart(File file, ElfParser elf, String libLabel,
                          String category, String qLower, int offset, int max)
            throws IOException;

    /** Decompiles a Dart AOT or native function to readable pseudocode JSON. */
    JsonObject decompile(File file, ElfParser elf, String libLabel,
                         @Nullable String symbolArg, @Nullable String addrArg,
                         long sizeOverride) throws IOException;

    /** Lists Dart AOT snapshot strings (with pool/indirect provenance) or multi-encoding ELF strings. */
    JsonObject listStrings(File file, ElfParser elf, String libLabel,
                           @Nullable String filter, int minLen, int offset, int max)
            throws IOException;

    /** Reads a Dart AOT ObjectPool entry by pool byte offset. */
    JsonObject readDartObject(File file, ElfParser elf, String libLabel,
                              long poolOffset) throws IOException;
}
