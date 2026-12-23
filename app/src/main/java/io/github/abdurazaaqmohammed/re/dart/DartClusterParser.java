package io.github.abdurazaaqmohammed.re.dart;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-static two-phase (alloc -> fill) Dart AOT clustered snapshot parser.
 */
public final class DartClusterParser {
    private static final int MAX_STEPS = 2_000_000;
    private static Map<Integer, Long> mintValuesOut;

    public static final class ClusterMeta {
        public int cid;
        public boolean isCanonical;
        public int startRef;
        public int count;
        public int mainCount;
        public long[] lengths;
        public int[] predefCids;
        public Set<Integer> discardedCodes;
        public int nextFieldOffsetWords;
        public int instanceSizeWords;
    }

    public static final class NamedObject {
        public final int cid;
        public final int refId;
        public final int nameRefId;
        public final int ownerRefId;
        public final int dataRefId;
        public final int codeIndex;
        public final int kind;

        public NamedObject(int cid, int refId, int nameRefId, int ownerRefId, int dataRefId, int codeIndex, int kind) {
            this.cid = cid;
            this.refId = refId;
            this.nameRefId = nameRefId;
            this.ownerRefId = ownerRefId;
            this.dataRefId = dataRefId;
            this.codeIndex = codeIndex;
            this.kind = kind;
        }
    }

    public static final class ClassInfo {
        public final int refId;
        public final int nameRefId;
        public final int libraryRefId;
        public final int superTypeRefId;
        public final int classId;

        public ClassInfo(int refId, int nameRefId, int libraryRefId, int superTypeRefId, int classId) {
            this.refId = refId;
            this.nameRefId = nameRefId;
            this.libraryRefId = libraryRefId;
            this.superTypeRefId = superTypeRefId;
            this.classId = classId;
        }
    }

    public static final class PoolEntry {
        public static final int KIND_IMMEDIATE = 0;
        public static final int KIND_TAGGED = 1;
        public static final int KIND_NATIVE = 2;

        public final int index;
        public final int kind;
        public final int refId;
        public final long immediate;

        public PoolEntry(int index, int kind, int refId, long immediate) {
            this.index = index;
            this.kind = kind;
            this.refId = refId;
            this.immediate = immediate;
        }
    }

    public static final class InstanceInfo {
        public final int refId;
        public final int cid;
        public final int headerWords;
        public final int[] fieldRefs;
        public final long[] unboxedValues;
        public final boolean[] isUnboxed;

        public InstanceInfo(int refId, int cid, int headerWords, int[] fieldRefs, long[] unboxedValues, boolean[] isUnboxed) {
            this.refId = refId;
            this.cid = cid;
            this.headerWords = headerWords;
            this.fieldRefs = fieldRefs;
            this.unboxedValues = unboxedValues;
            this.isUnboxed = isUnboxed;
        }
    }

    public static final class StringMeta {
        public final int dataOffset;
        public final int byteLength;
        public final boolean isTwoByte;

        public StringMeta(int dataOffset, int byteLength, boolean isTwoByte) {
            this.dataOffset = dataOffset;
            this.byteLength = byteLength;
            this.isTwoByte = isTwoByte;
        }
    }

    public static final class ClosureDataInfo {
        public final int refId;
        public final int parentFuncRef;

        public ClosureDataInfo(int refId, int parentFuncRef) {
            this.refId = refId;
            this.parentFuncRef = parentFuncRef;
        }
    }

    public static final class CodeEntry {
        public final int refId;
        public final int ownerRef;
        public final int clusterIndex;

        public CodeEntry(int refId, int ownerRef, int clusterIndex) {
            this.refId = refId;
            this.ownerRef = ownerRef;
            this.clusterIndex = clusterIndex;
        }
    }

    public static final class Result {
        public long numBaseObjects;
        public long numObjects;
        public long numClusters;
        public long instructionsTableLen;
        public long instructionTableDataOffset;
        public final List<ClusterMeta> clusters = new ArrayList<>();
        public final Map<Integer, String> strings = new HashMap<>();
        public final Map<Integer, StringMeta> stringMetas = new HashMap<>();
        public final Map<Integer, NamedObject> named = new HashMap<>();
        public final Map<Integer, ClassInfo> classes = new HashMap<>();
        public final Map<Integer, ClassInfo> classById = new HashMap<>();
        public final Map<Integer, Integer> typeToClassId = new HashMap<>();
        public final Map<Integer, ClosureDataInfo> closureData = new HashMap<>();
        public final Map<Integer, InstanceInfo> instances = new HashMap<>();
        public final Map<Integer, Long> mints = new HashMap<>();
        public final List<PoolEntry> globalPool = new ArrayList<>();
        public final List<NamedObject> functions = new ArrayList<>();
        public final List<CodeEntry> codes = new ArrayList<>();
        public boolean partialFill;
        public String fillWarning = "";
    }

    private DartClusterParser() {}

    public static Result parse(byte[] data, int clusterStart, DartProfile profile, boolean isVm) throws IOException {
        DartStream s = new DartStream(data, clusterStart);
        Result res = new Result();
        DartProfile.CidTable ct = profile.cids;

        // Cluster header.
        res.numBaseObjects = s.readUnsigned();
        res.numObjects = s.readUnsigned();
        res.numClusters = s.readUnsigned();
        if (profile.headerFields >= 5 && !profile.splitCanonical) {
            res.instructionsTableLen = s.readUnsigned();
        }
        if ((profile.headerFields >= 6 || !profile.fillRefUnsigned)
                && !profile.splitCanonical && !profile.preCanonicalSplit) {
            res.instructionTableDataOffset = s.readUnsigned();
        }
        if (res.numClusters < 0 || res.numClusters > MAX_STEPS) {
            throw new IOException("Invalid cluster count: " + res.numClusters);
        }

        mintValuesOut = isVm ? null : res.mints;
        try {
        // Phase 1: ALLOC.
        int nextRef = (int) res.numBaseObjects + 1;
        for (int i = 0; i < res.numClusters; i++) {
            int tag = s.readTagged32();
            ClusterMeta cm = new ClusterMeta();
            cm.cid = profile.decodeTagCid(tag); 
            cm.isCanonical = profile.decodeTagCanonical(tag);
            cm.startRef = nextRef;
            cm.count = readAlloc(s, cm, ct, profile, isVm); 
            res.clusters.add(cm);
            nextRef += cm.count;
        }

        } finally { mintValuesOut = null; }
        // Phase 2: FILL.
        int instrIdx = 0;
        for (int i = 0; i < res.clusters.size(); i++) {
            ClusterMeta cm = res.clusters.get(i);
            try {
                instrIdx = readFill(s, cm, ct, profile, instrIdx, res);
            } catch (IOException ex) {
                String msg = "fill[" + i + "/" + res.clusters.size() + "] cid=" + cm.cid
                        + " count=" + cm.count + " startRef=" + cm.startRef
                        + " pos=0x" + Integer.toHexString(s.position()) + ": " + ex.getMessage();
                if (!res.strings.isEmpty()) {
                    res.partialFill = true;
                    res.fillWarning = msg;
                    recoverRemainingStringClusters(data, s.position(), i + 1, res, ct);
                    break;
                }
                throw new IOException(msg, ex);
            }
        }
        return res;
    }

    private static int readAlloc(DartStream s, ClusterMeta cm, DartProfile.CidTable ct, DartProfile profile, boolean isVm) throws IOException {
        int cid = cm.cid;
        if (cid == ct.cls) {
            return readClassAlloc(s, cm, ct, profile.classAllocFixedSize);
        }
        if (cid == ct.code) {
            return readCodeAlloc(s, cm, profile.tagStyle != DartProfile.TAG_STYLE_CID_INT32);
        }
        if (cid == ct.string || cid == ct.oneByteString || cid == ct.twoByteString) {
            return readStringAlloc(s, cm, cm.isCanonical && !isVm);
        }
        if (cid == ct.mint) {
            int count = (int) s.readUnsigned();
            checkCount(count, "mint");
            for (int i = 0; i < count; i++) {
                long val = s.readTagged64();
                if (!isVm && mintValuesOut != null) {
                    mintValuesOut.put(cm.startRef + i, val);
                }
            }
            return count;
        }
        if (cid == ct.array || cid == ct.immutableArray || cid == ct.weakArray
                || cid == ct.objectPool || cid == ct.exceptionHandlers
                || cid == ct.context || cid == ct.contextScope || cid == ct.record || cid == ct.pcDescriptors || cid == ct.codeSourceMap || cid == ct.compressedStackMaps || (ct.localVarDescriptors > 0 && cid == ct.localVarDescriptors)) {
            return readCountedLengths(s, cm, "len_cid_" + cid);
        }
        if (cid == ct.closure && profile.closureAllocHasLength) {
            return readCountedLengths(s, cm, "closure");
        }
        if (cid == ct.typeArguments) {
            int count = readCountedLengths(s, cm, "type_args");
            if (cm.isCanonical) skipCanonicalSet(s, count);
            return count;
        }
        if (isInternalTypedData(cid, ct)) {
            return readCountedLengths(s, cm, "typed_data_" + cid);
        }
        if (isCanonicalSetCid(cid, ct)) {
            int count = (int) s.readUnsigned();
            checkCount(count, "canon_cid_" + cid);
            if (cm.isCanonical) skipCanonicalSet(s, count);
            return count;
        }
        if (cid == ct.weakSerializationReference) {
            return 0;
        }
        if (isSimpleAllocCid(cid, ct)) {
            int count = (int) s.readUnsigned();
            checkCount(count, "simple_cid_" + cid);
            return count;
        }
        if (cid == ct.instance
                || (ct.ffiMarkerFirstCid != 0 && cid >= ct.ffiMarkerFirstCid && cid <= ct.ffiMarkerLastCid)
                || (ct.numPredefinedCids > 0 && cid >= ct.numPredefinedCids)) {
            return readInstanceAlloc(s, cm, profile.compressedPointers);
        }
        throw new IOException("Unsupported CID in alloc: " + cid);
    }

    private static int readClassAlloc(DartStream s, ClusterMeta cm, DartProfile.CidTable ct, boolean fixedSize) throws IOException {
        if (fixedSize) {
            int count = (int) s.readUnsigned();
            checkCount(count, "class");
            return count;
        }
        int predefined = (int) s.readUnsigned();
        checkCount(predefined, "predefined_class");
        cm.predefCids = new int[predefined];
        for (int i = 0; i < predefined; i++) {
            cm.predefCids[i] = s.readTagged32();
        }
        int newCount = (int) s.readUnsigned();
        checkCount(newCount, "new_class");
        cm.mainCount = predefined;
        return predefined + newCount;
    }

    private static int readCodeAlloc(DartStream s, ClusterMeta cm, boolean stateBitsInAlloc) throws IOException {
        int count = (int) s.readUnsigned();
        checkCount(count, "code");
        if (stateBitsInAlloc) {
            for (int i = 0; i < count; i++) {
                int sb = s.readTagged32();
                if (((sb >>> 3) & 1) != 0) {
                    if (cm.discardedCodes == null) cm.discardedCodes = new HashSet<>();
                    cm.discardedCodes.add(i);
                }
            }
        }
        cm.mainCount = count;
        int deferred = (int) s.readUnsigned();
        checkCount(deferred, "deferred_code");
        if (stateBitsInAlloc) {
            for (int i = 0; i < deferred; i++) {
                int sb = s.readTagged32();
                if (((sb >>> 3) & 1) != 0) {
                    if (cm.discardedCodes == null) cm.discardedCodes = new HashSet<>();
                    cm.discardedCodes.add(count + i);
                }
            }
        }
        return count + deferred;
    }

    private static int readStringAlloc(DartStream s, ClusterMeta cm, boolean isCanonical) throws IOException {
        int count = (int) s.readUnsigned();
        checkCount(count, "string");
        cm.lengths = new long[count];
        for (int i = 0; i < count; i++) {
            cm.lengths[i] = s.readUnsigned();
        }
        if (isCanonical) skipCanonicalSet(s, count);
        return count;
    }

    private static int readCountedLengths(DartStream s, ClusterMeta cm, String label) throws IOException {
        int count = (int) s.readUnsigned();
        checkCount(count, label);
        cm.lengths = new long[count];
        for (int i = 0; i < count; i++) {
            cm.lengths[i] = s.readUnsigned();
        }
        return count;
    }

    private static void skipCanonicalSet(DartStream s, int count) throws IOException {
        long tableLen = s.readUnsigned();
        long firstElem = s.readUnsigned();
        if (tableLen < 0 || firstElem < 0 || firstElem > count) {
            throw new IOException("Invalid canonical set header: tableLen=" + tableLen + " first=" + firstElem);
        }
        long gaps = count - firstElem;
        for (long i = 0; i < gaps; i++) {
            s.readUnsigned();
        }
    }

    private static int readInstanceAlloc(DartStream s, ClusterMeta cm, boolean compressedPointers) throws IOException {
        int count = (int) s.readUnsigned();
        checkCount(count, "instance_" + cm.cid);
        int nfo = s.readTagged32();
        int size = s.readTagged32();
        int headerWords = compressedPointers ? 2 : 1;
        if (nfo < headerWords || size < nfo) {
            throw new IOException("Invalid instance layout for CID " + cm.cid + ": nfo=" + nfo + " size=" + size);
        }
        cm.nextFieldOffsetWords = nfo;
        cm.instanceSizeWords = size;
        return count;
    }

    private static int readFill(DartStream s, ClusterMeta cm, DartProfile.CidTable ct, DartProfile profile, int instrIdx, Result res) throws IOException {
        int cid = cm.cid;
        boolean unsignedRef = profile.fillRefUnsigned;
        if (cid == ct.string || cid == ct.oneByteString || cid == ct.twoByteString) {
            readFillStrings(s, cm, res);
            return instrIdx;
        }
        if (cid == ct.mint || cid == ct.weakSerializationReference) {
            return instrIdx;
        }
        if (cid == ct.dbl) {
            for (int i = 0; i < cm.count; i++) s.readTagged64();
            return instrIdx;
        }
        if (cid == ct.float32x4 || cid == ct.int32x4 || cid == ct.float64x2) {
            s.skip(cm.count * 16);
            return instrIdx;
        }
        if (cid == ct.cls) {
            readFillClass(s, cm, profile, res);
            return instrIdx;
        }
        if (cid == ct.code) {
            return readFillCode(s, cm, profile, instrIdx, res);
        }
        if (cid == ct.objectPool) {
            readFillObjectPool3x(s, cm, unsignedRef, res);
            return instrIdx;
        }
        if (cid == ct.array || cid == ct.immutableArray) {
            skipFillArray(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.weakArray) {
            skipFillWeakArray(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.typeArguments) {
            skipFillTypeArguments(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.exceptionHandlers) {
            skipFillExceptionHandlers(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.context) {
            skipFillContext(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.contextScope) {
            skipFillContextScope(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.pcDescriptors || cid == ct.codeSourceMap || (ct.localVarDescriptors > 0 && cid == ct.localVarDescriptors)) {
            skipFillInlineBytes(s, cm, 0);
            return instrIdx;
        }
        if (cid == ct.compressedStackMaps) {
            skipFillInlineBytes(s, cm, 2);
            return instrIdx;
        }
        if (cid == ct.record) {
            skipFillRecord(s, cm, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.nativePointerCid) {
            skipFillDeltaTypedData(s, cm);
            return instrIdx;
        }
        if (isInternalTypedData(cid, ct)) {
            skipFillTypedData(s, cm, ct);
            return instrIdx;
        }
        if (isTypedDataView(cid, ct)) {
            skipFillRefs(s, cm.count, 3, unsignedRef);
            return instrIdx;
        }
        if (isExternalTypedData(cid, ct)) {
            skipFillExternalTypedData(s, cm, ct);
            return instrIdx;
        }
        // FillRefs clusters.
        if (cid == ct.function) {
            readFillFunctions(s, cm, profile, res);
            return instrIdx;
        }
        if (cid == ct.patchClass) {
            readFillPatchClass(s, cm, unsignedRef, res);
            return instrIdx;
        }
        if (cid == ct.closureData) {
            readFillClosureData(s, cm, unsignedRef, res);
            return instrIdx;
        }
        if (cid == ct.library) {
            readFillLibrary(s, cm, unsignedRef, res);
            return instrIdx;
        }
        if (cid == ct.script) {
            readFillScript(s, cm, unsignedRef, res);
            return instrIdx;
        }
        if (cid == ct.field) {
            readFillRefsWithScalars(s, cm, 4, unsignedRef, 0, -1, 2); // uint32 kind_bits + ReadRef
            return instrIdx;
        }
        if (cid == ct.namespace) {
            skipFillRefs(s, cm.count, 1, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.closure) {
            skipFillRefs(s, cm.count, 6, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.unlinkedCall) {
            skipFillRefsScalars(s, cm.count, 2, unsignedRef, new int[]{OP_BYTE});
            return instrIdx;
        }
        if (cid == ct.subtypeTestCache) {
            skipFillRefsScalars(s, cm.count, 1, unsignedRef, new int[]{OP_T32, OP_T32});
            return instrIdx;
        }
        if (cid == ct.loadingUnit) {
            skipFillRefsScalars(s, cm.count, 1, unsignedRef, new int[]{OP_T64});
            return instrIdx;
        }
        if (cid == ct.type) {
            readFillType(s, cm, profile, res);
            return instrIdx;
        }
        if (cid == ct.functionType) {
            skipFillRefsScalars(s, cm.count, profile.funcTypeNumRefs, unsignedRef, new int[]{OP_BYTE, OP_T32, OP_T16});
            return instrIdx;
        }
        if (cid == ct.recordType) {
            skipFillRefsScalars(s, cm.count, 4, unsignedRef, new int[]{OP_BYTE});
            return instrIdx;
        }
        if (cid == ct.typeParameter) {
            skipFillRefsScalars(s, cm.count, profile.typeParamNumRefs, unsignedRef, new int[]{OP_T16, OP_T16, OP_BYTE});
            return instrIdx;
        }
        if (cid == ct.growableObjectArray) {
            skipFillRefs(s, cm.count, 3, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.constMap || cid == ct.constSet) {
            skipFillRefs(s, cm.count, 5, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.regExp) {
            skipFillRefsScalars(s, cm.count, 6, unsignedRef, new int[]{OP_T32, OP_T32, OP_T32});
            return instrIdx;
        }
        if (cid == ct.weakProperty || cid == ct.unhandledException) {
            skipFillRefs(s, cm.count, 2, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.libraryPrefix) {
            skipFillRefsScalars(s, cm.count, 2, unsignedRef, new int[]{OP_T16, OP_BYTE});
            return instrIdx;
        }
        if ((ct.apiError > 0 && cid == ct.apiError) || (ct.unwindError > 0 && cid == ct.unwindError)) {
            skipFillRefs(s, cm.count, 1, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.languageError) {
            skipFillRefsScalars(s, cm.count, 4, unsignedRef, new int[]{OP_T32, OP_BYTE, OP_BYTE});
            return instrIdx;
        }
        if (cid == ct.icData) {
            skipFillRefsScalars(s, cm.count, 3, unsignedRef, new int[]{OP_T32});
            return instrIdx;
        }
        if (cid == ct.megamorphicCache) {
            skipFillRefsScalars(s, cm.count, 4, unsignedRef, new int[]{OP_T32});
            return instrIdx;
        }
        if (cid == ct.ffiTrampolineData) {
            skipFillRefsScalars(s, cm.count, 4, unsignedRef, new int[]{OP_T32, OP_BYTE});
            return instrIdx;
        }
        if (cid == ct.typeParameters) {
            skipFillRefs(s, cm.count, 4, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.stackTrace) {
            skipFillRefs(s, cm.count, 3, unsignedRef);
            return instrIdx;
        }
        if (cid == ct.instance
                || (ct.ffiMarkerFirstCid != 0 && cid >= ct.ffiMarkerFirstCid && cid <= ct.ffiMarkerLastCid)
                || (ct.numPredefinedCids > 0 && cid >= ct.numPredefinedCids)) {
            readFillInstance(s, cm, profile, res);
            return instrIdx;
        }
        throw new IOException("Unsupported CID in fill: " + cid);
    }

    private static final int OP_BYTE = 0;
    private static final int OP_T16 = 1;
    private static final int OP_T32 = 2;
    private static final int OP_T64 = 3;
    private static final int OP_UNS = 4;

    private static void readFillStrings(DartStream s, ClusterMeta cm, Result res) throws IOException {
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            long encoded = s.readUnsigned();
            int len = (int) (encoded >>> 1);
            boolean isTwoByte = (encoded & 1L) != 0L;
            String value;
            int payloadOff = s.position();
            int byteLen = isTwoByte ? len * 2 : len;
            if (isTwoByte) {
                byte[] raw = s.readBytes(byteLen);
                char[] chars = new char[len];
                for (int j = 0; j < len; j++) {
                    chars[j] = (char) ((raw[j * 2] & 0xFF) | ((raw[j * 2 + 1] & 0xFF) << 8));
                }
                value = new String(chars);
            } else {
                byte[] raw = s.readBytes(byteLen);
                value = new String(raw, StandardCharsets.ISO_8859_1);
            }
            int curRef = ref++;
            res.strings.put(curRef, value);
            res.stringMetas.put(curRef, new StringMeta(payloadOff, byteLen, isTwoByte));
        }
    }

    /**
     * When a later non-string cluster fails in partialFill mode (e.g., Dart 3.13
     * FunctionType layout drift), deterministically recover any unfilled trailing
     * string clusters (such as the non-canonical OneByteString cluster) by matching
     * their exact cluster count of consecutive length-prefixed printable records.
     */
    private static void recoverRemainingStringClusters(
            byte[] data, int fromPos, int startClusterIdx, Result res, DartProfile.CidTable ct) {
        int searchFrom = fromPos;
        for (int ci = startClusterIdx; ci < res.clusters.size(); ci++) {
            ClusterMeta cm = res.clusters.get(ci);
            if (!(cm.cid == ct.string || cm.cid == ct.oneByteString || cm.cid == ct.twoByteString)) {
                continue;
            }
            if (cm.count <= 0 || res.strings.containsKey(cm.startRef)) {
                continue;
            }
            int foundStart = -1;
            for (int pos = searchFrom; pos < data.length - 4; pos++) {
                int end = tryReadPrintableStringRun(data, pos, cm.count);
                if (end > pos) {
                    foundStart = pos;
                    break;
                }
            }
            if (foundStart < 0) continue;
            try {
                DartStream ts = new DartStream(data, foundStart);
                int ref = cm.startRef;
                for (int k = 0; k < cm.count; k++) {
                    long encoded = ts.readUnsigned();
                    int len = (int) (encoded >>> 1);
                    boolean isTwoByte = (encoded & 1L) != 0L;
                    int payloadOff = ts.position();
                    int byteLen = isTwoByte ? len * 2 : len;
                    String value;
                    if (isTwoByte) {
                        byte[] raw = ts.readBytes(byteLen);
                        char[] chars = new char[len];
                        for (int j = 0; j < len; j++) {
                            chars[j] = (char) ((raw[j * 2] & 0xFF) | ((raw[j * 2 + 1] & 0xFF) << 8));
                        }
                        value = new String(chars);
                    } else {
                        byte[] raw = ts.readBytes(byteLen);
                        value = new String(raw, StandardCharsets.ISO_8859_1);
                    }
                    int curRef = ref++;
                    res.strings.put(curRef, value);
                    res.stringMetas.put(curRef, new StringMeta(payloadOff, byteLen, isTwoByte));
                }
                searchFrom = ts.position();
            } catch (IOException ignored) {
            }
        }
    }

    private static int tryReadPrintableStringRun(byte[] data, int startPos, int count) {
        int pos = startPos;
        int end = data.length;
        for (int k = 0; k < count; k++) {
            if (pos >= end) return -1;
            // Read unsigned Dart stream varint (bit 7 set on terminating byte).
            int b = data[pos++] & 0xFF;
            long encoded;
            if (b > 127) {
                encoded = b - 128;
            } else {
                encoded = 0L;
                int shift = 0;
                while (true) {
                    encoded |= ((long) b) << shift;
                    shift += 7;
                    if (shift > 28 || pos >= end) return -1;
                    b = data[pos++] & 0xFF;
                    if (b > 127) {
                        encoded |= ((long) (b - 128)) << shift;
                        break;
                    }
                }
            }
            if ((encoded & 1L) != 0L) return -1; // non-canonical tail is OneByteString
            long len = encoded >>> 1;
            if (len < 1 || len > 4096 || pos + len > end) return -1;
            for (int j = 0; j < len; j++) {
                int ch = data[pos + j] & 0xFF;
                if (ch < 0x20 || ch > 0x7E) return -1;
            }
            pos += (int) len;
        }
        return pos;
    }

    private static void readFillClass(DartStream s, ClusterMeta cm, DartProfile profile, Result res) throws IOException {
        long topLevelOffset = profile.topLevelCid16 ? (1L << 16) : (1L << 20);
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            int nameRef = -1;
            int libRef = -1;
            int superTypeRef = -1;
            for (int j = 0; j < profile.classNumRefs; j++) {
                int r = s.readRef(profile.fillRefUnsigned);
                if (j == 0) nameRef = r;
                if (j == 7) libRef = r;
                if (j == 9) superTypeRef = r;
            }
            int classId = s.readTagged32();
            s.readTagged32(); // instance_size
            s.readTagged32(); // next_field_offset
            s.readTagged32(); // type_args_offset
            s.readTagged16(); // num_type_arguments
            s.readTagged16(); // num_native_fields
            s.readTagged32(); // state_bits
            boolean isPredefined = i < cm.mainCount;
            boolean isTopLevel = classId >= topLevelOffset;
            if (isPredefined || !isTopLevel) {
                s.readUnsigned64(); // unboxed bitmap
            }
            NamedObject no = new NamedObject(cm.cid, ref, nameRef, -1, -1, -1, -1);
            res.named.put(ref, no);
            ClassInfo ci = new ClassInfo(ref, nameRef, libRef, superTypeRef, classId);
            res.classes.put(ref, ci);
            res.classById.put(classId, ci);
            ref++;
        }
    }

    private static int readFillCode(DartStream s, ClusterMeta cm, DartProfile profile, int instrIdx, Result res) throws IOException {
        int ref = cm.startRef;
        boolean unsignedRef = profile.fillRefUnsigned;
        for (int i = 0; i < cm.count; i++) {
            boolean discarded = cm.discardedCodes != null && cm.discardedCodes.contains(i);
            int clusterIndex = -1;
            if (i < cm.mainCount) {
                s.readUnsigned(); // payload_info
                clusterIndex = instrIdx++;
                if (discarded) {
                    s.readRef(unsignedRef); // compressed_stackmaps
                }
            }
            int ownerRef = -1;
            if (!discarded) {
                for (int j = 0; j < profile.codeNumRefs; j++) {
                    int r = s.readRef(unsignedRef);
                    if (j == 0) ownerRef = r;
                }
            }
            res.codes.add(new CodeEntry(ref, ownerRef, clusterIndex));
            ref++;
        }
        if (profile.codeFillHasIndexRefs) {
            s.readRef(unsignedRef);
            s.readRef(unsignedRef);
        }
        return instrIdx;
    }

    private static void readFillFunctions(DartStream s, ClusterMeta cm, DartProfile profile, Result res) throws IOException {
        int ref = cm.startRef;
        boolean unsignedRef = profile.fillRefUnsigned;
        for (int i = 0; i < cm.count; i++) {
            int nameRef = -1, ownerRef = -1, dataRef = -1;
            for (int j = 0; j < profile.funcNumRefs; j++) {
                int r = s.readRef(unsignedRef);
                if (j == 0) nameRef = r;
                if (j == 1) ownerRef = r;
                if (j == 3) dataRef = r;
            }
            int codeIndex;
            if (profile.codeFillHasIndexRefs) {
                codeIndex = s.readRef(unsignedRef);
            } else {
                codeIndex = (int) s.readUnsigned();
            }
            int kindTag = s.readTagged32();
            int kind = kindTag & 0x1F;
            NamedObject no = new NamedObject(cm.cid, ref, nameRef, ownerRef, dataRef, codeIndex, kind);
            res.named.put(ref, no);
            res.functions.add(no);
            ref++;
        }
    }

    private static void readFillPatchClass(DartStream s, ClusterMeta cm, boolean unsignedRef, Result res) throws IOException {
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            int wrapped = s.readRef(unsignedRef);
            s.readRef(unsignedRef); // script
            res.named.put(ref, new NamedObject(cm.cid, ref, -1, wrapped, -1, -1, -1));
            ref++;
        }
    }

    private static void readFillClosureData(DartStream s, ClusterMeta cm, boolean unsignedRef, Result res) throws IOException {
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            int parentFunc = s.readRef(unsignedRef);
            s.readRef(unsignedRef); // closure
            s.readUnsigned(); // default_type_arguments_kind
            res.closureData.put(ref, new ClosureDataInfo(ref, parentFunc));
            ref++;
        }
    }

    private static void readFillLibrary(DartStream s, ClusterMeta cm, boolean unsignedRef, Result res) throws IOException {
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            int urlRef = -1;
            for (int j = 0; j < 10; j++) {
                int r = s.readRef(unsignedRef);
                if (j == 1) urlRef = r;
            }
            s.readTagged32(); // index
            s.readTagged16(); // num_imports
            s.readByte();     // load_state
            s.readByte();     // flags
            res.named.put(ref, new NamedObject(cm.cid, ref, urlRef, -1, -1, -1, -1));
            ref++;
        }
    }

    private static void readFillScript(DartStream s, ClusterMeta cm, boolean unsignedRef, Result res) throws IOException {
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            int urlRef = s.readRef(unsignedRef);
            s.readTagged32(); // kernel_script_index
            res.named.put(ref, new NamedObject(cm.cid, ref, urlRef, -1, -1, -1, -1));
            ref++;
        }
    }

    private static void readFillRefsWithScalars(DartStream s, ClusterMeta cm, int numRefs, boolean unsignedRef, int op0, int op1, int trailRefMode) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            for (int j = 0; j < numRefs; j++) s.readRef(unsignedRef);
            s.readTagged32(); // kind_bits (Dart 3.10+)
            if (trailRefMode == 2) s.readRefId();
        }
    }

    private static void readFillObjectPool3x(DartStream s, ClusterMeta cm, boolean unsignedRef, Result res) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            boolean keep = res.globalPool.isEmpty();
            for (long j = 0; j < len; j++) {
                int bits = s.readByte();
                int typeBits = bits & 0x0F;
                int behavior = (bits >>> 5) & 0x07;
                if (behavior == 0) {
                    if (typeBits == 0) {
                        long imm = s.readTagged64();
                        if (keep) res.globalPool.add(new PoolEntry((int) j, PoolEntry.KIND_IMMEDIATE, -1, imm));
                    } else if (typeBits == 1) {
                        int refId = s.readRef(unsignedRef);
                        if (keep) res.globalPool.add(new PoolEntry((int) j, PoolEntry.KIND_TAGGED, refId, 0L));
                    } else if (keep) {
                        res.globalPool.add(new PoolEntry((int) j, PoolEntry.KIND_NATIVE, -1, 0L));
                    }
                } else if (keep) {
                    res.globalPool.add(new PoolEntry((int) j, PoolEntry.KIND_NATIVE, -1, 0L));
                }
            }
        }
    }

    private static void skipFillArray(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            s.readRef(unsignedRef); // type_args
            for (long j = 0; j < len; j++) s.readRef(unsignedRef);
        }
    }

    private static void skipFillWeakArray(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            for (long j = 0; j < len; j++) s.readRef(unsignedRef);
        }
    }

    private static void skipFillTypeArguments(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            s.readTagged32(); // hash
            s.readUnsigned(); // nullability
            s.readRef(unsignedRef); // instantiations
            for (long j = 0; j < len; j++) s.readRef(unsignedRef);
        }
    }

    private static void skipFillExceptionHandlers(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long raw = s.readUnsigned();
            long len = raw >>> 1;
            s.readRef(unsignedRef); // handled_types
            for (long j = 0; j < len; j++) {
                s.readTagged32();
                s.readTagged16();
                s.readByte();
                s.readByte();
                s.readByte();
            }
        }
    }

    private static void skipFillContext(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            s.readRef(unsignedRef); // parent
            for (long j = 0; j < len; j++) s.readRef(unsignedRef);
        }
    }

    private static void skipFillContextScope(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            s.readByte(); // is_implicit
            long total = len * 10L;
            for (long j = 0; j < total; j++) s.readRef(unsignedRef);
        }
    }

    private static void skipFillInlineBytes(DartStream s, ClusterMeta cm, int shift) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long raw = s.readUnsigned();
            s.skip((int) (raw >>> shift));
        }
    }

    private static void skipFillRecord(DartStream s, ClusterMeta cm, boolean unsignedRef) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long numFields = s.readUnsigned() & 0xFFFFL;
            for (long j = 0; j < numFields; j++) s.readRef(unsignedRef);
        }
    }

    private static void skipFillDeltaTypedData(DartStream s, ClusterMeta cm) throws IOException {
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned() >>> 1;
            for (long j = 0; j < len; j++) s.readUnsigned();
        }
    }

    private static void skipFillTypedData(DartStream s, ClusterMeta cm, DartProfile.CidTable ct) throws IOException {
        int elemSize = typedDataElementSize(cm.cid, ct);
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            s.skip((int) (len * elemSize));
        }
    }

    private static void skipFillExternalTypedData(DartStream s, ClusterMeta cm, DartProfile.CidTable ct) throws IOException {
        int elemSize = typedDataElementSize(cm.cid, ct);
        for (int i = 0; i < cm.count; i++) {
            long len = s.readUnsigned();
            int rem = s.position() % 8;
            if (rem != 0) s.skip(8 - rem);
            s.skip((int) (len * elemSize));
        }
    }

    private static void readFillInstance(DartStream s, ClusterMeta cm, DartProfile profile, Result res) throws IOException {
        long bitmap = s.readUnsigned64();
        int headerWords = profile.compressedPointers ? 2 : 1;
        int numFields = cm.nextFieldOffsetWords - headerWords;
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            int[] fRefs = new int[numFields];
            long[] uVals = new long[numFields];
            boolean[] isUnb = new boolean[numFields];
            for (int j = 0; j < numFields; j++) {
                int wordIdx = headerWords + j;
                boolean unboxed = wordIdx < 64 && ((bitmap >>> wordIdx) & 1L) != 0L;
                isUnb[j] = unboxed;
                if (unboxed) {
                    long lo = s.readTagged32() & 0xFFFFFFFFL;
                    long hi = s.readTagged32() & 0xFFFFFFFFL;
                    uVals[j] = lo | (hi << 32);
                } else {
                    fRefs[j] = s.readRef(profile.fillRefUnsigned);
                }
            }
            res.instances.put(ref++, new InstanceInfo(ref - 1, cm.cid, headerWords, fRefs, uVals, isUnb));
        }
    }

    private static void skipFillRefs(DartStream s, int count, int numRefs, boolean unsignedRef) throws IOException {
        for (int i = 0; i < count; i++) {
            for (int j = 0; j < numRefs; j++) s.readRef(unsignedRef);
        }
    }

    private static void readFillType(DartStream s, ClusterMeta cm, DartProfile profile, Result res) throws IOException {
        int ref = cm.startRef;
        for (int i = 0; i < cm.count; i++) {
            for (int j = 0; j < profile.typeNumRefs; j++) {
                s.readRef(profile.fillRefUnsigned);
            }
            long flags = s.readUnsigned();
            int typeClassId = (int) ((flags >>> 3) & 0xFFFFFL);
            res.typeToClassId.put(ref++, typeClassId);
        }
    }

    private static void skipFillRefsScalars(DartStream s, int count, int numRefs, boolean unsignedRef, int[] ops) throws IOException {
        for (int i = 0; i < count; i++) {
            for (int j = 0; j < numRefs; j++) s.readRef(unsignedRef);
            for (int op : ops) {
                switch (op) {
                    case OP_BYTE: s.readByte(); break;
                    case OP_T16: s.readTagged16(); break;
                    case OP_T32: s.readTagged32(); break;
                    case OP_T64: s.readTagged64(); break;
                    case OP_UNS: s.readUnsigned(); break;
                    default: break;
                }
            }
        }
    }

    private static void checkCount(int count, String label) throws IOException {
        if (count < 0 || count > MAX_STEPS) {
            throw new IOException("Count out of range for " + label + ": " + count);
        }
    }

    private static boolean isInternalTypedData(int cid, DartProfile.CidTable ct) {
        return cid >= ct.typedDataInt8ArrayCid && cid < ct.byteDataViewCid
                && ((cid - ct.typedDataInt8ArrayCid) % ct.typedDataCidStride) == 0;
    }

    private static boolean isTypedDataView(int cid, DartProfile.CidTable ct) {
        if (cid == ct.byteDataViewCid) return true;
        return cid >= ct.typedDataInt8ArrayCid && cid < ct.byteDataViewCid
                && ((cid - ct.typedDataInt8ArrayCid) % ct.typedDataCidStride) == 1;
    }

    private static boolean isExternalTypedData(int cid, DartProfile.CidTable ct) {
        return cid >= ct.typedDataInt8ArrayCid && cid < ct.byteDataViewCid
                && ((cid - ct.typedDataInt8ArrayCid) % ct.typedDataCidStride) == 2;
    }

    private static boolean isCanonicalSetCid(int cid, DartProfile.CidTable ct) {
        return cid == ct.type || cid == ct.functionType || cid == ct.recordType
                || cid == ct.typeParameter;
    }

    private static boolean isSimpleAllocCid(int cid, DartProfile.CidTable ct) {
        return cid == ct.function || cid == ct.patchClass || cid == ct.closureData
                || cid == ct.ffiTrampolineData || cid == ct.field || cid == ct.script
                || cid == ct.library || cid == ct.namespace || cid == ct.typeParameters
                || cid == ct.closure || cid == ct.unlinkedCall || cid == ct.subtypeTestCache
                || cid == ct.loadingUnit || cid == ct.growableObjectArray || cid == ct.regExp || cid == ct.constMap || cid == ct.constSet
                || cid == ct.weakProperty || cid == ct.libraryPrefix || cid == ct.languageError
                || (ct.apiError > 0 && cid == ct.apiError) || (ct.unwindError > 0 && cid == ct.unwindError)
                || cid == ct.unhandledException || cid == ct.icData || cid == ct.megamorphicCache
                || cid == ct.stackTrace || cid == ct.dbl
                || cid == ct.float32x4 || cid == ct.int32x4 || cid == ct.float64x2
                || cid == ct.byteDataViewCid
                || (cid >= ct.typedDataInt8ArrayCid && cid < ct.byteDataViewCid
                && ((cid - ct.typedDataInt8ArrayCid) % ct.typedDataCidStride) != 0);
    }

    private static int typedDataElementSize(int cid, DartProfile.CidTable ct) {
        if (cid == ct.nativePointerCid || cid == ct.typedData) return 1;
        int idx = (cid - ct.typedDataInt8ArrayCid) / ct.typedDataCidStride;
        int[] sizes = {1, 1, 1, 2, 2, 4, 4, 8, 8, 4, 8, 16, 16, 16};
        if (idx >= 0 && idx < sizes.length) return sizes[idx];
        return 1;
    }
}
