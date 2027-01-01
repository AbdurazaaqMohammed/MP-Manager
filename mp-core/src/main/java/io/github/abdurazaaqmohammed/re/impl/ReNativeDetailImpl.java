package io.github.abdurazaaqmohammed.re.impl;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgBlock;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFunctionInfo;
import io.github.abdurazaaqmohammed.re.NativeReLibraries;
import io.github.abdurazaaqmohammed.re.api.ReNativeDetail;
import io.github.abdurazaaqmohammed.re.decompile.GhidraDecompiler;
import io.github.abdurazaaqmohammed.re.api.CfgLegacyAdapter;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.re.disasm.NativeAnalyzer;
import io.github.abdurazaaqmohammed.re.pseudocode.Pseudocode;

/**
 * Adapts {@link ReNativeDetail} to the disassembly, pseudocode, decompiler,
 * and CFG engines. Domain snapshots convert to the legacy analyzer models at
 * this boundary only. Text output matches the previous dialog rendering.
 */
final class ReNativeDetailImpl implements ReNativeDetail {

    @Override
    public void ensureLibrariesAtEntry(android.app.Activity activity, Runnable proceed,
                                       ReNativeDetail.EntryUi ui) {
        NativeReLibraries.ensureAtEntry(activity, proceed, ui);
    }

    @Override
    public String renderDisassembly(NativeFunctionInfo function, @Nullable CfgSnapshot cfg) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append(String.format(Locale.US, "0x%x  %s\n", function.address, function.displayName));
        sb.append('\n');
        List<CfgBlock> blocks = cfg == null ? null : cfg.nodes;
        if (blocks != null) {
            for (CfgBlock block : blocks) {
                sb.append(String.format(Locale.US, "L_%x:\n", block.start));
                for (DisasmLine insn : block.instructions) {
                    sb.append("  ").append(String.format(Locale.US, "%08x  ", insn.address))
                            .append(insn.text.replace('\t', ' '));
                    sb.append('\n');
                }
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    @Override
    public String renderPseudocode(NativeFunctionInfo function, @Nullable CfgSnapshot cfg) {
        return Pseudocode.render(toLegacy(function, cfg), null);
    }

    @Override
    public boolean canDecompile(@Nullable File elf) {
        return elf != null && GhidraDecompiler.isAvailable()
                && GhidraDecompiler.supportsFile(elf);
    }

    @Override
    public String decompilerVersion() {
        return GhidraDecompiler.GHIDRA_VERSION;
    }

    @Override
    public String decompile(Context context, File elf, String name, long address) throws IOException {
        return GhidraDecompiler.decompile(context, elf, name, address);
    }

    @Override
    public void showCfg(android.app.Activity activity, NativeFunctionInfo function,
                        @Nullable CfgSnapshot cfg) {
        NativeAnalyzer.Function legacy = toLegacy(function, cfg);
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host == null) return;
        host.showNativeCfgDialog(activity, legacy.displayName + " · CFG",
                CfgLegacyAdapter.fromFunction(legacy));
    }

    @Override
    public Intent soEditorIntent(Context context, File soFile, @Nullable String originalPath,
                                 long functionAddress, @Nullable String zipFilePath,
                                 @Nullable String zipEntryPath) {
        if (soFile == null) return null;
        io.github.abdurazaaqmohammed.re.api.ReHost host =
                io.github.abdurazaaqmohammed.re.api.ReHostHolder.host();
        if (host == null) return null;
        java.io.File origFile = originalPath != null ? new java.io.File(originalPath) : soFile;
        java.io.File zipFile = zipFilePath != null ? new java.io.File(zipFilePath) : null;
        return host.soEditorIntentForFile(soFile, origFile, zipFile, zipEntryPath,
                functionAddress);
    }

    /** Adapts the domain snapshot to the legacy analyzer model. */
    private static NativeAnalyzer.Function toLegacy(NativeFunctionInfo function,
                                                    @Nullable CfgSnapshot cfg) {
        NativeAnalyzer.Function legacy = new NativeAnalyzer.Function(
                function.address, function.size, function.rawName, function.displayName,
                function.exported, function.jni);
        legacy.instructionCount = function.instructionCount;
        if (cfg != null) {
            for (CfgBlock block : cfg.nodes) {
                NativeAnalyzer.BasicBlock legacyBlock = new NativeAnalyzer.BasicBlock(block.start);
                legacyBlock.end = block.end;
                for (DisasmLine line : block.instructions) {
                    legacyBlock.instructions.add(new DisasmInsn(line.address, line.size, line.text));
                }
                legacy.blocks.add(legacyBlock);
            }
        }
        return legacy;
    }
}
