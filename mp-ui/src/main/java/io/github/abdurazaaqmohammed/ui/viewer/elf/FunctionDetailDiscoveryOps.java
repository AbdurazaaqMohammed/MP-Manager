package io.github.abdurazaaqmohammed.ui.viewer.elf;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.CfgSnapshot;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DartMetadata;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.DisasmLine;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ElfProbeInfo;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.FunctionCode;
import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;


import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmFunction;

/**
 * Shared discovery and decode for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 4.
 */
final class FunctionDetailDiscoveryOps {

    static void startAnalysis(FunctionDetailActivity activity) {
        if (activity.analyzing) return;
        activity.analyzing = true;
        activity.analysisFailed = false;
        activity.analysisError = null;
        activity.currentFunction = null;
        activity.instructions.clear();
        activity.insnModel.clear();
        activity.currentCfg = FunctionDetailActivity.port().emptyCfg();
        activity.widgetCfg = null;
        activity.renderedInstructionRows.clear();
        activity.renderCurrentTab();

        final String path = activity.soPath;
        final long requestedVa = activity.functionVa;
        AppExecutors.io().execute(() -> {
            final List<ArmFunction> found = new ArrayList<>();
            final Map<Long, ArmFunction> foundByVa = new HashMap<>();
            ArmFunction selected = null;
            List<ArmInstruction> decoded = new ArrayList<>();
            List<DisasmLine> model = new ArrayList<>();
            CfgSnapshot cfg = FunctionDetailActivity.port().emptyCfg();
            CfgGraph nextWidgetCfg = null;
            int consumedBytes = 0;
            boolean arm64 = true;
            boolean supported = true;
            String error = null;
            try {
                File sourceFile = new File(path);
                ElfProbeInfo probe = FunctionDetailActivity.port().probeElf(sourceFile);
                arm64 = probe.arm64;
                supported = probe.supported;
                long normalized = FunctionDetailActivity.port().normalizeSymbolAddress(requestedVa, arm64);
                // Fast path: when opening a Dart function (or any function with known offset/size),
                // skip the slow full-binary function discovery scan so disassembly opens instantly.
                if (activity.functionIsDart && activity.functionOffset >= 0 && activity.functionSize > 0) {
                    selected = buildFallbackFunction(activity, normalized, arm64);
                } else {
                    List<ArmFunction> discovered = FunctionDetailActivity.port().discoverFunctions(sourceFile);
                    if (discovered != null) found.addAll(discovered);
                    for (ArmFunction f : found) foundByVa.put(f.vaddr, f);
                    selected = foundByVa.get(normalized);
                    if (selected == null) selected = buildFallbackFunction(activity, normalized, arm64);
                    if (selected == null && !found.isEmpty()) {
                        selected = FunctionDetailActivity.port().findFunctionForAddress(found, normalized);
                    }
                }
                if (selected != null) {
                    if (!foundByVa.containsKey(selected.vaddr)) {
                        found.add(selected);
                        Collections.sort(found, Comparator.comparingLong(f -> f.vaddr));
                        foundByVa.put(selected.vaddr, selected);
                    }
                    if (supported) {
                        FunctionCode code = FunctionDetailActivity.port().decodeFunction(sourceFile, selected, arm64);
                        decoded = new ArrayList<>(code.instructions);
                        consumedBytes = code.consumedBytes;
                        model = new ArrayList<>(code.model);
                        cfg = FunctionDetailActivity.port().buildCfg(selected.vaddr, model);
                        nextWidgetCfg = toWidgetCfg(selected.vaddr, model);
                    }
                }
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }

            if (activity.functionIsDart && activity.soPath != null) {
                File soFile = new File(activity.soPath);
                String dartKey = activity.soPath + ":" + soFile.length() + ":" + soFile.lastModified();
                List<Map<Long, String>> cached = activity.DART_CACHE.get(dartKey);
                if (cached == null) {
                    DartMetadata dm = FunctionDetailActivity.port().loadDartMetadata(soFile);
                    if (dm != null && dm.supported) {
                        activity.DART_CACHE.put(dartKey, cached = Arrays.asList(
                                Collections.unmodifiableMap(new HashMap<>(dm.poolAnnotations)),
                                Collections.unmodifiableMap(new HashMap<>(dm.functionNames))));
                    }
                }
                if (cached != null) { activity.dartPoolNotes = cached.get(0); activity.dartFuncNames = cached.get(1); }
            }
            final List<ArmFunction> finalFound = found;
            final Map<Long, ArmFunction> finalByVa = foundByVa;
            final ArmFunction finalSelected = selected;
            final List<ArmInstruction> finalDecoded = decoded;
            final List<DisasmLine> finalModel = model;
            final CfgSnapshot finalCfg = cfg;
            final CfgGraph finalWidgetCfg = nextWidgetCfg;
            final int finalConsumed = consumedBytes;
            final boolean finalArm64 = arm64;
            final boolean finalSupported = supported;
            final String finalError = error;

            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                activity.analyzing = false;
                activity.allFunctions.clear();
                activity.allFunctions.addAll(finalFound);
                activity.functionByVa.clear();
                activity.functionByVa.putAll(finalByVa);
                activity.isArm64 = finalArm64;
                activity.supportedElf = finalSupported;
                if (finalError != null) {
                    activity.analysisFailed = true;
                    activity.analysisError = finalError;
                    activity.currentFunction = null;
                    activity.updateToolbarSubtitle();
                    activity.updateBottomBar();
                    activity.renderCurrentTab();
                    return;
                }
                if (finalSelected != null) {
                    applyFunction(activity, finalSelected);
                    activity.instructions.clear();
                    activity.instructions.addAll(finalDecoded);
                    activity.insnModel.clear();
                    activity.insnModel.addAll(finalModel);
                    activity.currentCfg = finalCfg;
                    activity.widgetCfg = finalWidgetCfg;
                    activity.loadedBytes = finalConsumed;
                    activity.visibleInstructionCount = Math.min(FunctionDetailActivity.INSTRUCTION_PAGE_SIZE, activity.instructions.size());
                    activity.updateToolbarSubtitle();
                }
                activity.updateBottomBar();
                activity.renderCurrentTab();
            });
        });
    }

    static ArmFunction buildFallbackFunction(FunctionDetailActivity activity, long normalizedVa, boolean arm64) {
        if (activity.functionOffset < 0 && activity.functionSize <= 0) return null;
        String raw = activity.functionRawName != null && !activity.functionRawName.isEmpty()
                ? activity.functionRawName : activity.functionName;
        String name = raw != null && !raw.isEmpty() ? raw : "sub_" + Long.toHexString(normalizedVa);
        String demangled = activity.functionName != null && !activity.functionName.isEmpty() ? activity.functionName : name;
        String bind = activity.functionBind != null && !activity.functionBind.isEmpty() ? activity.functionBind : "LOCAL";
        return new ArmFunction(name, demangled, normalizedVa, activity.functionOffset, activity.functionSize,
                bind, "GLOBAL".equals(bind), !arm64 || activity.functionArm32, activity.functionThumb,
                activity.functionHasSymbol, false);
    }

    static void loadFunctionCode(FunctionDetailActivity activity, ArmFunction target) {
        final int token = ++activity.loadToken;
        activity.instructionsLoading = true;
        activity.loadError = null;
        activity.instructions.clear();
        activity.insnModel.clear();
        activity.currentCfg = FunctionDetailActivity.port().emptyCfg();
        activity.widgetCfg = null;
        activity.loadedBytes = 0;
        activity.visibleInstructionCount = 0;
        activity.renderedInstructionRows.clear();
        activity.renderCurrentTab();

        final String path = activity.soPath;
        final boolean arm64 = activity.isArm64;
        final boolean supported = activity.supportedElf;
        AppExecutors.io().execute(() -> {
            List<ArmInstruction> decoded = new ArrayList<>();
            List<DisasmLine> model = new ArrayList<>();
            CfgSnapshot cfg = FunctionDetailActivity.port().emptyCfg();
            CfgGraph nextWidgetCfg = null;
            int consumedBytes = 0;
            String error = null;
            if (supported && path != null) {
                try {
                    FunctionCode code = FunctionDetailActivity.port().decodeFunction(new File(path), target, arm64);
                    decoded = new ArrayList<>(code.instructions);
                    model = new ArrayList<>(code.model);
                    consumedBytes = code.consumedBytes;
                    cfg = FunctionDetailActivity.port().buildCfg(target.vaddr, model);
                    nextWidgetCfg = toWidgetCfg(target.vaddr, model);
                } catch (Exception e) {
                    error = Exceptions.briefMessage(e);
                }
            }
            final List<ArmInstruction> finalDecoded = decoded;
            final List<DisasmLine> finalModel = model;
            final CfgSnapshot finalCfg = cfg;
            final CfgGraph finalWidgetCfg = nextWidgetCfg;
            final int finalConsumed = consumedBytes;
            final String finalError = error;

            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (token != activity.loadToken) return;
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (activity.currentFunction == null || activity.currentFunction.vaddr != target.vaddr) return;
                activity.instructionsLoading = false;
                activity.loadError = finalError;
                activity.instructions.clear();
                activity.instructions.addAll(finalDecoded);
                activity.insnModel.clear();
                activity.insnModel.addAll(finalModel);
                activity.currentCfg = finalCfg;
                activity.widgetCfg = finalWidgetCfg;
                activity.loadedBytes = finalConsumed;
                activity.visibleInstructionCount = Math.min(FunctionDetailActivity.INSTRUCTION_PAGE_SIZE, activity.instructions.size());
                activity.updateBottomBar();
                activity.renderCurrentTab();
            });
        });
    }

    static void loadMoreCode(FunctionDetailActivity activity) {
        if (activity.currentFunction == null || activity.instructionsLoading || !activity.supportedElf) return;
        final ArmFunction target = activity.currentFunction;
        long remaining = target.size - activity.loadedBytes;
        if (remaining <= 0 || target.fileOffset < 0) return;
        final long startOffset = target.fileOffset + activity.loadedBytes;
        final long startVaddr = target.vaddr + activity.loadedBytes;
        final boolean thumbMode = !activity.isArm64 && target.isThumb;
        int align = thumbMode ? 2 : 4;
        int numBytes = (int) Math.min(remaining, FunctionDetailActivity.port().defaultMaxDisasmBytes());
        numBytes = (numBytes / align) * align;
        if (numBytes <= 0) return;
        final int finalNumBytes = numBytes;
        final boolean isLastChunk = (activity.loadedBytes + numBytes >= target.size);
        activity.instructionsLoading = true;
        activity.renderCurrentTab();
        final int token = ++activity.loadToken;
        AppExecutors.io().execute(() -> {
            List<ArmInstruction> extra = new ArrayList<>();
            List<DisasmLine> model = new ArrayList<>();
            CfgSnapshot cfg = FunctionDetailActivity.port().emptyCfg();
            CfgGraph nextWidgetCfg = null;
            int consumedBytes = 0;
            String error = null;
            try {
                FunctionCode chunk = FunctionDetailActivity.port().decodeChunk(new File(activity.soPath), startOffset, startVaddr,
                        finalNumBytes, activity.isArm64, thumbMode, isLastChunk);
                extra = new ArrayList<>(chunk.instructions);
                consumedBytes = chunk.consumedBytes;
                List<ArmInstruction> merged = new ArrayList<>(activity.instructions);
                merged.addAll(extra);
                model = FunctionDetailActivity.port().buildDisasmModel(merged);
                cfg = FunctionDetailActivity.port().buildCfg(target.vaddr, model);
                nextWidgetCfg = toWidgetCfg(target.vaddr, model);
            } catch (Exception e) {
                error = Exceptions.briefMessage(e);
            }
            final List<ArmInstruction> finalExtra = extra;
            final List<DisasmLine> finalModel = model;
            final CfgSnapshot finalCfg = cfg;
            final CfgGraph finalWidgetCfg = nextWidgetCfg;
            final int finalConsumed = consumedBytes;
            final String finalError = error;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (token != activity.loadToken) return;
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (activity.currentFunction == null || activity.currentFunction.vaddr != target.vaddr) return;
                activity.instructionsLoading = false;
                activity.loadError = finalError;
                activity.instructions.addAll(finalExtra);
                activity.loadedBytes += finalConsumed;
                activity.insnModel.clear();
                activity.insnModel.addAll(finalModel);
                activity.currentCfg = finalCfg;
                activity.widgetCfg = finalWidgetCfg;
                if (activity.visibleInstructionCount == 0) {
                    activity.visibleInstructionCount = Math.min(FunctionDetailActivity.INSTRUCTION_PAGE_SIZE, activity.instructions.size());
                }
                activity.updateBottomBar();
                activity.renderCurrentTab();
            });
        });
    }

    static void applyFunction(FunctionDetailActivity activity, ArmFunction f) {
        activity.currentFunction = f;
        activity.functionVa = f.vaddr;
        activity.functionName = f.getDisplayName();
        activity.functionRawName = f.name;
        activity.functionSize = f.size;
        activity.functionOffset = f.fileOffset;
        activity.functionBind = f.bindName;
        activity.functionArm32 = f.isArm32;
        activity.functionThumb = f.isThumb;
        activity.functionHasSymbol = f.hasSymbol;
        activity.visibleInstructionCount = 0;
        activity.pendingScrollVa = -1;
        activity.updateToolbarSubtitle();
    }

    static CfgGraph toWidgetCfg(long baseAddress, List<DisasmLine> model) {
        List<DisasmInsn> legacy = new ArrayList<>(model.size());
        for (DisasmLine line : model) {
            legacy.add(new DisasmInsn(line.address, line.size, line.text));
        }
        return CfgGraph.fromInstructions(baseAddress, legacy);
    }

    static ArmFunction findFunction(FunctionDetailActivity activity, long va) {
        long normalized = FunctionDetailActivity.port().normalizeSymbolAddress(va, activity.isArm64);
        ArmFunction exact = activity.functionByVa.get(normalized);
        if (exact != null) return exact;
        exact = FunctionDetailActivity.port().findExactFunction(activity.allFunctions, normalized);
        if (exact != null) return exact;
        return FunctionDetailActivity.port().findContainingFunction(activity.allFunctions, normalized);
    }

    static int findInstructionIndex(FunctionDetailActivity activity, long va) {
        long normalized = FunctionDetailActivity.port().normalizeSymbolAddress(va, activity.isArm64);
        for (int i = 0; i < activity.instructions.size(); i++) {
            if (activity.instructions.get(i).address == normalized) return i;
        }
        return -1;
    }

    static String getDisplayName(FunctionDetailActivity activity) {
        if (activity.currentFunction != null) {
            String name = activity.currentFunction.getDisplayName();
            if (name != null && !name.isEmpty()) return name;
        }
        return activity.functionName != null ? activity.functionName : "";
    }
}
