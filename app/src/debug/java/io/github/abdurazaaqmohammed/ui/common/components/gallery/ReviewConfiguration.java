package io.github.abdurazaaqmohammed.ui.common.components.gallery;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Debug-only review fixture shared by the reference activities.
 *
 * <p>Only the review locale and font scale are overridden. Display metrics and
 * orientation stay owned by the real window so device rotation/captures remain
 * honest. Nothing in production uses this class; it lives in {@code src/debug}.
 */
final class ReviewConfiguration {

    @Nullable private static Configuration scoped;

    private ReviewConfiguration() {
    }

    /** Copies only font scale/locale from {@code source}; {@code null} clears it. */
    static void set(@Nullable Configuration source) {
        scoped = null;
        if (source == null) return;
        Configuration copy = new Configuration();
        copy.fontScale = source.fontScale;
        Locale locale;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            copy.setLocales(source.getLocales());
            locale = source.getLocales().size() > 0 ? source.getLocales().get(0) : null;
        } else {
            copy.setLocale(source.locale);
            locale = source.locale;
        }
        if (locale != null) copy.setLayoutDirection(locale);
        scoped = copy;
    }

    @Nullable
    static Configuration current() {
        return scoped;
    }

    @NonNull
    static Context wrap(@NonNull Context base) {
        Configuration review = scoped;
        return review == null ? base : base.createConfigurationContext(review);
    }

    static void applyTo(Configuration target) {
        Configuration review = scoped;
        if (review == null || target == null) return;
        if (review.fontScale > 0) target.fontScale = review.fontScale;
        if (!review.getLocales().isEmpty()) {
            target.setLocales(review.getLocales());
            target.setLayoutDirection(review.getLocales().get(0));
        }
    }

    static int layoutDirection() {
        Configuration review = scoped;
        return review == null ? View.LAYOUT_DIRECTION_INHERIT : review.getLayoutDirection();
    }
}
