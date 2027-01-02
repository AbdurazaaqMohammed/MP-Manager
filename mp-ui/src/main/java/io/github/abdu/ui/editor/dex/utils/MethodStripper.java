package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.HiddenApiRestriction;
import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import io.github.abdu.domain.editor.dex.CompilationOptions;

// Method stripper
class MethodStripper implements Method {
    private final Method delegate;
    private final CompilationOptions options;

    public MethodStripper(Method delegate, CompilationOptions options) {
        this.delegate = delegate;
        this.options = options;
    }

    @Override @Nonnull public String getDefiningClass() { return delegate.getDefiningClass(); }
    @Override @Nonnull public String getName() { return delegate.getName(); }
    @Override @Nonnull public List<? extends MethodParameter> getParameters() {
        if (options.removeDebugParam || options.removeAllDebug) {
            List<? extends MethodParameter> orig = delegate.getParameters();
            if (orig == null || orig.isEmpty()) return Collections.emptyList();
            boolean hasName = false;
            for (MethodParameter p : orig) {
                if (p.getName() != null) {
                    hasName = true;
                    break;
                }
            }
            // Nothing to strip: keep the originals so even exotic parameter
            // implementations (and their annotations) survive untouched.
            if (!hasName) return orig;
            List<MethodParameter> params = new ArrayList<>(orig.size());
            for (MethodParameter p : orig) {
                // IMPORTANT: keep p.getAnnotations(). .param blocks can contain
                // runtime annotations (e.g. Retrofit @Query) in addition to the
                // debug name; passing null here drops them and breaks reflection.
                params.add(p.getName() == null ? p
                        : new ImmutableMethodParameter(p.getType(), p.getAnnotations(), null));
            }
            return params;
        }
        return delegate.getParameters();
    }
    @Override @Nonnull public List<? extends CharSequence> getParameterTypes() { return delegate.getParameterTypes(); }
    @Override @Nonnull public String getReturnType() { return delegate.getReturnType(); }
    @Override public int getAccessFlags() { return delegate.getAccessFlags(); }
    @Override @Nonnull public Set<? extends Annotation> getAnnotations() { return delegate.getAnnotations(); }
    @Override @Nonnull public Set<HiddenApiRestriction> getHiddenApiRestrictions() { return delegate.getHiddenApiRestrictions(); }
    @Override @Nullable public MethodImplementation getImplementation() {
        MethodImplementation impl = delegate.getImplementation();
        if (impl == null) return null;
        return new MethodImplementationStripper(impl, options);
    }
    @Override public int compareTo(@Nonnull MethodReference o) { return delegate.compareTo(o); }
    @Override public void validateReference() throws Reference.InvalidReferenceException { delegate.validateReference(); }
}
