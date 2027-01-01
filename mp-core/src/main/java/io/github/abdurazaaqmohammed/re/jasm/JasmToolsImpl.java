package io.github.abdurazaaqmohammed.re.jasm;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.re.api.JasmTools;

/** Default {@link JasmTools} backed by the re.jasm engine classes. */
public final class JasmToolsImpl implements JasmTools {

    @Override
    public List<AccessEntry> listAccess(File file) throws IOException {
        List<ClassAccessEditor.Entry> source = ClassAccessEditor.list(file);
        List<AccessEntry> out = new ArrayList<>(source.size());
        for (ClassAccessEditor.Entry entry : source) {
            out.add(new AccessEntry(entry.target.name(), entry.name, entry.descriptor,
                    entry.access, entry.display, entry.editable, entry.reason));
        }
        return out;
    }

    @Override
    public void saveAccess(File file, String target, String name,
                           String descriptor, int requested) throws IOException {
        ClassAccessEditor.save(file, ClassAccessEditor.Target.valueOf(target),
                name, descriptor, requested);
    }

    @Override
    public List<AnnotationEntry> listAnnotations(File file) throws IOException {
        List<ClassAnnotationEditor.Entry> source = ClassAnnotationEditor.list(file);
        List<AnnotationEntry> out = new ArrayList<>(source.size());
        for (ClassAnnotationEditor.Entry entry : source) {
            out.add(new AnnotationEntry(entry, entry.header, entry.display,
                    entry.editable, entry.reason, entry.elementName, entry.value));
        }
        return out;
    }

    @Override
    public void saveAnnotation(File file, AnnotationEntry entry, String text)
            throws IOException {
        ClassAnnotationEditor.save(file, (ClassAnnotationEditor.Entry) entry.engineToken, text);
    }

    @Override
    public List<MethodInfo> listMethods(File file) throws IOException {
        List<ClassAssembler.MethodEntry> source = ClassAssembler.listMethods(file);
        List<MethodInfo> out = new ArrayList<>(source.size());
        for (ClassAssembler.MethodEntry entry : source) {
            out.add(new MethodInfo(entry.name, entry.descriptor, entry.editable, entry.reason));
        }
        return out;
    }

    @Override
    public String readMethodBody(File file, String name, String descriptor)
            throws IOException {
        try {
            return ClassAssembler.readMethod(file, name, descriptor);
        } catch (JasmUnsupportedException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    @Override
    public void saveMethodBody(File file, String name, String descriptor, String text)
            throws IOException {
        try {
            ClassAssembler.saveMethod(file, name, descriptor, text);
        } catch (JasmMethodParser.JasmSyntaxException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    @Override
    public MethodDraft newDraft(String baseline) {
        return new ClassMethodDraft(baseline);
    }

    @Override
    public MethodDraft readDraft(File file) throws IOException {
        return ClassMethodDraft.readFrom(file);
    }
}
