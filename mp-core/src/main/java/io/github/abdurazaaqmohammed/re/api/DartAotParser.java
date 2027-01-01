package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.dart.DartInstructionsTable;
import io.github.abdurazaaqmohammed.re.dart.DartNaming;
import io.github.abdurazaaqmohammed.re.dart.DartProfile;
import io.github.abdurazaaqmohammed.re.dart.DartSnapshotHeader;
import io.github.abdurazaaqmohammed.re.dart.DartClusterParser;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.nativelib.ElfParser;

/**
 * Public entry point for pure-static Dart AOT snapshot function extraction.
 */
public final class DartAotParser {

    public static final class ParseResult {
        public final boolean isDartSnapshot;
        public final boolean supported;
        public final String dartVersion;
        public final String snapshotHash;
        public final String errorMessage;
        public final List<DartFunctionInfo> functions;
        public final DartObjectPool objectPool;

        public ParseResult(boolean isDartSnapshot, boolean supported, String dartVersion,
                           String snapshotHash, String errorMessage, List<DartFunctionInfo> functions) {
            this(isDartSnapshot, supported, dartVersion, snapshotHash, errorMessage, functions, null);
        }

        public ParseResult(boolean isDartSnapshot, boolean supported, String dartVersion,
                           String snapshotHash, String errorMessage, List<DartFunctionInfo> functions,
                           DartObjectPool objectPool) {
            this.isDartSnapshot = isDartSnapshot;
            this.supported = supported;
            this.dartVersion = dartVersion != null ? dartVersion : "";
            this.snapshotHash = snapshotHash != null ? snapshotHash : "";
            this.errorMessage = errorMessage != null ? errorMessage : "";
            this.functions = functions != null ? functions : Collections.emptyList();
            this.objectPool = objectPool;
        }
    }

    private DartAotParser() {}

    public static ParseResult parse(RandomAccessFile raf, ElfParser elf) {
        if (raf == null || elf == null) {
            return new ParseResult(false, false, "", "", "ELF not loaded", null);
        }
        try {
            ElfParser.Symbol isoDataSym = null, isoInstrSym = null;
            ElfParser.Symbol vmDataSym = null, vmInstrSym = null;
            ElfParser.Symbol unifiedDataSym = null, unifiedTextSym = null;
            for (ElfParser.Symbol s : elf.symbols(".dynsym")) {
                if ("_kDartIsolateSnapshotData".equals(s.name)) isoDataSym = s;
                else if ("_kDartIsolateSnapshotInstructions".equals(s.name)) isoInstrSym = s;
                else if ("_kDartVmSnapshotData".equals(s.name)) vmDataSym = s;
                else if ("_kDartVmSnapshotInstructions".equals(s.name)) vmInstrSym = s;
                else if ("_kDartSnapshotData".equals(s.name)) unifiedDataSym = s;
                else if ("_kDartSnapshotText".equals(s.name)) unifiedTextSym = s;
            }
            if (isoDataSym == null && unifiedDataSym != null) isoDataSym = unifiedDataSym;
            if (isoInstrSym == null && unifiedTextSym != null) isoInstrSym = unifiedTextSym;
            if (isoDataSym == null || isoInstrSym == null) {
                return new ParseResult(false, false, "", "", "No Dart isolate snapshot symbols", null);
            }

            byte[] isoData = readSymbolBytes(raf, elf, isoDataSym);
            byte[] isoInstr = readSymbolBytes(raf, elf, isoInstrSym);
            DartSnapshotHeader isoHeader = DartSnapshotHeader.parse(isoData);
            DartProfile profile = DartProfile.forSnapshotHash(isoHeader.hash);
            if (profile == null) {
                String det = DartProfile.versionForHash(isoHeader.hash);
                String msg = det.isEmpty()
                        ? "Unsupported Dart snapshot hash: " + isoHeader.hash
                        : "Dart " + det + " detected (hash " + isoHeader.hash + "), full cluster profile pending";
                return new ParseResult(true, false, det, isoHeader.hash, msg, null);
            }

            DartSnapshotHeader.CodeRegion isoCodeRegion = DartSnapshotHeader.parseCodeRegion(isoInstr, profile);
            long isoCodeVa = isoInstrSym.value;

            // Parse VM snapshot first so base-object strings (ref < numBaseObjects) resolve.
            DartClusterParser.Result vmCluster = null;
            DartSnapshotHeader vmHeader = null;
            DartSnapshotHeader.CodeRegion vmCodeRegion = null;
            byte[] vmData = null;
            if (vmDataSym != null && vmInstrSym != null) {
                try {
                    vmData = readSymbolBytes(raf, elf, vmDataSym);
                    byte[] vmInstr = readSymbolBytes(raf, elf, vmInstrSym);
                    vmHeader = DartSnapshotHeader.parse(vmData);
                    vmCodeRegion = DartSnapshotHeader.parseCodeRegion(vmInstr, profile);
                    vmCluster = DartClusterParser.parse(vmData, vmHeader.headerEnd, profile, true);
                } catch (Exception ignored) {
                    vmCluster = null;
                }
            }
            Map<Integer, String> vmStrings = (vmCluster != null) ? vmCluster.strings : Collections.emptyMap();

            DartClusterParser.Result isoCluster = DartClusterParser.parse(isoData, isoHeader.headerEnd, profile, false);
            DartInstructionsTable instrTable = DartInstructionsTable.parse(
                    isoData, isoCluster.instructionTableDataOffset, profile, isoHeader);
            List<DartInstructionsTable.CodeRange> isoRanges = instrTable.resolveCodeRanges(
                    isoCluster.codes, isoCodeRegion.codeOffsetInImage + isoCodeRegion.payloadLength);

            // Duplicate codeindex groups across Function NamedObjects.
            Map<Integer, List<DartClusterParser.NamedObject>> funcsByCi = new HashMap<>();
            for (DartClusterParser.NamedObject fn : isoCluster.functions) {
                if (fn.codeIndex > 0) {
                    funcsByCi.computeIfAbsent(fn.codeIndex, k -> new ArrayList<>()).add(fn);
                }
            }
            Set<Integer> ambiguousCodeIndexes = new HashSet<>();
            for (Map.Entry<Integer, List<DartClusterParser.NamedObject>> e : funcsByCi.entrySet()) {
                List<DartClusterParser.NamedObject> group = e.getValue();
                if (group.size() <= 1) continue;
                String first = null;
                boolean same = true;
                for (DartClusterParser.NamedObject fn : group) {
                    String d = resolveNormalizedName(fn, isoCluster, vmStrings, profile);
                    if (first == null) first = d;
                    else if (!first.equals(d)) {
                        same = false;
                        break;
                    }
                }
                if (!same) {
                    ambiguousCodeIndexes.add(e.getKey());
                }
            }

            List<DartFunctionInfo> out = new ArrayList<>(isoRanges.size() + 200);
            for (DartInstructionsTable.CodeRange r : isoRanges) {
                DartFunctionInfo info = new DartFunctionInfo();
                info.scope = "iso";
                info.va = isoCodeVa + r.pcOffset;
                info.size = r.size;
                info.codeRef = r.codeRef;
                info.codeIndex = r.clusterIndex;
                info.kind = -1;

                DartClusterParser.NamedObject owner = isoCluster.named.get(r.ownerRef);
                if (owner != null && owner.cid == profile.cids.function) {
                    info.funcRef = owner.refId;
                    info.kind = owner.kind;
                    info.codeIndex = owner.codeIndex;
                    info.rawName = resolveString(owner.nameRefId, isoCluster, vmStrings);
                    info.ownerName = resolveOwnerName(owner.ownerRefId, isoCluster, vmStrings, profile);
                    info.isClosure = (owner.kind == 1);
                    if (ambiguousCodeIndexes.contains(owner.codeIndex)) {
                        info.displayName = DartNaming.unnamedDisplayName(info.va);
                        info.libraryUri = "";
                        info.isAnonymous = true;
                        info.isAnonymousClosure = false;
                    } else {
                        String disp = resolveNormalizedName(owner, isoCluster, vmStrings, profile);
                        if (disp.isEmpty()) {
                            info.displayName = DartNaming.unnamedDisplayName(info.va);
                            info.libraryUri = "";
                            info.isAnonymous = true;
                            info.isAnonymousClosure = false;
                        } else {
                            info.displayName = disp;
                            info.libraryUri = resolveLibraryUri(owner.ownerRefId, isoCluster, vmStrings, profile);
                            info.isAnonymous = false;
                            info.isAnonymousClosure = DartNaming.isAnonymousClosure(disp);
                        }
                    }
                } else {
                    info.displayName = DartNaming.unnamedDisplayName(info.va);
                    info.libraryUri = "";
                    info.rawName = "";
                    info.ownerName = "";
                    info.isAnonymous = true;
                    info.isAnonymousClosure = false;
                }
                out.add(info);
            }

            // Append VM snapshot stub ranges (all shown as unnamed sub_<va>).
            if (vmCluster != null && vmHeader != null && vmCodeRegion != null && vmData != null) {
                try {
                    long vmCodeVa = vmInstrSym.value;
                    DartInstructionsTable vmTable = DartInstructionsTable.parse(
                            vmData, vmCluster.instructionTableDataOffset, profile, vmHeader);
                    List<DartInstructionsTable.CodeRange> vmRanges = vmTable.resolveCodeRanges(
                            vmCluster.codes, vmCodeRegion.codeOffsetInImage + vmCodeRegion.payloadLength);
                    for (DartInstructionsTable.CodeRange r : vmRanges) {
                        DartFunctionInfo info = new DartFunctionInfo();
                        info.scope = "vm";
                        info.va = vmCodeVa + r.pcOffset;
                        info.size = r.size;
                        info.codeRef = r.codeRef;
                        info.codeIndex = r.clusterIndex;
                        info.kind = -1;
                        info.rawName = "";
                        info.ownerName = "";
                        info.displayName = DartNaming.unnamedDisplayName(info.va);
                        info.libraryUri = "";
                        info.isAnonymous = true;
                        info.isAnonymousClosure = false;
                        out.add(info);
                    }
                } catch (Exception ignored) {
                    // Isolate snapshot succeeded; keep isolate functions even if VM stub parse fails.
                }
            }

            // Resolve dart:mixin_deduplication library URIs using unique owner class definitions.
            Map<String, String> uniqueClassLib = new HashMap<>();
            Set<String> ambiguousClassLib = new HashSet<>();
            for (DartFunctionInfo f : out) {
                if (f.isAnonymous || f.libraryUri == null || f.libraryUri.isEmpty()
                        || "dart:mixin_deduplication".equals(f.libraryUri)) {
                    continue;
                }
                int dot = f.displayName.indexOf('.');
                if (dot <= 0) continue;
                String cls = f.displayName.substring(0, dot);
                if (ambiguousClassLib.contains(cls)) continue;
                String prev = uniqueClassLib.putIfAbsent(cls, f.libraryUri);
                if (prev != null && !prev.equals(f.libraryUri)) {
                    uniqueClassLib.remove(cls);
                    ambiguousClassLib.add(cls);
                }
            }
            for (DartFunctionInfo f : out) {
                if (!f.isAnonymous && "dart:mixin_deduplication".equals(f.libraryUri)) {
                    int dot = f.displayName.indexOf('.');
                    if (dot > 0) {
                        String resolved = uniqueClassLib.get(f.displayName.substring(0, dot));
                        if (resolved != null) {
                            f.libraryUri = resolved;
                        }
                    }
                }
            }

            // Number duplicate display names with " #N" in ascending VA order.
            out.sort(Comparator.comparingLong(f -> f.va));
            Map<String, List<DartFunctionInfo>> byName = new HashMap<>();
            for (DartFunctionInfo f : out) {
                if (!f.isAnonymous && f.displayName != null && !f.displayName.isEmpty()) {
                    byName.computeIfAbsent(f.displayName, k -> new ArrayList<>()).add(f);
                }
            }
            for (List<DartFunctionInfo> group : byName.values()) {
                if (group.size() <= 1) continue;
                int idx = 1;
                for (DartFunctionInfo f : group) {
                    f.displayName = f.displayName + " #" + idx++;
                    f.isAnonymousClosure = DartNaming.isAnonymousClosure(f.displayName);
                }
            }

            long isoDataVa = isoDataSym != null ? isoDataSym.value : -1L;
            long isoDataOff = isoDataSym != null ? elf.addrToOffset(isoDataSym.value) : -1L;
            long vmDataVa = vmDataSym != null ? vmDataSym.value : -1L;
            long vmDataOff = vmDataSym != null ? elf.addrToOffset(vmDataSym.value) : -1L;
            DartObjectPool pool = new DartObjectPool(
                    isoCluster, vmCluster, vmStrings, profile,
                    isoDataVa, isoDataOff, vmDataVa, vmDataOff);
            return new ParseResult(true, true, profile.dartVersion, isoHeader.hash, "", out, pool);
        } catch (Exception e) {
            return new ParseResult(true, false, "", "", e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName(), null);
        }
    }

    private static String resolveNormalizedName(DartClusterParser.NamedObject fn, DartClusterParser.Result cluster, Map<Integer, String> vmStrings, DartProfile profile) {
        String leaf = resolveString(fn.nameRefId, cluster, vmStrings);
        String owner = resolveOwnerName(fn.ownerRefId, cluster, vmStrings, profile);
        String chain = "";
        if (fn.kind == 1 && fn.dataRefId > 0) {
            chain = buildClosureChain(fn.dataRefId, cluster, vmStrings, profile, 0);
        }
        return DartNaming.normalizeDisplay(owner, leaf, fn.kind, chain);
    }

    private static String buildClosureChain(int closureDataRef, DartClusterParser.Result cluster, Map<Integer, String> vmStrings, DartProfile profile, int depth) {
        if (depth > 8) return "";
        DartClusterParser.ClosureDataInfo cd = cluster.closureData.get(closureDataRef);
        if (cd == null || cd.parentFuncRef <= 0) return "";
        DartClusterParser.NamedObject parent = cluster.named.get(cd.parentFuncRef);
        if (parent == null || parent.cid != profile.cids.function) return "";
        String parentLeaf = DartNaming.normalizeGetSet(DartNaming.stripAtDigits(resolveString(parent.nameRefId, cluster, vmStrings)), false);
        if (parentLeaf.startsWith("new ")) parentLeaf = parentLeaf.substring(4);
        if (parentLeaf.endsWith(".")) parentLeaf = parentLeaf.substring(0, parentLeaf.length() - 1);
        String up = (parent.dataRefId > 0) ? buildClosureChain(parent.dataRefId, cluster, vmStrings, profile, depth + 1) : "";
        if (up.isEmpty()) return parentLeaf;
        return up + "." + parentLeaf;
    }

    private static String resolveOwnerName(int ownerRef, DartClusterParser.Result cluster, Map<Integer, String> vmStrings, DartProfile profile) {
        int eff = effectiveClassRef(ownerRef, cluster, profile);
        DartClusterParser.NamedObject no = cluster.named.get(eff);
        if (no == null) return "";
        return resolveString(no.nameRefId, cluster, vmStrings);
    }

    private static String resolveLibraryUri(int ownerRef, DartClusterParser.Result cluster, Map<Integer, String> vmStrings, DartProfile profile) {
        int eff = effectiveClassRef(ownerRef, cluster, profile);
        DartClusterParser.ClassInfo ci = cluster.classes.get(eff);
        if (ci == null || ci.libraryRefId < 0) return "";
        DartClusterParser.NamedObject lib = cluster.named.get(ci.libraryRefId);
        if (lib == null) return "";
        return resolveString(lib.nameRefId, cluster, vmStrings);
    }

    private static String resolveString(int refId, DartClusterParser.Result cluster, Map<Integer, String> vmStrings) {
        String s = cluster.strings.get(refId);
        if (s != null) return s;
        if (refId >= 0 && refId < cluster.numBaseObjects) {
            s = vmStrings.get(refId);
            if (s != null) return s;
        }
        return "";
    }

    private static int effectiveClassRef(int ownerRef, DartClusterParser.Result cluster, DartProfile profile) {
        DartClusterParser.NamedObject no = cluster.named.get(ownerRef);
        if (no != null && no.cid == profile.cids.patchClass) {
            return no.ownerRefId;
        }
        return ownerRef;
    }

    private static String safeString(String s) {
        return s != null ? s : "";
    }

    private static byte[] readSymbolBytes(RandomAccessFile raf, ElfParser elf, ElfParser.Symbol sym) throws IOException {
        long fileOff = elf.addrToOffset(sym.value);
        if (fileOff < 0 || sym.size <= 0 || sym.size > Integer.MAX_VALUE) {
            throw new IOException("Cannot read symbol " + sym.name + " at VA 0x" + Long.toHexString(sym.value) + " size=" + sym.size);
        }
        byte[] buf = new byte[(int) sym.size];
        raf.seek(fileOff);
        raf.readFully(buf);
        return buf;
    }
}
