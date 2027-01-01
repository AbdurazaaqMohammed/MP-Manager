package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import androidx.annotation.Nullable;

import com.google.android.material.tabs.TabLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.nativelib.ElfParser;
import io.github.abdurazaaqmohammed.re.api.Arm64Function;
import io.github.abdurazaaqmohammed.re.api.ArmFunctionDiscovery;
import io.github.abdurazaaqmohammed.re.api.DartAotParser;
import io.github.abdurazaaqmohammed.re.api.DartFunctionInfo;
import io.github.abdurazaaqmohammed.re.api.ElfStructureData;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * ELF loading, parsing and metadata bar for SOEditorActivity.
 * Extracted from SOEditorActivity. W-13 pass 3.
 */
final class SOEditorElfLoad {

    void loadElf(SOEditorActivity activity) {
        if (activity.loading) return;
        activity.loading = true;
        final File sourceFile = new File(activity.soPath);
        final int token = ++activity.structureTab.structureLoadToken;
        AppExecutors.io().execute(() -> {
            try {
                RandomAccessFile raf = new RandomAccessFile(sourceFile, "r");
                activity.elf = new ElfParser(raf);
                parseElf(activity, raf);
                raf.close();
                ElfStructureData.HeaderInfo header =
                        ReGatewayHolder.gateway().elfStructureService().readHeader(sourceFile);
                final ElfStructureData.HeaderInfo loadedHeader = header;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (token != activity.structureTab.structureLoadToken) return;
                    activity.structureTab.structureHeader = loadedHeader;
                    activity.structureTab.structureHeaderError = null;
                    onElfLoaded(activity);
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (token != activity.structureTab.structureLoadToken) return;
                    activity.loading = false;
                    activity.structureTab.structureHeaderError = msg;
                    if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) activity.renderStructureTab();
                    MpFeedback.show(activity, activity.getString(R.string.so_editor_error_parse) + ": " + msg, null);
                });
            }
        });
    }

    void parseElf(SOEditorActivity activity, RandomAccessFile raf) throws Exception {
        if (activity.elf == null) return;

        // Detect Dart/Flutter AOT from real snapshot symbols.
        activity.isDart = detectDart(activity);
        activity.isDartMode = activity.isDart;

        List<SOEditorActivity.FunctionEntry> funcs = new ArrayList<>();
        if (activity.isDart) {
            DartAotParser.ParseResult dartRes = DartAotParser.parse(raf, activity.elf);
            if (dartRes.supported && !dartRes.functions.isEmpty()) {
                for (DartFunctionInfo df : dartRes.functions) {
                    SOEditorActivity.FunctionEntry fe = new SOEditorActivity.FunctionEntry();
                    fe.name = df.displayName != null ? df.displayName : "";
                    fe.rawName = df.rawName != null ? df.rawName : "";
                    fe.demangledName = "";
                    fe.bindName = df.scope != null ? df.scope : "";
                    fe.va = df.va;
                    fe.size = df.size;
                    long off = activity.elf.addrToOffset(df.va);
                    fe.fileOffset = off >= 0 ? off : df.va;
                    fe.hasSymbol = !df.isAnonymous;
                    fe.isDart = true;
                    fe.isAnonymous = df.isAnonymous;
                    fe.isAnonymousClosure = df.isAnonymousClosure;
                    fe.library = df.libraryUri != null ? df.libraryUri : "";
                    funcs.add(fe);
                }
                activity.allFunctions = funcs;
                // Cache unique Dart pool strings now so the Strings tab skips re-parsing the snapshot.
                try {
                    if (dartRes.objectPool != null) {
                        activity.cachedDartStrings = dartRes.objectPool.allStrings();
                    }
                } catch (Exception ignored) {
                    activity.cachedDartStrings = null;
                }
                return;
            }
            // Fall back to native ARM64 discovery when the snapshot hash is unsupported.
            activity.isDartMode = false;
            final String dartErr = dartRes.errorMessage;
            if (dartErr != null && !dartErr.isEmpty()) {
                activity.runOnUiThread(() -> MpFeedback.show(activity, dartErr, null));
            }
        }

        // Use the ARM64 Disassembler discovery path so SO editor rows and
        // function detail code use the same functions, names and addresses.
        boolean readableNames = activity.soEditorReadableNamesPref();
        List<Arm64Function> discovered = ArmFunctionDiscovery.discover(raf, activity.elf);
        for (Arm64Function af : discovered) {
            SOEditorActivity.FunctionEntry fe = new SOEditorActivity.FunctionEntry();
            fe.rawName = af.name != null ? af.name : "";
            fe.demangledName = af.demangledName != null ? af.demangledName : "";
            boolean hasDemangled = !fe.demangledName.isEmpty()
                    && !fe.demangledName.equals(fe.rawName);
            fe.name = (readableNames && hasDemangled) ? fe.demangledName : fe.rawName;
            if (fe.name == null || fe.name.isEmpty()) fe.name = fe.rawName;
            fe.bindName = af.bindName != null ? af.bindName : "";
            fe.va = af.vaddr;
            fe.size = af.size;
            fe.fileOffset = af.fileOffset;
            fe.hasSymbol = af.hasSymbol;
            fe.isArm32 = af.isArm32;
            fe.isThumb = af.isThumb;
            fe.isPltStub = af.isPltStub;
            fe.isPLT = af.isPltStub;
            fe.isDart = activity.isDart;
            fe.isAnonymous = !fe.hasSymbol;
            fe.library = "";
            funcs.add(fe);
        }
        activity.allFunctions = funcs;
    }

    boolean detectDart(SOEditorActivity activity) throws IOException {
        if (activity.elf == null) return false;
        boolean hasData = false;
        boolean hasInstructions = false;
        for (ElfParser.Symbol s : activity.elf.symbols(".dynsym")) {
            if ("_kDartIsolateSnapshotData".equals(s.name)) hasData = true;
            if ("_kDartIsolateSnapshotInstructions".equals(s.name)) hasInstructions = true;
        }
        if (hasData && hasInstructions) return true;
        boolean hasVmData = false;
        boolean hasVmInstructions = false;
        for (ElfParser.Symbol s : activity.elf.symbols(".dynsym")) {
            if ("_kDartVmSnapshotData".equals(s.name)) hasVmData = true;
            if ("_kDartVmSnapshotInstructions".equals(s.name)) hasVmInstructions = true;
        }
        return hasData && hasInstructions || hasVmData && hasVmInstructions;
    }

    void onElfLoaded(SOEditorActivity activity) {
        activity.loading = false;
        activity.loaded = true;
        buildMetadataBar(activity);
        if (activity.currentTab == SOEditorActivity.TAB_STRUCTURE) {
            activity.renderStructureTab();
        } else if (activity.currentTab == SOEditorActivity.TAB_FUNCTIONS) {
            if (activity.searchInput != null) {
                activity.searchInput.setHint(R.string.so_editor_search_hint);
            }
            activity.rebuildFunctionList();
        }
        activity.updateSaveButtonState();
        if (activity.pendingFunctionAddress >= 0L) {
            long targetVa = activity.pendingFunctionAddress;
            activity.pendingFunctionAddress = -1L;
            TabLayout.Tab fnTab = activity.tabLayout != null ? activity.tabLayout.getTabAt(SOEditorActivity.TAB_FUNCTIONS) : null;
            if (fnTab != null) fnTab.select();
            SOEditorActivity.FunctionEntry match = findFunctionByAddress(activity, targetVa);
            if (match != null) {
                activity.openFunctionDetail(match, FunctionDetailActivity.TAB_DISASSEMBLY, false);
            }
        }
    }

    @Nullable
    SOEditorActivity.FunctionEntry findFunctionByAddress(SOEditorActivity activity, long targetVa) {
        if (activity.allFunctions == null || activity.allFunctions.isEmpty()) return null;
        long normalized = targetVa & ~1L;
        SOEditorActivity.FunctionEntry containing = null;
        for (SOEditorActivity.FunctionEntry fe : activity.allFunctions) {
            if (fe == null) continue;
            if (fe.va == targetVa || (fe.isThumb && fe.va == normalized)) {
                return fe;
            }
            if (containing == null && fe.size > 0
                    && targetVa >= fe.va && targetVa < fe.va + fe.size) {
                containing = fe;
            }
        }
        return containing;
    }

    void buildMetadataBar(SOEditorActivity activity) {
        if (activity.structureTab.structureHeader != null) {
            activity.metadataBar.setText(activity.structureTab.structureHeader.metaStrip());
            return;
        }
        if (activity.elf == null) {
            activity.metadataBar.setText("");
            return;
        }
        String arch = ElfParser.machineName(activity.elf.machine);
        String elfClass = activity.elf.is64 ? activity.getString(R.string.so_editor_class_elf64)
                : activity.getString(R.string.so_editor_class_elf32);
        String endian = activity.getString(R.string.so_editor_endian_little);
        String type;
        switch (activity.elf.elfType) {
            case 1: type = activity.getString(R.string.so_editor_type_rel); break;
            case 2: type = activity.getString(R.string.so_editor_type_exec); break;
            case 3: type = activity.getString(R.string.so_editor_type_dyn); break;
            case 4: type = activity.getString(R.string.so_editor_type_core); break;
            default: type = activity.getString(R.string.so_editor_type_unknown); break;
        }
        activity.metadataBar.setText(String.format(Locale.US, "%s · %s · %s · %s",
                arch, elfClass, endian, type));
    }
}
