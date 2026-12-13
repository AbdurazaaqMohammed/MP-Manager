package io.github.abdurazaaqmohammed.re.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.reandroid.arsc.array.ResValueMapArray;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.value.AttributeDataFormat;
import com.reandroid.arsc.value.AttributeType;
import com.reandroid.arsc.value.Entry;
import com.reandroid.arsc.value.ResTableMapEntry;
import com.reandroid.arsc.value.ResValueMap;
import com.reandroid.arsc.value.ValueType;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.github.abdurazaaqmohammed.re.apk.ArscCompareEngine.ComparedEntry;
import io.github.abdurazaaqmohammed.re.apk.ArscCompareEngine.Options;
import io.github.abdurazaaqmohammed.re.apk.ArscCompareEngine.Status;

/** JVM unit tests for {@link ArscCompareEngine}. */
public class ArscCompareEngineTest {

    private static TableBlock buildBasicTable(String appName, int colorData, boolean withArabic) {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.demo");
        pkg.getOrCreate("", "string", "app_name").setValueAsString(appName);
        pkg.getOrCreate("", "color", "accent").setValueAsRaw(ValueType.COLOR_RGB8, colorData);
        pkg.getOrCreate("", "bool", "enabled").setValueAsBoolean(true);
        if (withArabic) {
            pkg.getOrCreate("-ar", "string", "app_name").setValueAsString(appName + " AR");
        }
        return table;
    }

    private static Map<String, Status> toStatusMap(List<ComparedEntry> entries) {
        Map<String, Status> map = new LinkedHashMap<>();
        for (ComparedEntry e : entries) {
            map.put(e.path, e.status);
        }
        return map;
    }

    @Test
    public void identicalTablesProduceNoDifferences() throws Exception {
        ArscCompareEngine engine = new ArscCompareEngine(new Options(true, true, false));
        engine.loadLeftTable(buildBasicTable("Demo", 0xFF112233, true));
        engine.loadRightTable(buildBasicTable("Demo", 0xFF112233, true));

        List<ComparedEntry> diffs = engine.computeDifferences(null);
        assertTrue(diffs.isEmpty());
    }

    @Test
    public void detectsAddedRemovedChangedConfigsAndTypeInfo() throws Exception {
        TableBlock left = buildBasicTable("Old App", 0xFF112233, false);
        TableBlock right = buildBasicTable("New App", 0xFF112233, true);
        right.getPackageBlockById(0x7F).getOrCreate("-v21", "color", "accent")
                .setValueAsRaw(ValueType.COLOR_RGB8, 0xFF445566);
        left.getPackageBlockById(0x7F).getOrCreate("", "dimen", "gap")
                .setValueAsRaw(ValueType.DIMENSION, 0x00001001);

        ArscCompareEngine engine = new ArscCompareEngine(new Options(true, true, false));
        engine.loadLeftTable(left);
        engine.loadRightTable(right);

        Map<String, Status> map = toStatusMap(engine.computeDifferences(null));
        assertEquals(Status.CHANGED, map.get("com.example.demo/string/string"));
        assertEquals(Status.ADDED, map.get("com.example.demo/string/string-ar"));
        assertEquals(Status.ADDED, map.get("com.example.demo/color/color-v21"));
        assertEquals(Status.REMOVED, map.get("com.example.demo/dimen/dimen"));
        assertEquals(Status.REMOVED, map.get("com.example.demo/dimen/type-info"));
        assertFalse(map.containsKey("com.example.demo/color/color"));

        String leftStrings = engine.textLeft("com.example.demo/string/string");
        String rightStrings = engine.textRight("com.example.demo/string/string");
        assertTrue(leftStrings.contains("<string name=\"app_name\">Old App</string>"));
        assertTrue(rightStrings.contains("<string name=\"app_name\">New App</string>"));
    }

    @Test
    public void serializesComplexBagsAndPreservesArrayOrder() throws Exception {
        TableBlock left = buildComplexTable(false);
        TableBlock right = buildComplexTable(true);

        ArscCompareEngine engine = new ArscCompareEngine(new Options(true, false, false));
        engine.loadLeftTable(left);
        engine.loadRightTable(right);

        Map<String, Status> map = toStatusMap(engine.computeDifferences(null));
        assertEquals(Status.CHANGED, map.get("com.example.demo/style/style"));
        assertEquals(Status.CHANGED, map.get("com.example.demo/plurals/plurals"));
        assertEquals(Status.CHANGED, map.get("com.example.demo/array/array"));
        assertEquals(Status.CHANGED, map.get("com.example.demo/attr/attr"));

        String styleRight = engine.textRight("com.example.demo/style/style");
        assertTrue(styleRight.contains("parent=\"@style/BaseStyle\""));
        assertTrue(styleRight.contains("<item name=\"accentAttr\">NewValue</item>"));

        String pluralsRight = engine.textRight("com.example.demo/plurals/plurals");
        assertTrue(pluralsRight.contains("<item quantity=\"one\">1 item</item>"));
        assertTrue(pluralsRight.contains("<item quantity=\"other\">%d items v2</item>"));

        String arrayLeft = engine.textLeft("com.example.demo/array/array");
        String arrayRight = engine.textRight("com.example.demo/array/array");
        assertTrue(arrayLeft.indexOf("Alpha") < arrayLeft.indexOf("Beta"));
        assertTrue(arrayRight.indexOf("Beta") < arrayRight.indexOf("Alpha"));

        String attrRight = engine.textRight("com.example.demo/attr/attr");
        assertTrue(attrRight.contains("format=\"enum\"") || attrRight.contains("<enum name="));
        assertTrue(attrRight.contains("<enum name=\"mode_b\" value=\"2\""));
    }

    private static TableBlock buildComplexTable(boolean modified) {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.demo");

        Entry baseStyle = pkg.getOrCreate("", "style", "BaseStyle");
        baseStyle.ensureComplex(true);

        Entry attrName = pkg.getOrCreate("", "attr", "accentAttr");
        attrName.ensureComplex(true);
        ResValueMapArray attrMaps = attrName.getResValueMapArray();
        ResValueMap fmt = attrMaps.createNext();
        fmt.setAttributeType(AttributeType.FORMATS);
        fmt.setValueType(ValueType.DEC);
        fmt.setData(AttributeDataFormat.STRING.getMask() | AttributeDataFormat.ENUM.getMask());
        ResValueMap enumA = attrMaps.createNext();
        Entry enumModeA = pkg.getOrCreate("", "id", "mode_a");
        enumA.setNameId(enumModeA.getResourceId());
        enumA.setValueType(ValueType.DEC);
        enumA.setData(1);
        if (modified) {
            ResValueMap enumB = attrMaps.createNext();
            Entry enumModeB = pkg.getOrCreate("", "id", "mode_b");
            enumB.setNameId(enumModeB.getResourceId());
            enumB.setValueType(ValueType.DEC);
            enumB.setData(2);
        }

        Entry childStyle = pkg.getOrCreate("", "style", "ChildStyle");
        childStyle.ensureComplex(true);
        ResTableMapEntry styleMap = childStyle.getResTableMapEntry();
        styleMap.setParentId(baseStyle.getResourceId());
        ResValueMap styleItem = childStyle.getResValueMapArray().createNext();
        styleItem.setNameId(attrName.getResourceId());
        styleItem.setValueAsString(modified ? "NewValue" : "OldValue");

        Entry plurals = pkg.getOrCreate("", "plurals", "count_items");
        plurals.ensureComplex(true);
        ResValueMapArray plMaps = plurals.getResValueMapArray();
        ResValueMap one = plMaps.createNext();
        one.setAttributeType(AttributeType.ONE);
        one.setValueAsString("1 item");
        ResValueMap other = plMaps.createNext();
        other.setAttributeType(AttributeType.OTHER);
        other.setValueAsString(modified ? "%d items v2" : "%d items");

        Entry array = pkg.getOrCreate("", "array", "letters");
        array.ensureComplex(true);
        ResValueMapArray arrMaps = array.getResValueMapArray();
        ResValueMap first = arrMaps.createNext();
        first.setArrayIndex(1);
        first.setValueAsString(modified ? "Beta" : "Alpha");
        ResValueMap second = arrMaps.createNext();
        second.setArrayIndex(2);
        second.setValueAsString(modified ? "Alpha" : "Beta");

        return table;
    }

    @Test
    public void ignoreResourceIdsSuppressesShiftedIdNoiseInConfigsAndDetectsWhenDisabled() throws Exception {
        TableBlock leftColor = new TableBlock();
        PackageBlock lcp = leftColor.newPackage(0x7F, "com.example.shift");
        Entry lsTarget = lcp.getOrCreate("", "string", "target");
        lsTarget.setValueAsString("Target");
        Entry lcRef = lcp.getOrCreate("", "color", "ref_color");
        lcRef.setValueAsReference(lsTarget.getResourceId());

        // Same entries in color, but extra string added first shifts string/target's resource ID
        TableBlock rightColorClean = new TableBlock();
        PackageBlock rcpClean = rightColorClean.newPackage(0x7F, "com.example.shift");
        rcpClean.getOrCreate("", "string", "dummy").setValueAsString("Dummy");
        Entry rsTargetClean = rcpClean.getOrCreate("", "string", "target");
        rsTargetClean.setValueAsString("Target");
        Entry rcRefClean = rcpClean.getOrCreate("", "color", "ref_color");
        rcRefClean.setValueAsReference(rsTargetClean.getResourceId());

        ArscCompareEngine ignoreEngine = new ArscCompareEngine(new Options(true, true, false));
        ignoreEngine.loadLeftTable(leftColor);
        ignoreEngine.loadRightTable(rightColorClean);
        Map<String, Status> ignoreMap = toStatusMap(ignoreEngine.computeDifferences(null));
        assertFalse("color XML should ignore shifted target hex ID when ref resolves by name",
                ignoreMap.containsKey("com.example.shift/color/color"));
        assertEquals(Status.CHANGED, ignoreMap.get("com.example.shift/string/type-info"));
        String ignoreTypeInfo = ignoreEngine.textRight("com.example.shift/string/type-info");
        assertTrue(ignoreTypeInfo.contains("<entry name=\"dummy\" />"));
        assertFalse(ignoreTypeInfo.contains("id=\"0x"));

        ArscCompareEngine strictEngine = new ArscCompareEngine(new Options(false, true, false));
        strictEngine.loadLeftTable(leftColor);
        strictEngine.loadRightTable(rightColorClean);
        Map<String, Status> strictMap = toStatusMap(strictEngine.computeDifferences(null));
        assertEquals(Status.CHANGED, strictMap.get("com.example.shift/color/color"));
        assertTrue(strictEngine.textRight("com.example.shift/color/color").contains("id=\"0x"));
        assertTrue(strictEngine.textRight("com.example.shift/string/type-info").contains("id=\"0x"));

        // Pure ID swap with identical names and values must produce zero diffs when ignoreResourceIds=true
        TableBlock pureLeft = new TableBlock();
        PackageBlock plp = pureLeft.newPackage(0x7F, "com.example.pure");
        Entry lAlpha = plp.getOrCreate("", "string", "alpha");
        lAlpha.setValueAsString("A");
        plp.getOrCreate("", "string", "beta").setValueAsString("B");
        plp.getOrCreate("", "color", "ref_alpha").setValueAsReference(lAlpha.getResourceId());

        TableBlock pureRight = new TableBlock();
        PackageBlock prp = pureRight.newPackage(0x7F, "com.example.pure");
        prp.getOrCreate("", "string", "beta").setValueAsString("B");
        Entry rAlpha = prp.getOrCreate("", "string", "alpha");
        rAlpha.setValueAsString("A");
        prp.getOrCreate("", "color", "ref_alpha").setValueAsReference(rAlpha.getResourceId());

        ArscCompareEngine pureIgnoreEngine = new ArscCompareEngine(new Options(true, true, false));
        pureIgnoreEngine.loadLeftTable(pureLeft);
        pureIgnoreEngine.loadRightTable(pureRight);
        assertTrue(pureIgnoreEngine.computeDifferences(null).isEmpty());
        assertFalse(pureIgnoreEngine.textLeft("com.example.pure/string/type-info").contains("id=\"0x"));

        ArscCompareEngine pureStrictEngine = new ArscCompareEngine(new Options(false, true, false));
        pureStrictEngine.loadLeftTable(pureLeft);
        pureStrictEngine.loadRightTable(pureRight);
        Map<String, Status> pureStrictMap = toStatusMap(pureStrictEngine.computeDifferences(null));
        assertEquals(Status.CHANGED, pureStrictMap.get("com.example.pure/color/color"));
        assertEquals(Status.CHANGED, pureStrictMap.get("com.example.pure/string/type-info"));
        assertTrue(pureStrictEngine.textLeft("com.example.pure/string/type-info").contains("id=\"0x"));
    }

    @Test
    public void typeInfoAndStringPoolOptionsControlNodes() throws Exception {
        TableBlock left = buildBasicTable("One", 0xFF111111, false);
        TableBlock right = buildBasicTable("Two", 0xFF111111, false);

        ArscCompareEngine noExtras = new ArscCompareEngine(new Options(true, false, false));
        noExtras.loadLeftTable(left);
        noExtras.loadRightTable(right);
        Map<String, Status> map1 = toStatusMap(noExtras.computeDifferences(null));
        assertEquals(1, map1.size());
        assertEquals(Status.CHANGED, map1.get("com.example.demo/string/string"));

        ArscCompareEngine withPool = new ArscCompareEngine(new Options(true, false, true));
        withPool.loadLeftTable(left);
        withPool.loadRightTable(right);
        Map<String, Status> map2 = toStatusMap(withPool.computeDifferences(null));
        assertEquals(Status.CHANGED, map2.get("string-pool"));
        assertTrue(withPool.textLeft("string-pool").contains("<string>One</string>"));
        assertTrue(withPool.textRight("string-pool").contains("<string>Two</string>"));
    }

    @Test
    public void loadsStandaloneArscAndApkZipFilesAndReleasesState() throws Exception {
        File tmpDir = Files.createTempDirectory("arsc_cmp_files").toFile();
        try {
            File arscFile = new File(tmpDir, "old.arsc");
            TableBlock leftTable = buildBasicTable("Old", 0xFF000001, false);
            leftTable.refresh();
            try (FileOutputStream fos = new FileOutputStream(arscFile)) {
                leftTable.writeBytes(fos);
            }

            File apkFile = new File(tmpDir, "new.apk");
            TableBlock rightTable = buildBasicTable("NewFromApk", 0xFF000001, false);
            rightTable.refresh();
            byte[] rightBytes = rightTable.getBytes();
            try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(apkFile))) {
                zos.putNextEntry(new ZipEntry("resources.arsc"));
                zos.write(rightBytes);
                zos.closeEntry();
            }

            ArscCompareEngine engine = new ArscCompareEngine(new Options(true, true, false));
            engine.loadLeft(arscFile, null);
            engine.loadRight(apkFile, null);
            Map<String, Status> map = toStatusMap(engine.computeDifferences(null));
            assertEquals(Status.CHANGED, map.get("com.example.demo/string/string"));
            assertTrue(engine.textRight("com.example.demo/string/string").contains("NewFromApk"));

            engine.release();
            assertEquals("", engine.textLeft("com.example.demo/string/string"));
            assertEquals("", engine.textRight("com.example.demo/string/string"));
        } finally {
            File[] files = tmpDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            tmpDir.delete();
        }
    }

    @Test
    public void concurrentLoadsDoNotCorruptSharedCharsetDecoders() throws Exception {
        File tmpDir = Files.createTempDirectory("arsc_cmp_concurrent").toFile();
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            File leftFile = new File(tmpDir, "left.arsc");
            TableBlock leftTable = new TableBlock();
            PackageBlock lp = leftTable.newPackage(0x7F, "com.example.concurrent");
            for (int i = 0; i < 320; i++) {
                String value = (i % 3 == 0)
                        ? ("\u0627\u0644\u0639\u0631\u0628\u064a\u0629 item " + i)
                        : ("Ascii string value #" + i);
                lp.getOrCreate("", "string", "item_" + i).setValueAsString(value);
            }
            leftTable.refresh();
            try (FileOutputStream fos = new FileOutputStream(leftFile)) {
                leftTable.writeBytes(fos);
            }

            File rightFile = new File(tmpDir, "right.arsc");
            TableBlock rightTable = new TableBlock();
            PackageBlock rp = rightTable.newPackage(0x7F, "com.example.concurrent");
            for (int i = 0; i < 320; i++) {
                String value = (i == 150)
                        ? "Changed concurrent item"
                        : ((i % 3 == 0)
                            ? ("\u0627\u0644\u0639\u0631\u0628\u064a\u0629 item " + i)
                            : ("Ascii string value #" + i));
                rp.getOrCreate("", "string", "item_" + i).setValueAsString(value);
            }
            rightTable.refresh();
            try (FileOutputStream fos = new FileOutputStream(rightFile)) {
                rightTable.writeBytes(fos);
            }

            for (int iter = 0; iter < 8; iter++) {
                ArscCompareEngine engine = new ArscCompareEngine(new Options(true, true, false));
                CountDownLatch ready = new CountDownLatch(4);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<?>> futures = new ArrayList<>(4);
                for (int t = 0; t < 4; t++) {
                    final boolean loadLeft = (t % 2 == 0);
                    futures.add(pool.submit(() -> {
                        ready.countDown();
                        start.await();
                        if (loadLeft) {
                            engine.loadLeft(leftFile, null);
                        } else {
                            engine.loadRight(rightFile, null);
                        }
                        return null;
                    }));
                }
                ready.await();
                start.countDown();
                for (Future<?> f : futures) {
                    f.get();
                }
                Map<String, Status> diffs = toStatusMap(engine.computeDifferences(null));
                assertEquals(Status.CHANGED, diffs.get("com.example.concurrent/string/string"));
                assertEquals(1, diffs.size());
                engine.release();
            }
        } finally {
            pool.shutdownNow();
            File[] files = tmpDir.listFiles();
            if (files != null) {
                for (File f : files) f.delete();
            }
            tmpDir.delete();
        }
    }
}
