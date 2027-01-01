package io.github.abdurazaaqmohammed.i18n;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import org.xmlpull.v1.XmlPullParser;

/** LayoutInflater that translates XML-inflated strings from the active pack. */
public final class LocalizingLayoutInflater extends LayoutInflater {

    private static final String[] CLASS_PREFIX_LIST = {
            "android.widget.", "android.webkit.", "android.app."
    };

    private LocalizingLayoutInflater(LayoutInflater original, Context newContext) {
        super(original, newContext);
    }

    public static LayoutInflater wrap(LayoutInflater original, Context context) {
        if (original == null) return null;
        if (original instanceof LocalizingLayoutInflater) return original;
        return new LocalizingLayoutInflater(original, context);
    }

    @Override
    public LayoutInflater cloneInContext(Context newContext) {
        return new LocalizingLayoutInflater(this, newContext);
    }

    @Override
    protected View onCreateView(String name, AttributeSet attrs) throws ClassNotFoundException {
        for (String prefix : CLASS_PREFIX_LIST) {
            try {
                View view = createView(name, prefix, attrs);
                if (view != null) return view;
            } catch (ClassNotFoundException ignored) {
            }
        }
        return super.onCreateView(name, attrs);
    }

    @Override
    protected View onCreateView(View parent, String name, AttributeSet attrs)
            throws ClassNotFoundException {
        return onCreateView(name, attrs);
    }

    @Override
    public View inflate(int resource, ViewGroup root) {
        View view = super.inflate(resource, root);
        TranslationViews.translateInflated(view);
        return view;
    }

    /** Marks one inflated view for translation. */
    private View translated(View view) {
        TranslationViews.translateInflated(view);
        return view;
    }

    @Override
    public View inflate(int resource, ViewGroup root, boolean attachToRoot) {
        return translated(super.inflate(resource, root, attachToRoot));
    }

    @Override
    public View inflate(XmlPullParser parser, ViewGroup root, boolean attachToRoot) {
        return translated(super.inflate(parser, root, attachToRoot));
    }
}
