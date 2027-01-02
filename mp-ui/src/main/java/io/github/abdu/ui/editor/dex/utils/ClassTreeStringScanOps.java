package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import io.github.abdu.util.misc.AppExecutors;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

// ClassTree constant-string scan bodies. Bodies move verbatim from ClassTree.
public final class ClassTreeStringScanOps {

    public static List<String> getAllStrings(ClassTree host) {
        List<ClassDef> defs;
        synchronized (host.classMap) {
            defs = new ArrayList<>(host.classMap.values());
        }

        int numThreads = Math.max(2, Math.min(6, Runtime.getRuntime().availableProcessors() - 1));
        HashSet<String> allStrings = new HashSet<>(Math.max(256, defs.size() * 3));
        ExecutorService pool = AppExecutors.fixedWorkerPool(numThreads);
        try {
            final int chunk = Math.max(1, (defs.size() + numThreads - 1) / numThreads);
            List<Future<HashSet<String>>> futures = new ArrayList<>(numThreads);
            for (int start = 0; start < defs.size(); start += chunk) {
                final List<ClassDef> part = defs.subList(start, Math.min(start + chunk, defs.size()));
                futures.add(pool.submit(() -> {
                    HashSet<String> local = new HashSet<>(Math.max(128, part.size() * 3));
                    collectStringsFromClasses(host, part, local);
                    return local;
                }));
            }
            for (Future<HashSet<String>> f : futures) {
                try {
                    allStrings.addAll(f.get());
                } catch (Exception ignored) {
                }
            }
        } finally {
            pool.shutdownNow();
        }

        List<String> result = new ArrayList<>(allStrings);
        Collections.sort(result);
        return result;
    }

    public static void collectStringsFromClasses(ClassTree host, List<ClassDef> classDefs, Set<String> allStrings) {
        for (ClassDef classDef : classDefs) {
            for (Field field : classDef.getFields()) {
                EncodedValue initialValue = field.getInitialValue();
                if (initialValue instanceof StringEncodedValue) {
                    allStrings.add(((StringEncodedValue) initialValue).getValue());
                }
            }

            for (Method method : classDef.getMethods()) {
                MethodImplementation impl = method.getImplementation();
                if (impl != null) {
                    for (Instruction inst : impl.getInstructions()) {
                        Opcode op = inst.getOpcode();
                        if (op == Opcode.CONST_STRING || op == Opcode.CONST_STRING_JUMBO) {
                            Reference ref = ((ReferenceInstruction) inst).getReference();
                            if (ref instanceof StringReference) {
                                allStrings.add(((StringReference) ref).getString());
                            }
                        }
                    }
                }
            }

            collectStringsFromAnnotations(host, classDef.getAnnotations(), allStrings);
        }
    }

    public static void collectStringsFromAnnotations(ClassTree host, Set<? extends Annotation> annotations, Set<String> allStrings) {
        if (annotations == null) return;
        for (Annotation annotation : annotations) {
            for (AnnotationElement element : annotation.getElements()) {
                collectStringsFromEncodedValue(host, element.getValue(), allStrings);
            }
        }
    }

    public static void collectStringsFromEncodedValue(ClassTree host, EncodedValue value, Set<String> allStrings) {
        if (value instanceof StringEncodedValue) {
            allStrings.add(((StringEncodedValue) value).getValue());
        } else if (value instanceof AnnotationEncodedValue) {
            for (AnnotationElement element : ((AnnotationEncodedValue) value).getElements()) {
                collectStringsFromEncodedValue(host, element.getValue(), allStrings);
            }
        } else if (value instanceof ArrayEncodedValue) {
            for (EncodedValue subValue : ((ArrayEncodedValue) value).getValue()) {
                collectStringsFromEncodedValue(host, subValue, allStrings);
            }
        }
    }
}
