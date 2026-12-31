package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.dart.DartClusterParser;
import io.github.abdurazaaqmohammed.re.dart.DartNaming;
import io.github.abdurazaaqmohammed.re.dart.DartProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Resolves Dart AOT ObjectPool entries into readable strings, class instances,
 * hierarchy chains, functions, and inline decompiler annotations.
 */
public final class DartObjectPool {
    public static final int HEADER_BYTES = 16; // tagged ObjectPool payload starts at offset +0x0F/+0x10

    public static final class FieldView {
        public final int index;
        public final int offsetBytes;
        public final boolean unboxed;
        public final String value;

        public FieldView(int index, int offsetBytes, boolean unboxed, String value) {
            this.index = index;
            this.offsetBytes = offsetBytes;
            this.unboxed = unboxed;
            this.value = value;
        }
    }

    public static final class HierarchyEntry {
        public final int classId;
        public final String className;

        public HierarchyEntry(int classId, String className) {
            this.classId = classId;
            this.className = className;
        }
    }

    public static final class ObjectView {
        public final long poolOffset;
        public final int poolIndex;
        public final String kind;         // "string", "instance", "function", "mint", "class", "immediate", "native", "unknown"
        public final int objectId;
        public final int classId;
        public final String className;
        public final String stringValue;
        public final String functionName;
        public final String summary;
        public final List<HierarchyEntry> hierarchy;
        public final List<FieldView> fields;

        public ObjectView(long poolOffset, int poolIndex, String kind, int objectId, int classId,
                          String className, String stringValue, String functionName, String summary,
                          List<HierarchyEntry> hierarchy, List<FieldView> fields) {
            this.poolOffset = poolOffset;
            this.poolIndex = poolIndex;
            this.kind = kind;
            this.objectId = objectId;
            this.classId = classId;
            this.className = className != null ? className : "";
            this.stringValue = stringValue != null ? stringValue : "";
            this.functionName = functionName != null ? functionName : "";
            this.summary = summary != null ? summary : "";
            this.hierarchy = hierarchy != null ? hierarchy : Collections.emptyList();
            this.fields = fields != null ? fields : Collections.emptyList();
        }
    }

    /** Full string entry from isolate/VM snapshots with pool & indirect provenance. */
    public static final class DartStringEntry {
        public final String value;
        public final int refId;
        public final long fileOffset;      // -1 if unavailable
        public final long va;              // -1 if unavailable
        public final int byteLength;
        public final boolean isTwoByte;
        public final boolean isVm;
        public final long[] directPoolOffsets;
        public final int indirectPoolCount;
        public final String indirectOwner; // e.g. "ClassName" or "Function" holding ref

        public DartStringEntry(String value, int refId, long fileOffset, long va,
                               int byteLength, boolean isTwoByte, boolean isVm,
                               long[] directPoolOffsets, int indirectPoolCount,
                               String indirectOwner) {
            this.value = value != null ? value : "";
            this.refId = refId;
            this.fileOffset = fileOffset;
            this.va = va;
            this.byteLength = byteLength;
            this.isTwoByte = isTwoByte;
            this.isVm = isVm;
            this.directPoolOffsets = directPoolOffsets != null ? directPoolOffsets : new long[0];
            this.indirectPoolCount = indirectPoolCount;
            this.indirectOwner = indirectOwner != null ? indirectOwner : "";
        }

        public boolean hasDirectPool() { return directPoolOffsets.length > 0; }
        public boolean hasIndirectPool() { return indirectPoolCount > 0; }
    }

    private final DartClusterParser.Result iso;
    private final DartClusterParser.Result vm;
    private final Map<Integer, String> vmStrings;
    private final DartProfile profile;
    private final long isoDataVa;
    private final long isoDataOff;
    private final long vmDataVa;
    private final long vmDataOff;

    public DartObjectPool(DartClusterParser.Result iso, Map<Integer, String> vmStrings, DartProfile profile) {
        this(iso, null, vmStrings, profile, -1L, -1L, -1L, -1L);
    }

    public DartObjectPool(DartClusterParser.Result iso, DartClusterParser.Result vm,
                          Map<Integer, String> vmStrings, DartProfile profile,
                          long isoDataVa, long isoDataOff, long vmDataVa, long vmDataOff) {
        this.iso = iso;
        this.vm = vm;
        this.vmStrings = vmStrings != null ? vmStrings : Collections.emptyMap();
        this.profile = profile;
        this.isoDataVa = isoDataVa;
        this.isoDataOff = isoDataOff;
        this.vmDataVa = vmDataVa;
        this.vmDataOff = vmDataOff;
    }

    public int poolSize() {
        return iso != null ? iso.globalPool.size() : 0;
    }

    public int offsetToIndex(long poolOffset) {
        if (poolOffset < 0) return -1;
        // On ARM64 compressed-pointer Dart 3.x: tagged ObjectPool pointer x27 points to
        // object + 1 (or payload base). Direct byte offset maps to (offset - 7) / 8 or offset / 8.
        int idx = (int) ((poolOffset + 1L - HEADER_BYTES) / 8L);
        if (idx >= 0 && idx < iso.globalPool.size()) return idx;
        int raw = (int) (poolOffset / 8L);
        if (raw >= 0 && raw < iso.globalPool.size()) return raw;
        return -1;
    }

    public ObjectView resolveByOffset(long poolOffset) {
        // Check exact Dart 3.12 PP indexing: entry offset relative to x27 (untagged payload at +0x10 - 1 = +0x0F).
        int idx = (int) ((poolOffset + 1L - HEADER_BYTES) / 8L);
        if (idx < 0 || idx >= iso.globalPool.size()) {
            idx = (int) (poolOffset / 8L);
        }
        if (idx < 0 || idx >= iso.globalPool.size()) {
            return null;
        }
        return resolveByIndex(poolOffset, idx);
    }

    public ObjectView resolveByIndex(long poolOffset, int idx) {
        if (idx < 0 || idx >= iso.globalPool.size()) return null;
        DartClusterParser.PoolEntry pe = iso.globalPool.get(idx);
        if (pe.kind == DartClusterParser.PoolEntry.KIND_IMMEDIATE) {
            String hex = "0x" + Long.toHexString(pe.immediate).toUpperCase(Locale.US);
            return new ObjectView(poolOffset, idx, "immediate", -1, -1, "", "", "",
                    "imm " + hex, null, null);
        }
        if (pe.kind == DartClusterParser.PoolEntry.KIND_NATIVE) {
            return new ObjectView(poolOffset, idx, "native", -1, -1, "", "", "",
                    "native_entry", null, null);
        }
        return resolveRef(poolOffset, idx, pe.refId);
    }

    public ObjectView resolveRef(long poolOffset, int idx, int refId) {
        // 1. String
        String str = getString(refId);
        if (str != null) {
            String clipped = str.length() > 80 ? (str.substring(0, 80) + "...") : str;
            return new ObjectView(poolOffset, idx, "string", refId, profile.cids.oneByteString,
                    "String", str, "", "\"" + escape(clipped) + "\"", null, null);
        }
        // 2. Mint
        Long mint = iso.mints.get(refId);
        if (mint != null) {
            return new ObjectView(poolOffset, idx, "mint", refId, profile.cids.mint,
                    "int", "", "", "int(" + mint + ")", null, null);
        }
        // 3. Instance
        DartClusterParser.InstanceInfo inst = iso.instances.get(refId);
        if (inst != null) {
            List<HierarchyEntry> hier = buildHierarchy(inst.cid);
            String clsName = hier.isEmpty() ? ("CID_" + inst.cid) : hier.get(0).className;
            List<FieldView> fields = new ArrayList<>(inst.fieldRefs.length);
            for (int i = 0; i < inst.fieldRefs.length; i++) {
                int offBytes = (inst.headerWords + i) * 4;
                if (inst.isUnboxed[i]) {
                    fields.add(new FieldView(i, offBytes, true, "0x" + Long.toHexString(inst.unboxedValues[i])));
                } else {
                    fields.add(new FieldView(i, offBytes, false, shortRefSummary(inst.fieldRefs[i])));
                }
            }
            return new ObjectView(poolOffset, idx, "instance", refId, inst.cid,
                    clsName, "", "", clsName + " (classId=" + inst.cid + ", fields=" + fields.size() + ")",
                    hier, fields);
        }
        // 4. Function / NamedObject
        DartClusterParser.NamedObject no = iso.named.get(refId);
        if (no != null) {
            if (no.cid == profile.cids.function) {
                String leaf = DartNaming.stripAtDigits(safe(getString(no.nameRefId)));
                String owner = resolveOwner(no.ownerRefId);
                String name = DartNaming.normalizeDisplay(owner, leaf, no.kind, "");
                return new ObjectView(poolOffset, idx, "function", refId, no.cid,
                        "Function", "", name, "Function " + name, null, null);
            }
            if (no.cid == profile.cids.cls) {
                DartClusterParser.ClassInfo ci = iso.classes.get(refId);
                String cname = DartNaming.stripAtDigits(safe(getString(no.nameRefId)));
                int cid = ci != null ? ci.classId : -1;
                return new ObjectView(poolOffset, idx, "class", refId, cid,
                        cname, "", "", "Type<" + cname + ">", buildHierarchy(cid), null);
            }
        }
        return new ObjectView(poolOffset, idx, "object", refId, -1,
                "", "", "", "ref#" + refId, null, null);
    }

    /**
     * Returns ALL decoded Dart strings from both the Isolate and VM snapshots,
     * with exact snapshot file offsets/VAs, encoding flags, direct ObjectPool
     * slot offsets, and bounded BFS indirect pool provenance.
     *
     * <p>Unlike {@link #uniqueStrings(int)}, this does not cap at 8,000 entries
     * and does not drop short (1-3 char) or cluster-only strings.</p>
     */
    public List<DartStringEntry> allStrings() {
        List<DartStringEntry> out = new ArrayList<>(
                (iso != null ? iso.strings.size() : 0) + vmStrings.size());

        // 1. Direct ObjectPool -> string refId slots.
        Map<Integer, List<Long>> directSlots = new HashMap<>();
        if (iso != null) {
            for (int i = 0; i < iso.globalPool.size(); i++) {
                DartClusterParser.PoolEntry pe = iso.globalPool.get(i);
                if (pe.kind != DartClusterParser.PoolEntry.KIND_TAGGED) continue;
                if (iso.strings.containsKey(pe.refId)) {
                    long ppOff = HEADER_BYTES - 1L + (long) i * 8L;
                    directSlots.computeIfAbsent(pe.refId, k -> new ArrayList<>()).add(ppOff);
                }
            }
        }

        // 2. Bounded BFS indirect provenance: Instance / NamedObject reached from globalPool.
        Map<Integer, Integer> indirectCounts = new HashMap<>();
        Map<Integer, String> indirectOwners = new HashMap<>();
        if (iso != null) {
            final int MAX_BFS_VISITS = 250_000;
            Set<Integer> visited = new HashSet<>();
            ArrayList<Integer> queueRefs = new ArrayList<>(4096);
            ArrayList<String> queueLabels = new ArrayList<>(4096);
            for (int i = 0; i < iso.globalPool.size(); i++) {
                DartClusterParser.PoolEntry pe = iso.globalPool.get(i);
                if (pe.kind != DartClusterParser.PoolEntry.KIND_TAGGED) continue;
                int ref = pe.refId;
                if (ref <= 0 || iso.strings.containsKey(ref) || !visited.add(ref)) continue;
                if (iso.instances.containsKey(ref) || iso.named.containsKey(ref)) {
                    queueRefs.add(ref);
                    queueLabels.add(shortRefSummary(ref));
                }
            }
            int head = 0;
            while (head < queueRefs.size() && head < MAX_BFS_VISITS) {
                int cur = queueRefs.get(head);
                String ownerLabel = queueLabels.get(head);
                head++;
                DartClusterParser.InstanceInfo inst = iso.instances.get(cur);
                if (inst != null) {
                    for (int j = 0; j < inst.fieldRefs.length; j++) {
                        if (inst.isUnboxed[j]) continue;
                        int child = inst.fieldRefs[j];
                        if (child <= 0) continue;
                        if (iso.strings.containsKey(child)) {
                            indirectCounts.merge(child, 1, Integer::sum);
                            indirectOwners.putIfAbsent(child, ownerLabel);
                        } else if (visited.add(child)
                                && (iso.instances.containsKey(child) || iso.named.containsKey(child))) {
                            queueRefs.add(child);
                            queueLabels.add(ownerLabel);
                        }
                    }
                    continue;
                }
                DartClusterParser.NamedObject no = iso.named.get(cur);
                if (no != null) {
                    int[] childRefs = { no.nameRefId, no.ownerRefId, no.dataRefId };
                    for (int child : childRefs) {
                        if (child <= 0) continue;
                        if (iso.strings.containsKey(child)) {
                            indirectCounts.merge(child, 1, Integer::sum);
                            indirectOwners.putIfAbsent(child, ownerLabel);
                        }
                    }
                }
            }
        }

        // 3. Emit ALL Isolate strings with exact fileOffset/VA + pool metadata.
        if (iso != null) {
            for (Map.Entry<Integer, String> e : iso.strings.entrySet()) {
                int refId = e.getKey();
                String val = e.getValue();
                DartClusterParser.StringMeta meta = iso.stringMetas.get(refId);
                long fileOff = (meta != null && isoDataOff >= 0) ? (isoDataOff + meta.dataOffset) : -1L;
                long va = (meta != null && isoDataVa >= 0) ? (isoDataVa + meta.dataOffset) : -1L;
                int byteLen = meta != null ? meta.byteLength : val.length();
                boolean twoByte = meta != null && meta.isTwoByte;
                List<Long> slots = directSlots.get(refId);
                long[] slotArr;
                if (slots != null && !slots.isEmpty()) {
                    slotArr = new long[slots.size()];
                    for (int k = 0; k < slots.size(); k++) slotArr[k] = slots.get(k);
                } else {
                    slotArr = new long[0];
                }
                int indCount = indirectCounts.getOrDefault(refId, 0);
                String indOwner = indirectOwners.getOrDefault(refId, "");
                out.add(new DartStringEntry(val, refId, fileOff, va, byteLen, twoByte, false,
                        slotArr, indCount, indOwner));
            }
        }

        // 4. Emit ALL VM snapshot strings (tagged isVm=true).
        for (Map.Entry<Integer, String> e : vmStrings.entrySet()) {
            int refId = e.getKey();
            String val = e.getValue();
            DartClusterParser.StringMeta meta = vm != null ? vm.stringMetas.get(refId) : null;
            long fileOff = (meta != null && vmDataOff >= 0) ? (vmDataOff + meta.dataOffset) : -1L;
            long va = (meta != null && vmDataVa >= 0) ? (vmDataVa + meta.dataOffset) : -1L;
            int byteLen = meta != null ? meta.byteLength : val.length();
            boolean twoByte = meta != null && meta.isTwoByte;
            out.add(new DartStringEntry(val, refId, fileOff, va, byteLen, twoByte, true,
                    new long[0], 0, ""));
        }

        return out;
    }

    public List<String> uniqueStrings(int maxCount) {
        Set<String> seen = new HashSet<>();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < iso.globalPool.size() && out.size() < maxCount; i++) {
            DartClusterParser.PoolEntry pe = iso.globalPool.get(i);
            if (pe.kind != DartClusterParser.PoolEntry.KIND_TAGGED) continue;
            String s = getString(pe.refId);
            if (s != null && s.length() >= 4 && seen.add(s)) {
                out.add(s);
            }
        }
        return out;
    }

    public Map<Long, String> buildDecompilerAnnotations() {
        Map<Long, String> out = new HashMap<>(iso.globalPool.size());
        for (int i = 0; i < iso.globalPool.size(); i++) {
            long off = HEADER_BYTES - 1L + (long) i * 8L;
            ObjectView ov = resolveByIndex(off, i);
            if (ov != null && !ov.summary.isEmpty()) {
                out.put(off, ov.summary);
                // Also register 0x10-aligned offset (some lifters mask tag bit)
                out.put(off + 1L, ov.summary);
            }
        }
        return out;
    }

    private List<HierarchyEntry> buildHierarchy(int startCid) {
        List<HierarchyEntry> out = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        int cid = startCid;
        while (cid > 0 && seen.add(cid) && out.size() < 16) {
            DartClusterParser.ClassInfo ci = iso.classById.get(cid);
            if (ci == null) break;
            String name = DartNaming.stripAtDigits(safe(getString(ci.nameRefId)));
            if (name.isEmpty()) name = "CID_" + cid;
            out.add(new HierarchyEntry(cid, name));
            if (ci.superTypeRefId <= 0) break;
            Integer nextCid = iso.typeToClassId.get(ci.superTypeRefId);
            if (nextCid == null || nextCid <= 0) break;
            cid = nextCid;
        }
        return out;
    }

    private String shortRefSummary(int refId) {
        if (refId <= 0) return "null";
        String s = getString(refId);
        if (s != null) {
            String c = s.length() > 40 ? (s.substring(0, 40) + "...") : s;
            return "\"" + escape(c) + "\"";
        }
        Long m = iso.mints.get(refId);
        if (m != null) return String.valueOf(m);
        DartClusterParser.InstanceInfo inst = iso.instances.get(refId);
        if (inst != null) {
            DartClusterParser.ClassInfo ci = iso.classById.get(inst.cid);
            if (ci != null) {
                String cname = DartNaming.stripAtDigits(safe(getString(ci.nameRefId)));
                if (!cname.isEmpty()) return cname + "#" + refId;
            }
            return "CID_" + inst.cid + "#" + refId;
        }
        DartClusterParser.NamedObject no = iso.named.get(refId);
        if (no != null) {
            String n = safe(getString(no.nameRefId));
            if (!n.isEmpty()) return DartNaming.stripAtDigits(n);
        }
        return "ref#" + refId;
    }

    private String resolveOwner(int ownerRef) {
        DartClusterParser.NamedObject no = iso.named.get(ownerRef);
        if (no != null && no.cid == profile.cids.patchClass) {
            no = iso.named.get(no.ownerRefId);
        }
        return no != null ? safe(getString(no.nameRefId)) : "";
    }

    private String getString(int refId) {
        String s = iso.strings.get(refId);
        if (s != null) return s;
        if (refId >= 0 && refId < iso.numBaseObjects) {
            return vmStrings.get(refId);
        }
        return null;
    }

    private static String safe(String s) {
        return s != null ? s : "";
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }
}
