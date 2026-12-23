package io.github.abdurazaaqmohammed.re.dart;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Version-specific Dart AOT snapshot profile and class ID (CID) table.
 * Recognizes verified Dart 2.10 through 3.13 snapshot hashes (from aotopsy).
 * Full ObjectHeader cluster parsing is enabled for Dart 3.4.3 through 3.13.0.
 */
public final class DartProfile {
    public static final int TAG_STYLE_CID_INT32 = 0;
    public static final int TAG_STYLE_CID_SHIFT1 = 1;
    public static final int TAG_STYLE_OBJECT_HEADER = 2;

    public static final int INSTR_IMAGE_LEGACY_210 = 0;
    public static final int INSTR_IMAGE_SECTION_40 = 1;
    public static final int INSTR_IMAGE_SECTION_64 = 2;

    public final String dartVersion;
    public final int headerFields;
    public final int tagStyle;
    public final int classIdTagPos;
    public final int classIdTagSize;
    public final int canonicalBitPos;
    public final boolean compressedPointers;
    public final boolean fillRefUnsigned;
    public final boolean preCanonicalSplit;
    public final boolean splitCanonical;
    public final boolean noCanonicalSetData;
    public final boolean codeIndexOneBased;
    public final int codeNumRefs;
    public final int funcNumRefs;
    public final int closureDataNumRefs;
    public final int classNumRefs;
    public final int typeNumRefs;
    public final int funcTypeNumRefs;
    public final int typeParamNumRefs;
    public final int dataImageAlignment;
    public final int imageHeaderSize;
    public final int instructionsImageLayout;
    public final int objectStoreAotFieldCount;
    public final boolean classAllocFixedSize;
    public final boolean closureAllocHasLength;
    public final boolean codeFillHasIndexRefs;
    public final boolean initialFieldTable;
    public final boolean sharedInitialFieldTable;
    public final boolean topLevelCid16;
    public final boolean oldPoolFormat;
    public final boolean oldStringFormat;
    public final CidTable cids;

    public static final class CidTable {
        public int cls, patchClass, function, typeParameters, closureData, ffiTrampolineData;
        public int field, script, library, namespace, kernelProgramInfo;
        public int weakSerializationReference, weakArray, code, objectPool;
        public int pcDescriptors, codeSourceMap, compressedStackMaps, localVarDescriptors;
        public int exceptionHandlers, context, contextScope, sentinel;
        public int singleTargetCache, monomorphicSmiableCall, callSiteData, unlinkedCall;
        public int icData, megamorphicCache, subtypeTestCache, loadingUnit;
        public int apiError, languageError, unhandledException, unwindError;
        public int instance, libraryPrefix, typeArguments, type, functionType;
        public int recordType, typeParameter, typeRef, closure;
        public int mint, dbl, float32x4, int32x4, float64x2, record;
        public int typedData, externalTypedData, typedDataView;
        public int capability, receivePort, sendPort, stackTrace, suspendState;
        public int regExp, weakProperty, weakReference, futureOr, userTag, transferableTypedData;
        public int map, constMap, set, constSet, array, immutableArray, growableObjectArray;
        public int string, oneByteString, twoByteString;
        public int typedDataInt8ArrayCid, byteDataViewCid, typedDataCidStride;
        public int ffiMarkerFirstCid, ffiMarkerLastCid, nativePointerCid, numPredefinedCids;
    }

    private static final Map<String, String> HASH_TO_VERSION = new HashMap<>();

    static {
        // Dart 2.10 - 2.19 (verified hashes from aotopsy version.go)
        HASH_TO_VERSION.put("8ee4ef7a67df9845fba331734198a953", "2.10.0"); // Flutter 1.22.6
        HASH_TO_VERSION.put("5b97292b25f0a715613b7a28e0734f77", "2.12.0"); // Flutter 2.0.0
        HASH_TO_VERSION.put("e4a09dbf2bb120fe4674e0576617a0dc", "2.13.0"); // Flutter 2.2.0
        HASH_TO_VERSION.put("34f6eec64e9371856eaaa278ccf56538", "2.13.0"); // Flutter 2.2.0-10.1.pre
        HASH_TO_VERSION.put("7a5b240780941844bae88eca5dbaa7b8", "2.13.0"); // Flutter 2.3.0
        HASH_TO_VERSION.put("9cf77f4405212c45daf608e1cd646852", "2.14.0"); // Flutter 2.5.0
        HASH_TO_VERSION.put("adf563436d12ba0d50ea5beb7f3be1bb", "2.15.0"); // Flutter 2.8.0
        HASH_TO_VERSION.put("d56742caf7b3b3f4bd2df93a9bbb5503", "2.16.0"); // Flutter 2.16.0-134.1.beta
        HASH_TO_VERSION.put("1441d6b13b8623fa7fbf61433abebd31", "2.17.6"); // Flutter 2.17.0
        HASH_TO_VERSION.put("b0e899ec5a90e4661501f0b69e9dd70f", "2.18.0"); // Flutter 3.3.0-0.1.pre
        HASH_TO_VERSION.put("b6d0a1f034d158b0d37b51d559379697", "2.18.0"); // Flutter 3.3.10
        HASH_TO_VERSION.put("501ef5cbd64ca70b6b42672346af6a8a", "2.19.0"); // Flutter 3.7.0
        HASH_TO_VERSION.put("adb4292f3ec25074ca70abcd2d5c7251", "2.19.0"); // Flutter 3.7.12

        // Dart 3.0 - 3.3
        HASH_TO_VERSION.put("aa64af18e7d086041ac127cc4bc50c5e", "3.0.5");  // Dart 3.0.0-3.0.2
        HASH_TO_VERSION.put("90b56a561f70cd55e972cb49b79b3d8b", "3.0.5");  // Flutter 3.10.4
        HASH_TO_VERSION.put("7dbbeeb8ef7b91338640dca3927636de", "3.1.0");  // Flutter 3.13.9
        HASH_TO_VERSION.put("f71c76320d35b65f1164dbaa6d95fe09", "3.2.5");  // Flutter 3.16.0
        HASH_TO_VERSION.put("ee1eb666c76a5cb7746faf39d0b97547", "3.3.0");  // Flutter 3.19.0

        // Dart 3.4 - 3.13 (TagStyleObjectHeader, full parser support)
        HASH_TO_VERSION.put("d20a1be77c3d3c41b2a5accaee1ce549", "3.4.3");  // Flutter 3.22.0
        HASH_TO_VERSION.put("80a49c7111088100a233b2ae788e1f48", "3.5.0");  // Flutter 3.24.0
        HASH_TO_VERSION.put("f956f595844a2f845a55707faaaa51e4", "3.6.2");  // Flutter 3.27.1
        HASH_TO_VERSION.put("d91c0e6f35f0eb2e44124e8f42aa44a7", "3.7.0");  // Flutter 3.29.3
        HASH_TO_VERSION.put("830f4f59e7969c70b595182826435c19", "3.8.1");  // Flutter 3.32.0
        HASH_TO_VERSION.put("97ff04a728735e6b6b098bdf983faaba", "3.9.2");  // Flutter 3.35.1
        HASH_TO_VERSION.put("1ce86630892e2dca9a8543fdb8ed8e22", "3.10.7"); // Flutter 3.38.4
        HASH_TO_VERSION.put("78da37fed6bf1489361a312568249f3f", "3.11.0"); // Flutter 3.41.1
        HASH_TO_VERSION.put("41be3daaabd524b8aa7423bc24584957", "3.12.2"); // Flutter 3.44.0 (Dart 3.12.0)
        HASH_TO_VERSION.put("ace654289f5abc240509fc941453ebc5", "3.12.2"); // Flutter 3.44.7 (Dart 3.12.2)
        HASH_TO_VERSION.put("0451907c2eaa8467e848c0067bfe8ed4", "3.13.0"); // Flutter 3.47.0
    }

    private DartProfile(String dartVersion, CidTable cids, int objectStoreFields,
                        int instrLayout, boolean classAllocFixed, boolean closureAllocLen,
                        boolean codeIndexRefs) {
        this(dartVersion, cids, objectStoreFields, instrLayout, classAllocFixed,
                closureAllocLen, codeIndexRefs, TAG_STYLE_OBJECT_HEADER);
    }

    private DartProfile(String dartVersion, CidTable cids, int objectStoreFields,
                        int instrLayout, boolean classAllocFixed, boolean closureAllocLen,
                        boolean codeIndexRefs, int tagStyle) {
        this.dartVersion = dartVersion;
        this.headerFields = 5;
        this.tagStyle = tagStyle;
        this.classIdTagPos = 12;
        this.classIdTagSize = 20;
        this.canonicalBitPos = 1;
        this.compressedPointers = true;
        this.fillRefUnsigned = false;
        this.preCanonicalSplit = false;
        this.splitCanonical = false;
        this.noCanonicalSetData = false;
        this.codeIndexOneBased = true;
        this.codeNumRefs = 6;
        this.funcNumRefs = 4;
        this.closureDataNumRefs = 2;
        this.classNumRefs = 13;
        this.typeNumRefs = 3;
        this.funcTypeNumRefs = 6;
        this.typeParamNumRefs = 3;
        this.dataImageAlignment = 64;
        this.imageHeaderSize = 64;
        this.instructionsImageLayout = instrLayout;
        this.objectStoreAotFieldCount = objectStoreFields;
        this.classAllocFixedSize = classAllocFixed;
        this.closureAllocHasLength = closureAllocLen;
        this.codeFillHasIndexRefs = codeIndexRefs;
        this.initialFieldTable = true;
        this.sharedInitialFieldTable = true;
        this.topLevelCid16 = false;
        this.oldPoolFormat = false;
        this.oldStringFormat = false;
        this.cids = cids;
    }

    /** Returns the recognized Dart version string for a snapshot hash, or "" if unknown. */
    public static String versionForHash(String hash) {
        if (hash == null || hash.isEmpty()) return "";
        String v = HASH_TO_VERSION.get(hash.trim().toLowerCase(Locale.US));
        return v != null ? v : "";
    }

    public static int knownHashCount() {
        return HASH_TO_VERSION.size();
    }

    public static DartProfile forSnapshotHash(String hash) {
        String version = versionForHash(hash);
        if (version.isEmpty()) return null;
        return forVersion(version);
    }

    public static DartProfile forVersion(String version) {
        if (version == null) return null;
        switch (version) {
            case "3.1.0":
                return new DartProfile(version, buildCidsV325(), 233, INSTR_IMAGE_SECTION_40, false, false, false, TAG_STYLE_CID_SHIFT1);
            case "3.2.5":
                return new DartProfile(version, buildCidsV325(), 232, INSTR_IMAGE_SECTION_40, false, false, false, TAG_STYLE_CID_SHIFT1);
            case "3.3.0":
                return new DartProfile(version, buildCidsV325(), 233, INSTR_IMAGE_SECTION_40, false, false, false, TAG_STYLE_CID_SHIFT1);
            case "3.4.3":
                return new DartProfile(version, buildCidsV343(), 232, INSTR_IMAGE_SECTION_40, false, false, false);
            case "3.5.0":
                return new DartProfile(version, buildCidsV343(), 229, INSTR_IMAGE_SECTION_64, false, false, false);
            case "3.6.2":
            case "3.7.0":
            case "3.8.1":
                return new DartProfile(version, buildCidsV362(), 233, INSTR_IMAGE_SECTION_64, false, false, false);
            case "3.9.2":
                return new DartProfile(version, buildCidsV392(), 235, INSTR_IMAGE_SECTION_64, false, false, false);
            case "3.10.7":
                return new DartProfile(version, buildCidsV392(), 241, INSTR_IMAGE_SECTION_64, false, false, false);
            case "3.11.0":
                return new DartProfile(version, buildCidsV392(), 242, INSTR_IMAGE_SECTION_64, false, false, false);
            case "3.12.2":
                return new DartProfile(version, buildCidsV392(), 244, INSTR_IMAGE_SECTION_64, false, false, false);
            case "3.13.0":
                return new DartProfile(version, buildCidsV3130(), 171, INSTR_IMAGE_SECTION_64, true, true, true);
            default:
                return null;
        }
    }

    private static CidTable buildCidsV325() {
        CidTable c = buildCidsV343();
        c.objectPool = 21; c.pcDescriptors = 22; c.codeSourceMap = 23;
        c.compressedStackMaps = 24;
        return c;
    }

    private static CidTable buildCidsV343() {
        CidTable c = new CidTable();
        c.cls = 5; c.patchClass = 6; c.function = 7; c.typeParameters = 8;
        c.closureData = 9; c.ffiTrampolineData = 10; c.field = 11; c.script = 12;
        c.library = 13; c.namespace = 14; c.kernelProgramInfo = 15;
        c.weakSerializationReference = 16; c.weakArray = 17;
        c.code = 18; c.objectPool = 22; c.pcDescriptors = 23; c.codeSourceMap = 24;
        c.compressedStackMaps = 25; c.exceptionHandlers = 27; c.context = 28;
        c.contextScope = 29; c.sentinel = 30; c.singleTargetCache = 31;
        c.unlinkedCall = 32; c.monomorphicSmiableCall = 33; c.callSiteData = 34;
        c.icData = 35; c.megamorphicCache = 36; c.subtypeTestCache = 37;
        c.loadingUnit = 38; c.languageError = 41; c.unhandledException = 42;
        c.instance = 44; c.libraryPrefix = 45; c.typeArguments = 46;
        c.type = 48; c.functionType = 49; c.recordType = 50; c.typeParameter = 51;
        c.closure = 56; c.mint = 60; c.dbl = 61;
        c.float32x4 = 63; c.int32x4 = 64; c.float64x2 = 65; c.record = 66;
        c.typedData = 68; c.externalTypedData = 69; c.typedDataView = 70;
        c.capability = 73; c.receivePort = 74; c.sendPort = 75;
        c.stackTrace = 76; c.suspendState = 77; c.regExp = 78;
        c.weakProperty = 79; c.weakReference = 80; c.futureOr = 82;
        c.userTag = 83; c.transferableTypedData = 84;
        c.map = 85; c.constMap = 86; c.set = 87; c.constSet = 88;
        c.array = 89; c.immutableArray = 90; c.growableObjectArray = 91;
        c.string = 92; c.oneByteString = 93; c.twoByteString = 94;
        c.typedDataInt8ArrayCid = 111; c.byteDataViewCid = 167; c.typedDataCidStride = 4;
        c.ffiMarkerFirstCid = 96; c.ffiMarkerLastCid = 108;
        c.nativePointerCid = 1; c.numPredefinedCids = 174;
        return c;
    }

    private static CidTable buildCidsV362() {
        CidTable c = buildCidsV392();
        c.unlinkedCall = 33; c.monomorphicSmiableCall = 34; c.callSiteData = 35;
        return c;
    }

    private static CidTable buildCidsV392() {
        CidTable c = new CidTable();
        c.cls = 5; c.patchClass = 6; c.function = 7; c.typeParameters = 8;
        c.closureData = 9; c.ffiTrampolineData = 10; c.field = 11; c.script = 12;
        c.library = 13; c.namespace = 14; c.kernelProgramInfo = 15;
        c.weakSerializationReference = 16; c.weakArray = 17;
        c.code = 18; c.objectPool = 23; c.pcDescriptors = 24; c.codeSourceMap = 25;
        c.compressedStackMaps = 26; c.exceptionHandlers = 28; c.context = 29;
        c.contextScope = 30; c.sentinel = 31; c.singleTargetCache = 32;
        c.monomorphicSmiableCall = 33; c.callSiteData = 34; c.unlinkedCall = 35;
        c.icData = 36; c.megamorphicCache = 37; c.subtypeTestCache = 38;
        c.loadingUnit = 39; c.languageError = 42; c.unhandledException = 43;
        c.instance = 45; c.libraryPrefix = 46; c.typeArguments = 47;
        c.type = 49; c.functionType = 50; c.recordType = 51; c.typeParameter = 52;
        c.closure = 57; c.mint = 61; c.dbl = 62;
        c.float32x4 = 64; c.int32x4 = 65; c.float64x2 = 66; c.record = 67;
        c.typedData = 69; c.externalTypedData = 70; c.typedDataView = 71;
        c.capability = 74; c.receivePort = 75; c.sendPort = 76;
        c.stackTrace = 77; c.suspendState = 78; c.regExp = 79;
        c.weakProperty = 80; c.weakReference = 81; c.futureOr = 83;
        c.userTag = 84; c.transferableTypedData = 85;
        c.map = 86; c.constMap = 87; c.set = 88; c.constSet = 89;
        c.array = 90; c.immutableArray = 91; c.growableObjectArray = 92;
        c.string = 93; c.oneByteString = 94; c.twoByteString = 95;
        c.typedDataInt8ArrayCid = 112; c.byteDataViewCid = 168; c.typedDataCidStride = 4;
        c.ffiMarkerFirstCid = 97; c.ffiMarkerLastCid = 109;
        c.nativePointerCid = 1; c.numPredefinedCids = 175;
        return c;
    }

    private static CidTable buildCidsV3130() {
        CidTable c = buildCidsV392();
        c.typedDataInt8ArrayCid = 113; c.byteDataViewCid = 169;
        c.ffiMarkerFirstCid = 98; c.ffiMarkerLastCid = 110;
        c.numPredefinedCids = 176;
        c.localVarDescriptors = 27; c.apiError = 41; c.unwindError = 44;
        return c;
    }

    public int decodeTagCid(int tag) {
        if (tagStyle == TAG_STYLE_OBJECT_HEADER) {
            return (tag >>> classIdTagPos) & ((1 << classIdTagSize) - 1);
        } else if (tagStyle == TAG_STYLE_CID_SHIFT1) {
            return tag >>> 1;
        }
        return tag;
    }

    public boolean decodeTagCanonical(int tag) {
        if (tagStyle == TAG_STYLE_OBJECT_HEADER) {
            return ((tag >>> canonicalBitPos) & 1) != 0;
        } else if (tagStyle == TAG_STYLE_CID_SHIFT1) {
            return (tag & 1) != 0;
        }
        return false;
    }
}
