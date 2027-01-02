// LogInjector per-DEX processing, pool writing, outcome aggregation and helper redo. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.reandroid.apk.APKLogger;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.github.abdu.re.api.ReGatewayHolder;
import io.github.abdu.util.io.TransferControl;

public final class LogInjectDexPoolOps {
    public static LogInjector.DexOutcome processDex(String entry, int dexIndex, int dexSlot, byte[] origBytes,
                                         LogInjector.DexContext context) throws Exception {
        LogInjector.Options opts = context.opts();
        TransferControl control = context.control();
        LogInjector.DexOutcome outcome = new LogInjector.DexOutcome(entry, dexIndex, dexSlot);
        DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), origBytes);
        int api = ReGatewayHolder.gateway().dexSanitizeService().detectDexApi(origBytes, Math.min(8, origBytes.length));

        Set<String> descriptors = null;
        if (context.reuseSelection()) {
            descriptors = context.reusableScan().descriptorsByEntry.get(entry);
        }
        if (descriptors == null) {
            descriptors = new LinkedHashSet<>();
            boolean mayReferenceHelper = LogEligibilityOps.dexMayReferenceHelper(dex);
            Set<? extends ClassDef> allClasses = dex.getClasses();
            int totalClasses = allClasses.size();
            int scannedClasses = 0;
            for (ClassDef classDef : allClasses) {
                scannedClasses++;
                if (LogEligibilityOps.shouldConsiderClass(classDef, opts)
                        && LogEligibilityOps.countEligibleMethods(classDef, opts, mayReferenceHelper) > 0) {
                    descriptors.add(classDef.getType());
                }
                if (scannedClasses % 100 == 0) {
                    context.tracker().selection(dexSlot, scannedClasses, totalClasses);
                }
            }
            context.tracker().selection(dexSlot, totalClasses, totalClasses);
        }
        if (descriptors.isEmpty()) {
            context.tracker().dexDone(dexSlot);
            return outcome;
        }
        outcome.candidates = descriptors.size();

        Map<String, ClassDef> rewritten = new LinkedHashMap<>();
        List<ClassDef> candidates = new ArrayList<>();
        for (ClassDef classDef : dex.getClasses()) {
            if (descriptors.contains(classDef.getType())) candidates.add(classDef);
        }
        List<LogInjector.ClassPatch> classPatches = LogPatchPoolOps.patchCandidates(candidates, opts, control,
                context.innerPatchThreads());
        int patchedCandidates = 0;
        for (int i = 0; i < candidates.size(); i++) {
            ClassDef classDef = candidates.get(i);
            LogInjector.ClassPatch classPatch = classPatches.get(i);
            LogInjector.Patch patch = classPatch.patch();
            outcome.methods += patch.methods();
            outcome.returns += patch.returns();
            outcome.fields += patch.fields();
            outcome.touched += patch.touchedMethods();
            for (String reason : patch.skipped()) {
                outcome.skippedLogs.add("skipped " + classDef.getType() + " " + reason);
            }
            if (classPatch.rewritten() != classDef) {
                rewritten.put(classDef.getType(), classPatch.rewritten());
            }
            patchedCandidates++;
            context.tracker().patch(dexSlot, patchedCandidates, descriptors.size());
        }
        if (rewritten.isEmpty()) {
            context.tracker().dexDone(dexSlot);
            return outcome;
        }

        LogSupportOps.checkCancelled(control);
        context.tracker().assembleStart(dexSlot);
        boolean claim = context.helperSlot().claim();
        byte[] merged;
        try {
            merged = writeDexPool(dex, rewritten, api, claim, context.helperClass(), opts);
        } catch (RuntimeException e) {
            if (claim) context.helperSlot().release();
            if (!LogDexEntryOps.isBranchOffsetOverflow(e)) throw e;
            outcome.overflowPreserved = true;
            context.tracker().dexDone(dexSlot);
            return outcome;
        }
        File mergedFile = new File(context.workDir(), "dex_" + dexIndex + ".merged");
        LogSupportOps.writeBytes(mergedFile, merged);
        outcome.mergedFile = mergedFile;
        outcome.poolSucceeded = true;
        outcome.rewrittenClasses = rewritten.size();
        if (claim) context.helperSlot().emitted();
        if (context.successSeq().getAndIncrement() == 0) {
            outcome.retainedDex = dex;
            outcome.retainedRewritten = rewritten;
            outcome.retainedApi = api;
        }
        context.tracker().dexDone(dexSlot);
        return outcome;
    }

    /** Interns one DEX into a fresh pool and writes it using the shared helper ClassDef. */
    public static byte[] writeDexPool(DexBackedDexFile dex, Map<String, ClassDef> rewritten,
                                       int api, boolean withHelper, ClassDef helperClass,
                                       LogInjector.Options opts) throws IOException {
        DexPool pool = new DexPool(Opcodes.forApi(api));
        for (ClassDef classDef : dex.getClasses()) {
            ClassDef replacement = rewritten.get(classDef.getType());
            pool.internClass(replacement != null ? replacement : classDef);
        }
        if (withHelper) pool.internClass(helperClass != null ? helperClass : LogHelperOps.buildHelper(opts));
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return Arrays.copyOf(store.getData(), store.getSize());
    }

    public static void aggregateOutcome(LogInjector.DexOutcome outcome, LogInjector.Result result,
                                         Map<String, File> replacements, APKLogger logger,
                                         int totalDexes) {
        if (outcome.candidates > 0) {
            LogSupportOps.log(logger, "dex " + outcome.dexIndex + "/" + totalDexes
                    + ": scanning " + outcome.candidates + " classes");
        }
        result.methodsSkipped += outcome.skippedLogs.size();
        for (String line : outcome.skippedLogs) LogSupportOps.log(logger, line);
        if (outcome.overflowPreserved) {
            result.methodsSkipped += outcome.touched;
            logOverflowPreserved(outcome, logger);
            return;
        }
        if (outcome.poolSucceeded) aggregateSuccess(outcome, result, replacements, logger);
    }

    public static void aggregateSuccess(LogInjector.DexOutcome outcome, LogInjector.Result result,
                                         Map<String, File> replacements, APKLogger logger) {
        replacements.put(outcome.entry, outcome.mergedFile);
        result.dexFilesPatched++;
        result.classesPatched += outcome.rewrittenClasses;
        result.methodsPatched += outcome.methods;
        result.returnSites += outcome.returns;
        result.fieldSites += outcome.fields;
        LogSupportOps.log(logger, "dex " + outcome.dexIndex + ": injected " + outcome.methods
                + " methods in " + outcome.rewrittenClasses + " classes"
                + (outcome.returns > 0 ? ", " + outcome.returns + " return sites" : "")
                + (outcome.fields > 0 ? ", " + outcome.fields + " field sites" : ""));
    }

    public static void logOverflowPreserved(LogInjector.DexOutcome outcome, APKLogger logger) {
        LogSupportOps.log(logger, "skipped " + outcome.entry + ": DEX serialization exceeds a signed 16-bit "
                + "branch offset; preserved original DEX, " + outcome.touched
                + " additional methods skipped");
    }

    /** Removes a counted replacement after its pool write overflowed on redo. */
    public static void dropReplacement(LogInjector.DexOutcome outcome, LogInjector.Result result,
                                        Map<String, File> replacements, APKLogger logger) {
        if (replacements.remove(outcome.entry) == null) return;
        result.dexFilesPatched--;
        result.classesPatched -= outcome.rewrittenClasses;
        result.methodsPatched -= outcome.methods;
        result.returnSites -= outcome.returns;
        result.fieldSites -= outcome.fields;
        result.methodsSkipped += outcome.touched;
        logOverflowPreserved(outcome, logger);
    }

    /**
     * Safety net for the helper claim: if the claiming DEX overflowed after
     * every other DEX already succeeded without the helper, rewrite a
     * successful DEX with the helper, then reprocess further successes in
     * entry order until one hosts it. Aborts the run when none can.
     */
    public static void emitHelperWithRedo(List<LogInjector.DexOutcome> outcomes,
                                           Map<String, FileHeader> headers, ZipFile zip,
                                           LogInjector.Result result, Map<String, File> replacements,
                                           APKLogger logger, LogInjector.DexContext context) throws Exception {
        for (LogInjector.DexOutcome outcome : outcomes) {
            if (outcome.retainedRewritten == null) continue;
            LogSupportOps.checkCancelled(context.control());
            try {
                byte[] merged = writeDexPool(outcome.retainedDex, outcome.retainedRewritten,
                        outcome.retainedApi, true, context.helperClass(), context.opts());
                LogSupportOps.writeBytes(outcome.mergedFile, merged);
                context.helperSlot().emitted();
                return;
            } catch (RuntimeException e) {
                if (!LogDexEntryOps.isBranchOffsetOverflow(e)) throw e;
                outcome.retainedRewritten = null;
                dropReplacement(outcome, result, replacements, logger);
                break;
            }
        }
        for (LogInjector.DexOutcome outcome : outcomes) {
            if (context.helperSlot().isEmitted()) return;
            if (!outcome.poolSucceeded || !replacements.containsKey(outcome.entry)) continue;
            LogSupportOps.checkCancelled(context.control());
            dropReplacement(outcome, result, replacements, logger);
            byte[] bytes = LogDexEntryOps.readDex(zip, headers.get(outcome.entry));
            LogInjector.DexOutcome fresh = processDex(outcome.entry, outcome.dexIndex, outcome.dexSlot,
                    bytes, context);
            if (fresh.poolSucceeded) {
                aggregateSuccess(fresh, result, replacements, logger);
            } else if (fresh.overflowPreserved) {
                result.methodsSkipped += fresh.touched;
                logOverflowPreserved(fresh, logger);
            }
        }
        if (!context.helperSlot().isEmitted()) {
            throw new IOException("No DEX file could host the log helper class "
                    + "after branch-offset overflow");
        }
    }

}
