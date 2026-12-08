package io.github.abdurazaaqmohammed.ui.common.components;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.google.android.material.appbar.MaterialToolbar;

/**
 * Minimal shared page chrome for the composition-only scaffolds.
 *
 * <p>Every scaffold builds the same three-part frame: a {@link MaterialToolbar}
 * header, exactly one flexible body slot and an optional footer. The toolbar is
 * added immediately; the body and footer are appended so the child order stays
 * {@code toolbar, body, footer} regardless of which scaffold is used. The root
 * is left transparent because
 * {@link io.github.abdurazaaqmohammed.ui.common.base.BaseActivity} already owns
 * the themed window/Activity background (including scoped theme-pack
 * wallpaper) and the system-bar/IME insets.
 *
 * <p>Package-private: this is an implementation detail of
 * {@link SettingsPageScaffold} and {@link ListPageScaffold}, not a new public
 * page abstraction.
 */
final class PageFrame {

    private final Activity activity;
    private final LinearLayout root;
    private final MaterialToolbar toolbar;
    private boolean bodyAdded;
    private boolean finished;

    private PageFrame(@NonNull Activity activity,
                      @NonNull LinearLayout root,
                      @NonNull MaterialToolbar toolbar) {
        this.activity = activity;
        this.root = root;
        this.toolbar = toolbar;
    }

    @NonNull
    static PageFrame create(@NonNull Activity activity, @Nullable CharSequence title) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);

        MaterialToolbar toolbar = new MaterialToolbar(activity, null,
                com.google.android.material.R.attr.toolbarStyle);
        toolbar.setTitle(title != null ? title : "");
        root.addView(toolbar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return new PageFrame(activity, root, toolbar);
    }

    /** Adds the single body view that fills the space between toolbar and footer. */
    void addBody(@NonNull View body) {
        if (finished) throw new IllegalStateException("PageFrame already finished");
        if (bodyAdded) throw new IllegalStateException("PageFrame body already added");
        bodyAdded = true;
        root.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    /** Adds the optional footer and installs the frame as the content view. */
    void finish(@Nullable View footer, @Nullable CharSequence paneTitle) {
        if (finished) throw new IllegalStateException("PageFrame already finished");
        finished = true;
        if (footer != null) {
            root.addView(footer, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        activity.setContentView(root);
        if (paneTitle != null && paneTitle.length() > 0) {
            // Announce the page itself when a screen reader enters the window.
            ViewCompat.setAccessibilityPaneTitle(root, paneTitle);
        }
    }

    @NonNull
    LinearLayout root() {
        return root;
    }

    @NonNull
    MaterialToolbar toolbar() {
        return toolbar;
    }
}
