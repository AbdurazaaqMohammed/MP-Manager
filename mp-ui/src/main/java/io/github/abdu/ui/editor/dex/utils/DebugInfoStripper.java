package io.github.abdu.ui.editor.dex.utils;

import androidx.annotation.NonNull;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import io.github.abdu.domain.editor.dex.CompilationOptions;

// helper classe for debug info Striping
class DebugInfoStripper implements ClassDef {
    private final ClassDef delegate;
    private final CompilationOptions options;

    public DebugInfoStripper(ClassDef delegate, CompilationOptions options) {
        this.delegate = delegate;
        this.options = options;
    }

    @Override @Nonnull public String getType() { return delegate.getType(); }
    @Override public int getAccessFlags() { return delegate.getAccessFlags(); }
    @Override @Nullable public String getSuperclass() { return delegate.getSuperclass(); }
    @Override @Nonnull public List<String> getInterfaces() { return delegate.getInterfaces(); }
    @Override @Nullable public String getSourceFile() { return options.removeDebugSource || options.removeAllDebug ? null : delegate.getSourceFile(); }
    @Override @Nonnull public Set<? extends Annotation> getAnnotations() { return delegate.getAnnotations(); }
    @Override @Nonnull public Iterable<? extends Field> getStaticFields() { return delegate.getStaticFields(); }
    @Override @Nonnull public Iterable<? extends Field> getInstanceFields() { return delegate.getInstanceFields(); }
    @Override @Nonnull public Iterable<? extends Field> getFields() { return delegate.getFields(); }

    @Override @Nonnull public Iterable<? extends Method> getDirectMethods() {
        return wrapMethods(delegate.getDirectMethods());
    }

    @Override @Nonnull public Iterable<? extends Method> getVirtualMethods() {
        return wrapMethods(delegate.getVirtualMethods());
    }

    @Override @Nonnull public Iterable<? extends Method> getMethods() {
        return wrapMethods(delegate.getMethods());
    }

    @Override public int compareTo(@Nonnull CharSequence o) { return delegate.compareTo(o); }
    @Override public void validateReference() throws Reference.InvalidReferenceException { delegate.validateReference(); }
    @Override public int length() { return delegate.length(); }
    @Override public char charAt(int index) { return delegate.charAt(index); }
    @NonNull
    @Override public CharSequence subSequence(int start, int end) { return delegate.subSequence(start, end); }
    @Override @Nonnull public String toString() { return delegate.toString(); }

    private Iterable<? extends Method> wrapMethods(Iterable<? extends Method> methods) {
        List<Method> wrapped = new ArrayList<>();
        for (Method method : methods) {
            wrapped.add(new MethodStripper(method, options));
        }
        return wrapped;
    }
}
