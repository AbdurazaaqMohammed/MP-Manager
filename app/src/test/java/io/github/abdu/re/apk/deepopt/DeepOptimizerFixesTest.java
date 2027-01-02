package io.github.abdu.re.apk.deepopt;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali.SmaliOptions;
import com.android.tools.smali.smali2.Smali;
import com.reandroid.apk.ApkModule;
import com.reandroid.apk.DexFileInputSource;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;
import com.reandroid.arsc.chunk.xml.ResXmlElement;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;

import org.junit.Test;

import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import io.github.abdu.re.apk.deepopt.ApkValidator;
import io.github.abdu.re.apk.deepopt.DeepOptOptions;
import io.github.abdu.re.apk.deepopt.DeepOptimizer;
import io.github.abdu.re.apk.deepopt.DexIndex;
import io.github.abdu.re.apk.deepopt.DexRebuilder;
import io.github.abdu.re.apk.deepopt.EmptyMethodCascade;
import io.github.abdu.re.apk.deepopt.LivenessAnalyzer;
import io.github.abdu.re.apk.deepopt.OptimizerReport;
import io.github.abdu.re.apk.deepopt.ReachabilityAnalyzer;
import io.github.abdu.re.apk.deepopt.RepackUtil;
import io.github.abdu.re.apk.deepopt.ResourceRootScanner;
import io.github.abdu.re.apk.deepopt.ResourceTableIndex;
import io.github.abdu.ui.main.MainActivity;

/**
 * Regression tests covering Deep Optimize / Optimize APK bug classes:
 * R8 static_values + ArrayPayload + SwitchPayload resource roots,
 * kept non-private methods, VersionedParcelable/Parcelizer companions,
 * RepackUtil junk matching, LivenessAnalyzer 2addr & wide reads,
 * EmptyMethodCascade override/framework/keep guards, and DexRebuilder debug strip.
 */
public class DeepOptimizerFixesTest {

    private static DexBackedDexFile assembleDex(String... smaliSources) throws Exception {
        DexPool pool = new DexPool(Opcodes.forDexVersion(35));
        for (String src : smaliSources) {
            ClassDef cd = Smali.assemble(src, new SmaliOptions(), 35);
            assertNotNull("Smali must assemble", cd);
            pool.internClass(cd);
        }
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return new DexBackedDexFile(Opcodes.forDexVersion(35),
                Arrays.copyOf(store.getData(), store.getSize()));
    }

    @Test
    public void repackUtilMatchesSafelyAndRespectsAssets() {
        Set<String> defaults = new HashSet<>(Arrays.asList(
                "assets/audience_network.dex",
                "play-services-base.properties",
                "a.txt",
                "*.kotlin_builtins",
                "re:^META-INF/custom/.*$"
        ));

        assertTrue(RepackUtil.isJunk("assets/audience_network.dex", defaults));
        assertFalse(RepackUtil.isJunk("assets/app_config.json", defaults));
        assertFalse(RepackUtil.isJunk("assets/play-services-base.properties", defaults));

        assertTrue(RepackUtil.isJunk("play-services-base.properties", defaults));
        assertFalse(RepackUtil.isJunk("play-services-baseXproperties", defaults));

        assertTrue(RepackUtil.isJunk("a.txt", defaults));
        assertTrue(RepackUtil.isJunk("nested/a.txt", defaults));
        assertFalse(RepackUtil.isJunk("extra.txt", defaults));

        assertTrue(RepackUtil.isJunk("kotlin/kotlin.kotlin_builtins", defaults));
        assertTrue(RepackUtil.isJunk("META-INF/custom/foo", defaults));

        assertFalse(RepackUtil.isJunk("classes.dex", defaults));
        assertFalse(RepackUtil.isJunk("res/layout/a.txt", defaults));
        assertFalse(RepackUtil.isJunk("r/a.txt", defaults));
        assertFalse(RepackUtil.isJunk("AndroidManifest.xml", defaults));
        assertFalse(RepackUtil.isJunk("resources.arsc", defaults));
    }

    @Test
    public void resourceRootScannerCapturesMinifiedStaticValuesAndPayloads() throws Exception {
        TableBlock table = new TableBlock();
        PackageBlock pkg = table.newPackage(0x7F, "com.example.app");
        Entry startup = pkg.getOrCreate("", "string", "androidx_startup");
        startup.setValueAsString("androidx.startup");
        Entry arrayRes = pkg.getOrCreate("", "attr", "cardCornerRadius");
        arrayRes.setValueAsString("dimension");
        Entry switchRes = pkg.getOrCreate("", "id", "action_ok");
        switchRes.setValueAsString("ok");
        ResourceTableIndex tableIndex = ResourceTableIndex.build(table, "com.example.app");

        int startupId = startup.getResourceId();
        int attrId = arrayRes.getResourceId();
        int switchId = switchRes.getResourceId();

        String rClass =
                ".class public final Ly/b;\n" +
                ".super Ljava/lang/Object;\n" +
                ".field public static final a:I = 0x" + Integer.toHexString(startupId) + "\n";

        String mainClass =
                ".class public Lcom/example/app/Main;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public onStart()V\n" +
                "    .registers 2\n" +
                "    sget v0, Ly/b;->a:I\n" +
                "    invoke-virtual {p0, v0}, Lcom/example/app/Main;->helper(I)V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public helper(I)V\n" +
                "    .registers 4\n" +
                "    sparse-switch p1, :sswitch_data_0\n" +
                "    const/4 v0, 0x1\n" +
                "    new-array v0, v0, [I\n" +
                "    fill-array-data v0, :array_data_0\n" +
                "    :sswitch_0\n" +
                "    return-void\n" +
                "    :sswitch_data_0\n" +
                "    .sparse-switch\n" +
                "        0x" + Integer.toHexString(switchId) + " -> :sswitch_0\n" +
                "    .end sparse-switch\n" +
                "    :array_data_0\n" +
                "    .array-data 4\n" +
                "        0x" + Integer.toHexString(attrId) + "\n" +
                "    .end array-data\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(rClass, mainClass);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        Set<String> keptClasses = new HashSet<>();
        Set<String> keptMethods = new HashSet<>();
        Set<String> keptFields = new HashSet<>();
        ReachabilityAnalyzer reachability = new ReachabilityAnalyzer(
                index, keptClasses, keptMethods, keptFields, new OptimizerReport(null));
        reachability.setRoots(
                Collections.singleton("Lcom/example/app/Main;"),
                Collections.emptySet(),
                Collections.emptySet());
        reachability.run();

        assertTrue("non-private method helper must be in keptMethodKeys",
                keptMethods.contains("Lcom/example/app/Main;->helper(I)V"));

        Set<Integer> roots = new HashSet<>();
        Set<String> names = new HashSet<>();
        ResourceRootScanner.scan(index, keptClasses, keptMethods, keptFields,
                true, true, roots, names, tableIndex);

        assertTrue("static_values IntEncodedValue (R8 R$string) must be kept", roots.contains(startupId));
        assertTrue("fill-array-data ArrayPayload ID must be kept", roots.contains(attrId));
        assertTrue("sparse-switch SwitchPayload ID must be kept", roots.contains(switchId));
    }

    @Test
    public void reachabilityKeepsParcelizerForVersionedParcelable() throws Exception {
        String vpIface =
                ".class public interface abstract Landroidx/versionedparcelable/VersionedParcelable;\n" +
                ".super Ljava/lang/Object;\n";
        String model =
                ".class public Lcom/example/app/IconCompat;\n" +
                ".super Ljava/lang/Object;\n" +
                ".implements Landroidx/versionedparcelable/VersionedParcelable;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n";
        String parcelizer =
                ".class public Lcom/example/app/IconCompatParcelizer;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n";
        String entry =
                ".class public Lcom/example/app/Entry;\n" +
                ".super Ljava/lang/Object;\n" +
                ".field public icon:Lcom/example/app/IconCompat;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(vpIface, model, parcelizer, entry);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        Set<String> keptClasses = new HashSet<>();
        Set<String> keptMethods = new HashSet<>();
        Set<String> keptFields = new HashSet<>();
        ReachabilityAnalyzer ra = new ReachabilityAnalyzer(
                index, keptClasses, keptMethods, keptFields, new OptimizerReport(null));
        ra.setRoots(Collections.singleton("Lcom/example/app/Entry;"),
                Collections.emptySet(), Collections.emptySet());
        ra.run();

        assertTrue(keptClasses.contains("Lcom/example/app/IconCompatParcelizer;"));
    }

    @Test
    public void livenessPreservesTwoAddrAndWideReadProducers() throws Exception {
        String smali =
                ".class public Lcom/example/app/MathOps;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public static twoAddr(I)I\n" +
                "    .registers 3\n" +
                "    const/4 v0, 0x5\n" +
                "    add-int/2addr v0, v2\n" +
                "    return v0\n" +
                ".end method\n" +
                ".method public static wideTwoAddr(J)J\n" +
                "    .registers 5\n" +
                "    const-wide/16 v0, 0x7\n" +
                "    add-long/2addr v0, p0\n" +
                "    return-wide v0\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(smali);
        ClassDef cd = dex.getClasses().iterator().next();
        Map<String, Method> byName = new HashMap<>();
        for (Method m : cd.getMethods()) byName.put(m.getName(), m);

        Method twoAddrAfter = LivenessAnalyzer.eliminateDead(byName.get("twoAddr"), true);
        boolean foundConst5 = false;
        MethodImplementation impl1 = twoAddrAfter.getImplementation();
        assertNotNull(impl1);
        for (Instruction ins : impl1.getInstructions()) {
            if (ins instanceof NarrowLiteralInstruction n && n.getNarrowLiteral() == 5) {
                foundConst5 = true;
            }
        }
        assertTrue("const/4 v0, 0x5 must survive before add-int/2addr v0, v2", foundConst5);

        Method wideAfter = LivenessAnalyzer.eliminateDead(byName.get("wideTwoAddr"), true);
        boolean foundConst7 = false;
        MethodImplementation impl2 = wideAfter.getImplementation();
        assertNotNull(impl2);
        for (Instruction ins : impl2.getInstructions()) {
            if (ins instanceof WideLiteralInstruction w && w.getWideLiteral() == 7L) {
                foundConst7 = true;
            }
        }
        assertTrue("const-wide/16 v0, 0x7 must survive before add-long/2addr", foundConst7);
    }

    @Test
    public void emptyMethodCascadeSkipsOverriddenFrameworkAndKeepMethods() throws Exception {
        String base =
                ".class public Lcom/example/app/Base;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public emptyVirtual()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";

        String sub =
                ".class public Lcom/example/app/Sub;\n" +
                ".super Lcom/example/app/Base;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Lcom/example/app/Base;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public emptyVirtual()V\n" +
                "    .registers 2\n" +
                "    const/4 v0, 0x1\n" +
                "    invoke-static {v0}, Ljava/lang/System;->exit(I)V\n" +
                "    return-void\n" +
                ".end method\n";

        String extSub =
                ".class public Lcom/example/app/ExtChild;\n" +
                ".super Ljava/util/ArrayList;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/util/ArrayList;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public clear()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";

        String caller =
                ".class public Lcom/example/app/Caller;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public callAll(Lcom/example/app/Base;Lcom/example/app/ExtChild;)V\n" +
                "    .registers 3\n" +
                "    invoke-virtual {p1}, Lcom/example/app/Base;->emptyVirtual()V\n" +
                "    invoke-virtual {p2}, Lcom/example/app/ExtChild;->clear()V\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(base, sub, extSub, caller);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        Set<String> keptClasses = new HashSet<>();
        Set<String> keptMethods = new HashSet<>();
        Set<String> keptFields = new HashSet<>();
        Set<String> modified = new HashSet<>();
        OptimizerReport report = new OptimizerReport(null);
        ReachabilityAnalyzer ra = new ReachabilityAnalyzer(index, keptClasses, keptMethods, keptFields, report);
        ra.setRoots(new HashSet<>(Arrays.asList(
                "Lcom/example/app/Caller;",
                "Lcom/example/app/Sub;",
                "Lcom/example/app/ExtChild;"
        )), Collections.emptySet(), Collections.emptySet());
        ra.run();

        EmptyMethodCascade cascade = new EmptyMethodCascade(
                index, ra, keptClasses, keptMethods, keptFields, modified,
                report, true, 2, Collections.emptySet(), false);
        cascade.run();

        assertEquals("Neither overridden Base.emptyVirtual nor framework override ExtChild.clear may be removed",
                0, report.methodsRemoved);
    }

    @Test
    public void dexRebuilderStripsDebugInfoWhenPreserveDebugIsFalse() throws Exception {
        String smali =
                ".class public Lcom/example/app/Debugged;\n" +
                ".super Ljava/lang/Object;\n" +
                ".source \"Debugged.java\"\n" +
                ".method public run()V\n" +
                "    .registers 1\n" +
                "    .line 42\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(smali);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        ApkModule module = new ApkModule();
        module.setLoadDefaultFramework(false);
        OptimizerReport report = new OptimizerReport(null);

        DexRebuilder.rebuild(module, index,
                Collections.singleton("Lcom/example/app/Debugged;"),
                Collections.singleton("Lcom/example/app/Debugged;->run()V"),
                Collections.emptySet(),
                Collections.emptySet(),
                false, false, false, false, report);

        DexFileInputSource outDex = module.listDexFiles().iterator().next();
        byte[] outBytes;
        try (InputStream is = outDex.getInputSource().openStream();
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = is.read(buf)) != -1) bos.write(buf, 0, r);
            outBytes = bos.toByteArray();
        }
        DexBackedDexFile parsed = new DexBackedDexFile(Opcodes.forDexVersion(35), outBytes);
        ClassDef cd = parsed.getClasses().iterator().next();
        assertNull("sourceFile must be stripped", cd.getSourceFile());
        Method m = cd.getMethods().iterator().next();
        assertFalse("debug line items must be stripped",
                m.getImplementation().getDebugItems().iterator().hasNext());
    }

    @Test
    public void reachabilityKeepsArrayElementTypesAndXmlMethodDeclaringClass() throws Exception {
        String elem =
                ".class public Lcom/example/app/Elem;\n" +
                ".super Ljava/lang/Object;\n";
        String holder =
                ".class public Lcom/example/app/Holder;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public build()[Lcom/example/app/Elem;\n" +
                "    .registers 2\n" +
                "    const/4 v0, 0x1\n" +
                "    new-array v0, v0, [Lcom/example/app/Elem;\n" +
                "    return-object v0\n" +
                ".end method\n";
        String clickHandler =
                ".class public Lcom/example/app/ClickHandler;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public onButtonClick(Ljava/lang/Object;)V\n" +
                "    .registers 2\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(elem, holder, clickHandler);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        Set<String> keptClasses = new HashSet<>();
        Set<String> keptMethods = new HashSet<>();
        Set<String> keptFields = new HashSet<>();
        ReachabilityAnalyzer ra = new ReachabilityAnalyzer(
                index, keptClasses, keptMethods, keptFields, new OptimizerReport(null));
        ra.setRoots(
                Collections.singleton("Lcom/example/app/Holder;"),
                Collections.emptySet(),
                Collections.singleton("onButtonClick"));
        ra.run();

        assertTrue("Array element type Elem must be kept from [Lcom/example/app/Elem;",
                keptClasses.contains("Lcom/example/app/Elem;"));
        assertTrue("Declaring class ClickHandler must be kept for XML methodRoot",
                keptClasses.contains("Lcom/example/app/ClickHandler;"));
    }

    @Test
    public void validatorDetectsDanglingMethodAndTypeRefsAgainstOriginalIndex() throws Exception {
        String target =
                ".class public Lcom/example/app/Target;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public static ping()V\n" +
                "    .registers 0\n" +
                "    return-void\n" +
                ".end method\n";
        String caller =
                ".class public Lcom/example/app/Caller;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public run()V\n" +
                "    .registers 1\n" +
                "    invoke-static {}, Lcom/example/app/Target;->ping()V\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile origDex = assembleDex(target, caller);
        DexIndex originalIndex = new DexIndex();
        originalIndex.build(Collections.singletonMap("classes.dex", origDex));

        // Healthy output: both classes present -> passes
        ApkValidator.verifyNoDanglingRefs(originalIndex, originalIndex);

        // Broken output: Target removed while Caller still calls Target.ping()V -> must throw
        DexBackedDexFile brokenDex = assembleDex(caller);
        DexIndex rebuiltIndex = new DexIndex();
        rebuiltIndex.build(Collections.singletonMap("classes.dex", brokenDex));

        boolean threw = false;
        try {
            ApkValidator.verifyNoDanglingRefs(originalIndex, rebuiltIndex);
        } catch (IOException expected) {
            threw = expected.getMessage() != null
                    && expected.getMessage().contains("Dangling references");
        }
        assertTrue("verifyNoDanglingRefs must catch removed Target referenced by Caller", threw);
    }

    @Test
    public void reachabilityDoesNotPullUnreferencedSubclassesOnVirtualCall() throws Exception {
        String base =
                ".class public Lcom/example/app/Base;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public foo()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";
        String usedSub =
                ".class public Lcom/example/app/UsedSub;\n" +
                ".super Lcom/example/app/Base;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Lcom/example/app/Base;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public foo()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";
        String unusedSub =
                ".class public Lcom/example/app/UnusedSub;\n" +
                ".super Lcom/example/app/Base;\n" +
                ".method public constructor <init>()V\n" +
                "    .registers 1\n" +
                "    invoke-direct {p0}, Lcom/example/app/Base;-><init>()V\n" +
                "    return-void\n" +
                ".end method\n" +
                ".method public foo()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";
        String caller =
                ".class public Lcom/example/app/Caller;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public run()V\n" +
                "    .registers 2\n" +
                "    new-instance v0, Lcom/example/app/UsedSub;\n" +
                "    invoke-direct {v0}, Lcom/example/app/UsedSub;-><init>()V\n" +
                "    invoke-virtual {v0}, Lcom/example/app/Base;->foo()V\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile dex = assembleDex(base, usedSub, unusedSub, caller);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        Set<String> keptClasses = new HashSet<>();
        Set<String> keptMethods = new HashSet<>();
        Set<String> keptFields = new HashSet<>();
        ReachabilityAnalyzer ra = new ReachabilityAnalyzer(
                index, keptClasses, keptMethods, keptFields, new OptimizerReport(null));
        ra.setRoots(Collections.singleton("Lcom/example/app/Caller;"),
                Collections.emptySet(), Collections.emptySet());
        ra.run();

        assertTrue(keptClasses.contains("Lcom/example/app/UsedSub;"));
        assertTrue(keptClasses.contains("Lcom/example/app/Base;"));
        assertFalse("Virtual dispatch must NOT pull unreferenced subclass UnusedSub",
                keptClasses.contains("Lcom/example/app/UnusedSub;"));
    }

    @Test
    public void dexIndexReleaseForValidationStillDetectsDanglingRefs() throws Exception {
        String target =
                ".class public Lcom/example/app/Target;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public static ping()V\n" +
                "    .registers 0\n" +
                "    return-void\n" +
                ".end method\n";
        String caller =
                ".class public Lcom/example/app/Caller;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public run()V\n" +
                "    .registers 1\n" +
                "    invoke-static {}, Lcom/example/app/Target;->ping()V\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile origDex = assembleDex(target, caller);
        DexIndex originalIndex = new DexIndex();
        originalIndex.build(Collections.singletonMap("classes.dex", origDex));

        originalIndex.releaseForValidation();
        assertTrue("classByType must be cleared after releaseForValidation",
                originalIndex.classByType.isEmpty());
        assertTrue("originalClasses must be cleared after releaseForValidation",
                originalIndex.originalClasses.isEmpty());

        DexBackedDexFile brokenDex = assembleDex(caller);
        DexIndex rebuiltIndex = new DexIndex();
        rebuiltIndex.build(Collections.singletonMap("classes.dex", brokenDex));

        boolean threw = false;
        try {
            ApkValidator.verifyNoDanglingRefs(originalIndex, rebuiltIndex);
        } catch (IOException expected) {
            threw = expected.getMessage() != null
                    && expected.getMessage().contains("Dangling references");
        }
        assertTrue("Released DexIndex must still catch dangling references", threw);
    }

    @Test
    public void reachabilityHonorsTransferControlCancellation() throws Exception {
        String caller =
                ".class public Lcom/example/app/Caller;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public run()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";
        DexBackedDexFile dex = assembleDex(caller);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        TransferControl control = new TransferControl();
        control.cancel();

        ReachabilityAnalyzer ra = new ReachabilityAnalyzer(
                index, new HashSet<>(), new HashSet<>(), new HashSet<>(), new OptimizerReport(null));
        ra.setControl(control);
        ra.setRoots(Collections.singleton("Lcom/example/app/Caller;"),
                Collections.emptySet(), Collections.emptySet());

        boolean threw = false;
        try {
            ra.run();
        } catch (TransferCancelledException expected) {
            threw = true;
        }
        assertTrue("Cancelled TransferControl must abort ReachabilityAnalyzer", threw);
    }

    @Test
    public void dexIndexLazyClosuresAndBoundedValidationIndex() throws Exception {
        String base =
                ".class public Lcom/example/app/Base;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public ping()V\n" +
                "    .registers 1\n" +
                "    return-void\n" +
                ".end method\n";
        String sub =
                ".class public Lcom/example/app/Sub;\n" +
                ".super Lcom/example/app/Base;\n";
        String caller =
                ".class public Lcom/example/app/Caller;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public run(Lcom/example/app/Sub;)V\n" +
                "    .registers 2\n" +
                "    invoke-virtual {p1}, Lcom/example/app/Sub;->ping()V\n" +
                "    return-void\n" +
                ".end method\n";

        DexBackedDexFile origDex = assembleDex(base, sub, caller);
        DexIndex fullIndex = new DexIndex();
        fullIndex.build(Collections.singletonMap("classes.dex", origDex));

        assertTrue("allDescendants must stay lazy before getDescendants()",
                fullIndex.allDescendants.isEmpty());
        assertTrue("getDescendants must resolve Sub lazily",
                fullIndex.getDescendants("Lcom/example/app/Base;").contains("Lcom/example/app/Sub;"));
        assertTrue("getAncestors must resolve Base lazily",
                fullIndex.getAncestors("Lcom/example/app/Sub;").contains("Lcom/example/app/Base;"));

        fullIndex.releaseForValidation();

        com.android.tools.smali.dexlib2.iface.reference.MethodReference pingRef =
                (com.android.tools.smali.dexlib2.iface.reference.MethodReference)
                        ((com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction)
                                assembleDex(caller).getClasses().iterator().next()
                                        .getMethods().iterator().next()
                                        .getImplementation().getInstructions().iterator().next())
                                .getReference();

        DexIndex validRebuilt = new DexIndex();
        validRebuilt.indexForValidation(origDex);
        assertTrue(validRebuilt.hasOriginalClass("Lcom/example/app/Base;"));
        assertEquals("Lcom/example/app/Base;->ping()V", validRebuilt.resolveMethodKey(pingRef));

        DexBackedDexFile brokenDex = assembleDex(sub, caller);
        DexIndex brokenRebuilt = new DexIndex();
        brokenRebuilt.indexForValidation(brokenDex);
        assertFalse("brokenRebuilt.hasOriginalClass must report Base missing",
                brokenRebuilt.hasOriginalClass("Lcom/example/app/Base;"));
        assertNull("Missing Base.ping must resolve to null on broken index",
                brokenRebuilt.resolveMethodKey(pingRef));

        File dir = Files.createTempDirectory("deepopt-val").toFile();
        File brokenApk = new File(dir, "broken.apk");
        try {
            DexPool pool = new DexPool(Opcodes.forDexVersion(35));
            for (ClassDef cd : brokenDex.getClasses()) pool.internClass(cd);
            MemoryDataStore store = new MemoryDataStore();
            pool.writeTo(store);
            AndroidManifestBlock manifest = new AndroidManifestBlock();
            manifest.setPackageName("com.example.app");
            try (ApkModule mod = new ApkModule()) {
                mod.setLoadDefaultFramework(false);
                mod.setManifest(manifest);
                mod.add(new ByteInputSource(Arrays.copyOf(store.getData(), store.getSize()), "classes.dex"));
                mod.writeApk(brokenApk);
            }
            boolean threw = false;
            try {
                ApkValidator.validate(brokenApk, fullIndex, Collections.emptySet(),
                        Collections.emptySet(), Collections.emptySet(), null, null, true, null);
            } catch (IOException expected) {
                threw = expected.getMessage() != null
                        && expected.getMessage().contains("Dangling references");
            }
            assertTrue("Streaming ApkValidator must reject broken APK with dangling refs", threw);
        } finally {
            brokenApk.delete();
            dir.delete();
        }
    }

    @Test
    public void dexIndexHarvestMatchingStringsFiltersUnrelatedStrings() throws Exception {
        String smali =
                ".class public Lcom/example/app/Strings;\n" +
                ".super Ljava/lang/Object;\n" +
                ".method public run()V\n" +
                "    .registers 2\n" +
                "    const-string v0, \"kept_icon\"\n" +
                "    const-string v1, \"unrelated_log_text\"\n" +
                "    return-void\n" +
                ".end method\n";
        DexBackedDexFile dex = assembleDex(smali);
        DexIndex index = new DexIndex();
        index.build(Collections.singletonMap("classes.dex", dex));

        Set<String> matched = index.harvestMatchingStrings(
                Collections.singletonMap("classes.dex", dex),
                Collections.singleton("kept_icon"));
        assertTrue(matched.contains("kept_icon"));
        assertFalse(matched.contains("unrelated_log_text"));
        assertEquals(1, matched.size());
    }

    @Test
    public void deepOptimizerFastPathWhenDexPruningDisabled() throws Exception {
        File dir = Files.createTempDirectory("deepopt-fast").toFile();
        File inApk = new File(dir, "in.apk");
        File outApk1 = new File(dir, "out_keep_debug.apk");
        File outApk2 = new File(dir, "out_strip_debug.apk");
        try {
            TableBlock table = new TableBlock();
            PackageBlock pkg = table.newPackage(0x7F, "com.example.fast");
            Entry used = pkg.getOrCreate("", "string", "used_label");
            used.setValueAsString("Hello");
            Entry unused = pkg.getOrCreate("", "string", "unused_label");
            unused.setValueAsString("Dead");

            AndroidManifestBlock manifest = new AndroidManifestBlock();
            manifest.setPackageName("com.example.fast");
            ResXmlElement app = manifest.getOrCreateApplicationElement();
            ResXmlElement activity = app.newElement("activity");
            activity.getOrCreateAndroidAttribute("name", AndroidManifestBlock.ID_name)
                    .setValueAsString(".MainActivity");

            String mainSmali =
                    ".class public Lcom/example/fast/MainActivity;\n" +
                    ".super Ljava/lang/Object;\n" +
                    ".source \"MainActivity.java\"\n" +
                    ".method public getRes()I\n" +
                    "    .registers 2\n" +
                    "    .line 12\n" +
                    "    const v0, 0x" + Integer.toHexString(used.getResourceId()) + "\n" +
                    "    return v0\n" +
                    ".end method\n";
            DexBackedDexFile dex = assembleDex(mainSmali);
            byte[] dexBytes;
            DexPool pool = new DexPool(Opcodes.forDexVersion(35));
            for (ClassDef cd : dex.getClasses()) pool.internClass(cd);
            MemoryDataStore store = new MemoryDataStore();
            pool.writeTo(store);
            dexBytes = Arrays.copyOf(store.getData(), store.getSize());

            try (ApkModule mod = new ApkModule()) {
                mod.setLoadDefaultFramework(false);
                mod.setManifest(manifest);
                mod.setTableBlock(table);
                mod.add(new ByteInputSource(dexBytes, "classes.dex"));
                mod.writeApk(inApk);
            }

            DeepOptOptions optsKeepDebug = new DeepOptOptions();
            optsKeepDebug.removeClasses = false;
            optsKeepDebug.removeMethods = false;
            optsKeepDebug.removeFields = false;
            optsKeepDebug.removeResources = true;
            optsKeepDebug.preserveDebug = true;
            optsKeepDebug.verifyOutput = true;

            OptimizerReport r1 = DeepOptimizer.optimizeWithReport(inApk, outApk1, null, optsKeepDebug, null);
            assertFalse("Fast path with preserveDebug=true must pass validation", r1.fellBackToRepack);
            assertTrue("Unused resource must be swept on fast path", r1.entriesRemoved > 0);
            try (ApkModule verified = ApkModule.loadApkFile(outApk1)) {
                verified.setLoadDefaultFramework(false);
                ResourceTableIndex idx1 = ResourceTableIndex.build(verified.getTableBlock(), "com.example.fast");
                assertFalse(idx1.byId(used.getResourceId()).iterator().next().isNull());
                ResourceEntry unusedEntry = idx1.byId(unused.getResourceId());
                boolean unusedHasLive = false;
                if (unusedEntry != null) {
                    for (Entry cfg : unusedEntry) {
                        if (cfg != null && !cfg.isNull()) {
                            unusedHasLive = true;
                            break;
                        }
                    }
                }
                assertFalse("Unused resource must have no live entries after fast-path sweep", unusedHasLive);
            }

            DeepOptOptions optsStripDebug = new DeepOptOptions();
            optsStripDebug.removeClasses = false;
            optsStripDebug.removeMethods = false;
            optsStripDebug.removeFields = false;
            optsStripDebug.removeResources = true;
            optsStripDebug.preserveDebug = false;
            optsStripDebug.verifyOutput = true;

            OptimizerReport r2 = DeepOptimizer.optimizeWithReport(inApk, outApk2, null, optsStripDebug, null);
            assertFalse("Fast path with preserveDebug=false must pass validation", r2.fellBackToRepack);
            try (ApkModule verified = ApkModule.loadApkFile(outApk2)) {
                verified.setLoadDefaultFramework(false);
                DexFileInputSource df = verified.listDexFiles().iterator().next();
                byte[] outDexBytes;
                try (InputStream is = df.getInputSource().openStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int len;
                    while ((len = is.read(buf)) != -1) bos.write(buf, 0, len);
                    outDexBytes = bos.toByteArray();
                }
                DexBackedDexFile parsed = new DexBackedDexFile(Opcodes.forDexVersion(35), outDexBytes);
                ClassDef cd = parsed.getClasses().iterator().next();
                assertNull("sourceFile must be stripped on streaming fast path", cd.getSourceFile());
            }
        } finally {
            outApk1.delete();
            outApk2.delete();
            inApk.delete();
            dir.delete();
        }
    }
}
