package io.github.abdurazaaqmohammed.ui.organizer;

import android.content.Context;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.organizer.OrganizerRule;

/** Display names of organizer rule categories, shared by the list and editor screens. */
public final class OrganizerCategoryNames {

    private OrganizerCategoryNames() {
    }

    /** Returns the localized category name. A null category maps to the ALL label. */
    public static String label(Context context, OrganizerRule.Category category) {
        if (category == null) return context.getString(R.string.org_category_all);
        return switch (category) {
            case IMAGE -> context.getString(R.string.org_category_image);
            case VIDEO -> context.getString(R.string.org_category_video);
            case AUDIO -> context.getString(R.string.org_category_audio);
            case DOCUMENT -> context.getString(R.string.org_category_document);
            case ARCHIVE -> context.getString(R.string.org_category_archive);
            case APK -> context.getString(R.string.org_category_apk);
            case ALL -> context.getString(R.string.org_category_all);
        };
    }
}