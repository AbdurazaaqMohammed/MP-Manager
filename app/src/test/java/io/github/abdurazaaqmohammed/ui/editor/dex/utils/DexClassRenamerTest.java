package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.immutable.ImmutableAnnotation;
import com.android.tools.smali.dexlib2.immutable.ImmutableAnnotationElement;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableExceptionHandler;
import com.android.tools.smali.dexlib2.immutable.ImmutableField;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.ImmutableTryBlock;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21c;
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction35c;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableCallSiteReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodHandleReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodProtoReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference;
import com.android.tools.smali.dexlib2.immutable.value.ImmutableArrayEncodedValue;
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue;

import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import io.github.abdu.ui.editor.dex.utils.DexClassRenamer;

public class DexClassRenamerTest {

    @Test
    public void validationRejectsInvalidNamesAndCollisions() {
        Set<String> allClasses = Set.of("a/a", "a/b", "com/old/One", "com/old/sub/Two", "com/new/sub/Two");

        assertEquals(DexClassRenamer.ValidationError.EMPTY,
                DexClassRenamer.validate("a/a", "   ", false, allClasses).error());
        assertEquals(DexClassRenamer.ValidationError.INVALID_NAME,
                DexClassRenamer.validate("a/a", "a/bad;name", false, allClasses).error());
        assertEquals(DexClassRenamer.ValidationError.INVALID_NAME,
                DexClassRenamer.validate("a/a", "a/bad name", false, allClasses).error());
        assertEquals(DexClassRenamer.ValidationError.SAME_NAME,
                DexClassRenamer.validate("a/a", "a.a", false, allClasses).error());
        assertEquals(DexClassRenamer.ValidationError.NO_CLASSES_IN_PACKAGE,
                DexClassRenamer.validate("missing/pkg", "other/pkg", true, allClasses).error());

        DexClassRenamer.ValidationResult classCollision =
                DexClassRenamer.validate("a/a", "a/b", false, allClasses);
        assertEquals(DexClassRenamer.ValidationError.TARGET_EXISTS, classCollision.error());
        assertEquals("a/b", classCollision.conflictClass());

        DexClassRenamer.ValidationResult pkgCollision =
                DexClassRenamer.validate("com/old", "com.new", true, allClasses);
        assertEquals(DexClassRenamer.ValidationError.TARGET_EXISTS, pkgCollision.error());
        assertEquals("com/new/sub/Two", pkgCollision.conflictClass());

        DexClassRenamer.ValidationResult okSingle =
                DexClassRenamer.validate("a/a", " /b.c/Renamed/ ", false, allClasses);
        assertEquals(DexClassRenamer.ValidationError.NONE, okSingle.error());
        assertEquals("b/c/Renamed", okSingle.normalizedTarget());

        // Self-nesting package move is safe because targets don't collide with unrelated classes.
        DexClassRenamer.ValidationResult nestedMove =
                DexClassRenamer.validate("com/old", "com/old/moved", true, allClasses);
        assertEquals(DexClassRenamer.ValidationError.NONE, nestedMove.error());
    }

    @Test
    public void singleClassRenameRewritesDescriptorsAndCountsAccurately() {
        String smali = ""
                + "# classes.dex\n\n"
                + ".class public La/a;\n"
                + ".super La/a;\n"
                + ".implements La/a;\n"
                + ".source \"a.java\"\n\n"
                + ".annotation system Ldalvik/annotation/MemberClasses;\n"
                + "    value = {\n"
                + "        La/a;\n"
                + "    }\n"
                + ".end annotation\n\n"
                + ".field public ref:La/a;\n"
                + ".field public arr:[La/a;\n\n"
                + ".method public foo(ILa/a;Z[La/a;)La/a;\n"
                + "    .registers 4\n"
                + "    .local v0, \"x\":La/a;\n"
                + "    const-class v0, La/a;\n"
                + "    new-instance v1, La/a;\n"
                + "    check-cast v1, [La/a;\n"
                + "    invoke-virtual {v0, v1}, La/a;->bar(ZLa/a;)[La/a;\n"
                + "    :try_start_0\n"
                + "    return-object v0\n"
                + "    :try_end_0\n"
                + "    .catch La/a; {:try_start_0 .. :try_end_0} :catch_0\n"
                + "    :catch_0\n"
                + "    return-object v0\n"
                + ".end method\n";

        DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(
                smali, Map.of("a/a", "a/t"), false);

        assertEquals(17, rr.replacements());
        assertFalse(rr.text().contains("La/a;"));
        assertTrue(rr.text().contains(".class public La/t;"));
        assertTrue(rr.text().contains(".method public foo(ILa/t;Z[La/t;)La/t;"));
        assertTrue(rr.text().contains(".local v0, \"x\":La/t;"));
        assertTrue(rr.text().contains("invoke-virtual {v0, v1}, La/t;->bar(ZLa/t;)[La/t;"));
        assertTrue(rr.text().contains(".catch La/t;"));
        assertTrue(rr.text().contains(".source \"a.java\""));
    }

    @Test
    public void boundarySafetyPreventsCorruptingSimilarNamesAndComments() {
        String smali = ""
                + ".class public Lfoo/a/a;\n"
                + ".super La/aa;\n"
                + ".implements La/a$1;\n"
                + ".field public bad:Lfoo/a/a;\n"
                + "# comment mentions La/a; and a/a\n"
                + ".method public m()V\n"
                + "    .registers 2\n"
                + "    const-string v0, \"data/app\"\n"
                + "    const-string v1, \"hello a.a world\"\n"
                + "    invoke-static {}, Lfoo/a/a;->x()La/aa;\n"
                + "    return-void\n"
                + ".end method\n";

        DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(
                smali, Map.of("a/a", "a/t"), true);

        assertEquals(0, rr.replacements());
        assertEquals(smali, rr.text());
    }

    @Test
    public void modifyCommonStringsControlsLiteralsWhileSignatureAnnotationsAlwaysUpdate() {
        String smali = ""
                + ".class public LCaller;\n"
                + ".super Ljava/lang/Object;\n"
                + ".annotation system Ldalvik/annotation/Signature;\n"
                + "    value = {\n"
                + "        \"La/a<\",\n"
                + "        \"TT;>;\",\n"
                + "        \"<T:La/a;>Ljava/util/List<La/a;>;\",\n"
                + "        \"(ILa/a;TL;)La/a<TT;>;\"\n"
                + "    }\n"
                + ".end annotation\n"
                + ".field public static s1:Ljava/lang/String; = \"a.a\"\n"
                + ".method public m()V\n"
                + "    .registers 3\n"
                + "    .local v0, \"v\":Ljava/util/List;, \"Ljava/util/List<La/a;>;\"\n"
                + "    .local v1, null:Ljava/util/List;, \"Ljava/util/List<La/a;>;\"\n"
                + "    const-string v0, \"a.a\"\n"
                + "    const-string v1, \"a/a\"\n"
                + "    const-string/jumbo v0, \"La/a;\"\n"
                + "    const-string v1, \"[La/a;\"\n"
                + "    const-string v0, \"[[La/a;\"\n"
                + "    const-string v1, \"[La.a;\"\n"
                + "    return-void\n"
                + ".end method\n";

        DexClassRenamer.RewriteResult off = DexClassRenamer.rewriteSmali(
                smali, Map.of("a/a", "a/t"), false);
        assertEquals(7, off.replacements());
        assertTrue(off.text().contains("\"La/t<\""));
        assertTrue(off.text().contains("\"<T:La/t;>Ljava/util/List<La/t;>;\""));
        assertTrue(off.text().contains("\"(ILa/t;TL;)La/t<TT;>;\""));
        assertTrue(off.text().contains(".local v0, \"v\":Ljava/util/List;, \"Ljava/util/List<La/t;>;\""));
        assertTrue(off.text().contains(".local v1, null:Ljava/util/List;, \"Ljava/util/List<La/t;>;\""));
        // Runtime common class-name strings remain unchanged when toggle is off.
        assertTrue(off.text().contains("const-string v0, \"a.a\""));
        assertTrue(off.text().contains("const-string v1, \"a/a\""));
        assertTrue(off.text().contains("const-string/jumbo v0, \"La/a;\""));

        DexClassRenamer.RewriteResult on = DexClassRenamer.rewriteSmali(
                smali, Map.of("a/a", "a/t"), true);
        assertEquals(14, on.replacements());
        assertTrue(on.text().contains(".field public static s1:Ljava/lang/String; = \"a.t\""));
        assertTrue(on.text().contains("const-string v0, \"a.t\""));
        assertTrue(on.text().contains("const-string v1, \"a/t\""));
        assertTrue(on.text().contains("const-string/jumbo v0, \"La/t;\""));
        assertTrue(on.text().contains("const-string v1, \"[La/t;\""));
        assertTrue(on.text().contains("const-string v0, \"[[La/t;\""));
        assertTrue(on.text().contains("const-string v1, \"[La.t;\""));
    }

    @Test
    public void packageRenameExcludesSiblingPrefixDirectories() {
        List<String> all = List.of("com/old/One", "com/old/sub/Two", "com/older/Keep");
        Map<String, String> renameMap = DexClassRenamer.buildRenameMap("com/old", "com/new", true, all);

        assertEquals(2, renameMap.size());
        assertEquals("com/new/One", renameMap.get("com/old/One"));
        assertEquals("com/new/sub/Two", renameMap.get("com/old/sub/Two"));
        assertFalse(renameMap.containsKey("com/older/Keep"));

        String smali = ""
                + ".class public Lcom/older/Keep;\n"
                + ".super Ljava/lang/Object;\n"
                + ".field public o:Lcom/old/One;\n"
                + ".field public t:Lcom/old/sub/Two;\n";
        DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(smali, renameMap, true);
        assertEquals(2, rr.replacements());
        assertTrue(rr.text().contains(".class public Lcom/older/Keep;"));
        assertTrue(rr.text().contains("Lcom/new/One;"));
        assertTrue(rr.text().contains("Lcom/new/sub/Two;"));
    }

    @Test
    public void classDefPrefilterDetectsAllReferenceKinds() {
        Map<String, String> map = Map.of("a/a", "a/t");
        DexClassRenamer.RenameContext ctxOff = DexClassRenamer.prepare(map, false);
        DexClassRenamer.RenameContext ctxOn = DexClassRenamer.prepare(map, true);

        ImmutableClassDef unrelated = new ImmutableClassDef(
                "LOther;", 0, "Ljava/lang/Object;", null, null, null, null, null);
        assertFalse(DexClassRenamer.classMayReference(unrelated, ctxOn));

        ImmutableClassDef superRef = new ImmutableClassDef(
                "LSub;", 0, "La/a;", null, null, null, null, null);
        assertTrue(DexClassRenamer.classMayReference(superRef, ctxOff));

        ImmutableClassDef arrayFieldRef = new ImmutableClassDef(
                "LHolder;", 0, "Ljava/lang/Object;", null, null, null,
                List.of(new ImmutableField("LHolder;", "f", "[[La/a;", 0, null, null, null)),
                null);
        assertTrue(DexClassRenamer.classMayReference(arrayFieldRef, ctxOff));

        ImmutableClassDef sigAnnRef = new ImmutableClassDef(
                "LSig;", 0, "Ljava/lang/Object;", null, null,
                List.of(new ImmutableAnnotation(0, "Ldalvik/annotation/Signature;",
                        List.of(new ImmutableAnnotationElement("value",
                                new ImmutableArrayEncodedValue(List.of(
                                        new ImmutableStringEncodedValue("Ljava/util/List<La/a;>;"))))))),
                null, null);
        assertTrue(DexClassRenamer.classMayReference(sigAnnRef, ctxOff));

        ImmutableMethod strMethod = new ImmutableMethod(
                "LStrOnly;", "run", List.of(new ImmutableMethodParameter("I", null, null)), "V", 0,
                null, null,
                new ImmutableMethodImplementation(
                        1,
                        List.of(new ImmutableInstruction21c(Opcode.CONST_STRING, 0, new ImmutableStringReference("a.a"))),
                        null, null));
        ImmutableClassDef strOnlyDef = new ImmutableClassDef(
                "LStrOnly;", 0, "Ljava/lang/Object;", null, null, null, null, List.of(strMethod));
        assertFalse(DexClassRenamer.classMayReference(strOnlyDef, ctxOff));
        assertTrue(DexClassRenamer.classMayReference(strOnlyDef, ctxOn));

        ImmutableMethod catchMethod = new ImmutableMethod(
                "LCatch;", "run", Collections.emptyList(), "V", 0, null, null,
                new ImmutableMethodImplementation(
                        1,
                        List.of(new ImmutableInstruction21c(Opcode.CONST_CLASS, 0, new ImmutableTypeReference("Ljava/lang/String;"))),
                        List.of(new ImmutableTryBlock(0, 1, List.of(new ImmutableExceptionHandler("La/a;", 1)))),
                        null));
        ImmutableClassDef catchDef = new ImmutableClassDef(
                "LCatch;", 0, "Ljava/lang/Object;", null, null, null, null, List.of(catchMethod));
        assertTrue(DexClassRenamer.classMayReference(catchDef, ctxOff));

        ImmutableCallSiteReference protoOnlyCallSite = new ImmutableCallSiteReference(
                "cs0",
                new ImmutableMethodHandleReference(4, new ImmutableMethodReference(
                        "Ljava/lang/invoke/LambdaMetafactory;", "metafactory", Collections.emptyList(), "Ljava/lang/invoke/CallSite;")),
                "apply",
                new ImmutableMethodProtoReference(List.of("La/a;"), "V"),
                Collections.emptyList());
        ImmutableMethod invokeCustomMethod = new ImmutableMethod(
                "LInvokeCustomHolder;", "run", Collections.emptyList(), "V", 0, null, null,
                new ImmutableMethodImplementation(
                        1,
                        List.of(new ImmutableInstruction35c(Opcode.INVOKE_CUSTOM, 1, 0, 0, 0, 0, 0, protoOnlyCallSite)),
                        null, null));
        ImmutableClassDef invokeCustomDef = new ImmutableClassDef(
                "LInvokeCustomHolder;", 0, "Ljava/lang/Object;", null, null, null, null, List.of(invokeCustomMethod));
        assertTrue(DexClassRenamer.classMayReference(invokeCustomDef, ctxOff));
    }

    @Test
    public void invokeCustomAndBootstrapAtDescriptorAreRewritten() {
        String smali = ""
                + ".class public LCaller;\n"
                + ".super Ljava/lang/Object;\n"
                + ".method public m()V\n"
                + "    .registers 2\n"
                + "    invoke-custom {p0}, call_site_0(\"run\", (La/a;)La/a;)@La/a;->bootstrap(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;\n"
                + "    return-void\n"
                + ".end method\n";

        DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(
                smali, Map.of("a/a", "a/t"), false);

        assertEquals(3, rr.replacements());
        assertTrue(rr.text().contains("call_site_0(\"run\", (La/t;)La/t;)@La/t;->bootstrap("));
    }

    @Test
    public void genericThrowsSignatureAndAnnotationCommentSafety() {
        String smali = ""
                + ".class public LCaller;\n"
                + ".super Ljava/lang/Object;\n"
                + ".annotation system Ldalvik/annotation/Signature;\n"
                + "    value = {\n"
                + "        \"()V^La/a;^La/a;\"\n"
                + "    }\n"
                + ".end annotation\n"
                + ".annotation runtime LOther; # ignore Ljava/lang/Object; or Ldalkvik/annotation/Signature;\n"
                + "    value = \"()V^La/a;\"\n"
                + ".end annotation\n"
                + ".annotation runtime LOther2; # Ldalkvik/annotation/Signature; comment: Ldalvik/annotation/Signature;\n"
                + "    value = \"La/a<\"\n"
                + ".end annotation\n";

        DexClassRenamer.RewriteResult rr = DexClassRenamer.rewriteSmali(
                smali, Map.of("a/a", "a/t"), false);

        assertEquals(2, rr.replacements());
        assertTrue(rr.text().contains("\"()V^La/t;^La/t;\""));
        assertTrue(rr.text().contains("value = \"()V^La/a;\""));
        assertTrue(rr.text().contains("value = \"La/a<\""));
    }
}
