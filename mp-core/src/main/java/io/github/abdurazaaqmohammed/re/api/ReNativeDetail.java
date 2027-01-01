package io.github.abdurazaaqmohammed.re.api;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;

import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.NativeFunctionInfo;

/**
 * Domain-boundary port for the native RE function-detail surface. Host
 * screens pass domain data and receive plain text, dialogs, or intents. The
 * engine models ({@code re.disasm}, {@code re.pseudocode},
 * {@code re.decompile}, {@code re.cfg}) stay behind this interface.
 *
 * <p>Implementations live under {@code re.impl} and are bound through
 * {@link ReNativeDetailHolder}. Unbound callers get the default
 * implementation, so call sites work without wiring.</p>
 */
public interface ReNativeDetail {

    /**
     * Runs the one-time Capstone/Ghidra consent gate for the native RE hub
     * entry. Decline, cancel, and failure all run {@code proceed}. The host
     * screen supplies {@code ui} so the consent prompt and feedback stay on
     * the UI side.
     */
    void ensureLibrariesAtEntry(android.app.Activity activity, Runnable proceed,
                                EntryUi ui);

    /** Renders the disassembly text with basic-block labels for the function. */
    String renderDisassembly(NativeFunctionInfo function, @Nullable CfgSnapshot cfg);

    /** Renders the structural pseudocode text for the function. */
    String renderPseudocode(NativeFunctionInfo function, @Nullable CfgSnapshot cfg);

    /** True when the Ghidra decompiler core is loaded and supports the file. */
    boolean canDecompile(@Nullable File elf);

    /** Version label of the decompiler core shown in the dialog note. */
    String decompilerVersion();

    /**
     * Decompiles one function by address. Blocks; call from a worker thread.
     *
     * @throws IOException when the ELF or the language specs cannot be read.
     */
    String decompile(Context context, File elf, String name, long address) throws IOException;

    /** Shows the control-flow graph dialog for the function. */
    void showCfg(android.app.Activity activity, NativeFunctionInfo function,
                 @Nullable CfgSnapshot cfg);

    /**
     * Intent opening the SO editor at {@code functionAddress}, or null when
     * {@code soFile} is null. Carries the write-back extras of the hub
     * ({@code zipFilePath}, {@code zf}, {@code zipEntryPath}).
     */
    @Nullable
    Intent soEditorIntent(Context context, File soFile, @Nullable String originalPath,
                          long functionAddress, @Nullable String zipFilePath,
                          @Nullable String zipEntryPath);

    /**
     * Display callbacks supplied by the host screen. Keeps the entry gate
     * decision logic in re/ while the consent prompt and feedback live on
     * the UI side (re/ must not import ui.*).
     */
    interface EntryUi {
        /** Shows the consent prompt; onAccept starts the download, onDecline cancels. */
        void showConsent(String sizeLabel, Runnable onAccept, Runnable onDecline);

        /** Shows the anchored feedback message. */
        void feedback(CharSequence message);
    }
}
