package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.debug.SetSourceFile;
import com.android.tools.smali.dexlib2.iface.debug.StartLocal;
import com.android.tools.smali.dexlib2.iface.instruction.DualReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.CallSiteReference;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodHandleReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodProtoReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EnumEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.FieldEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodHandleEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodTypeEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.TypeEncodedValue;

import java.util.Set;

/**
 * Satellite of SearchFragment: per-class reference scan against matched strings.
 * Bodies moved byte-identical; classReferencesAnyString widened instance to static.
 */
final class DexReferenceScan {

    private DexReferenceScan() {
    }
    static boolean classReferencesAnyString(ClassDef classDef, Set<String> matched) {
        try {
            if (matched.contains(classDef.getType())) return true;
            String sup = classDef.getSuperclass();
            if (sup != null && matched.contains(sup)) return true;
            String src = classDef.getSourceFile();
            if (src != null && matched.contains(src)) return true;
            for (String iface : classDef.getInterfaces()) {
                if (matched.contains(iface)) return true;
            }
            if (annotationsContainAny(classDef.getAnnotations(), matched)) return true;

            for (Field field : classDef.getFields()) {
                if (matched.contains(field.getName()) || matched.contains(field.getType())) return true;
                if (encodedValueContainsAny(field.getInitialValue(), matched)) return true;
                if (annotationsContainAny(field.getAnnotations(), matched)) return true;
            }

            for (Method method : classDef.getMethods()) {
                if (matched.contains(method.getName()) || matched.contains(method.getReturnType())) return true;
                for (MethodParameter param : method.getParameters()) {
                    if (matched.contains(param.getType())) return true;
                    String pName = param.getName();
                    if (pName != null && matched.contains(pName)) return true;
                    if (annotationsContainAny(param.getAnnotations(), matched)) return true;
                }
                if (annotationsContainAny(method.getAnnotations(), matched)) return true;
                MethodImplementation impl = method.getImplementation();
                if (impl != null) {
                    for (Instruction inst : impl.getInstructions()) {
                        if (inst instanceof ReferenceInstruction refInst) {
                            if (referenceContainsAny(refInst.getReference(), matched)) return true;
                        }
                        if (inst instanceof DualReferenceInstruction dual) {
                            if (referenceContainsAny(dual.getReference2(), matched)) return true;
                        }
                    }
                    for (TryBlock<? extends ExceptionHandler> tb : impl.getTryBlocks()) {
                        for (ExceptionHandler eh : tb.getExceptionHandlers()) {
                            String exType = eh.getExceptionType();
                            if (exType != null && matched.contains(exType)) return true;
                        }
                    }
                    for (DebugItem dbg : impl.getDebugItems()) {
                        if (dbg instanceof StartLocal local) {
                            String ln = local.getName();
                            String lt = local.getType();
                            String ls = local.getSignature();
                            if ((ln != null && matched.contains(ln))
                                    || (lt != null && matched.contains(lt))
                                    || (ls != null && matched.contains(ls))) {
                                return true;
                            }
                        } else if (dbg instanceof SetSourceFile ssf) {
                            String sf = ssf.getSourceFile();
                            if (sf != null && matched.contains(sf)) return true;
                        }
                    }
                }
            }
            return false;
        } catch (Exception ignored) {
            return true;
        }
    }

    private static boolean annotationsContainAny(Set<? extends Annotation> annotations, Set<String> matched) {
        if (annotations == null) return false;
        for (Annotation a : annotations) {
            if (matched.contains(a.getType())) return true;
            for (AnnotationElement e : a.getElements()) {
                if (matched.contains(e.getName())) return true;
                if (encodedValueContainsAny(e.getValue(), matched)) return true;
            }
        }
        return false;
    }

    private static boolean encodedValueContainsAny(EncodedValue v, Set<String> matched) {
        if (v == null) return false;
        if (v instanceof StringEncodedValue sv) return matched.contains(sv.getValue());
        if (v instanceof TypeEncodedValue tv) return matched.contains(tv.getValue());
        if (v instanceof FieldEncodedValue fv) return referenceContainsAny(fv.getValue(), matched);
        if (v instanceof EnumEncodedValue ev) return referenceContainsAny(ev.getValue(), matched);
        if (v instanceof MethodEncodedValue mv) return referenceContainsAny(mv.getValue(), matched);
        if (v instanceof MethodTypeEncodedValue mtv) return referenceContainsAny(mtv.getValue(), matched);
        if (v instanceof MethodHandleEncodedValue) return true;
        if (v instanceof AnnotationEncodedValue av) {
            if (matched.contains(av.getType())) return true;
            for (AnnotationElement e : av.getElements()) {
                if (matched.contains(e.getName())) return true;
                if (encodedValueContainsAny(e.getValue(), matched)) return true;
            }
            return false;
        }
        if (v instanceof ArrayEncodedValue arr) {
            for (EncodedValue sub : arr.getValue()) {
                if (encodedValueContainsAny(sub, matched)) return true;
            }
            return false;
        }
        return false;
    }

    private static boolean referenceContainsAny(Reference ref, Set<String> matched) {
        if (ref == null) return false;
        if (ref instanceof StringReference sr) return matched.contains(sr.getString());
        if (ref instanceof TypeReference tr) return matched.contains(tr.getType());
        if (ref instanceof FieldReference fr) {
            return matched.contains(fr.getDefiningClass())
                    || matched.contains(fr.getName())
                    || matched.contains(fr.getType());
        }
        if (ref instanceof MethodReference mr) {
            if (matched.contains(mr.getDefiningClass())
                    || matched.contains(mr.getName())
                    || matched.contains(mr.getReturnType())) {
                return true;
            }
            for (CharSequence p : mr.getParameterTypes()) {
                if (matched.contains(p.toString())) return true;
            }
            return false;
        }
        if (ref instanceof MethodProtoReference pr) {
            if (matched.contains(pr.getReturnType())) return true;
            for (CharSequence p : pr.getParameterTypes()) {
                if (matched.contains(p.toString())) return true;
            }
            return false;
        }
        return ref instanceof CallSiteReference || ref instanceof MethodHandleReference;
    }
}
