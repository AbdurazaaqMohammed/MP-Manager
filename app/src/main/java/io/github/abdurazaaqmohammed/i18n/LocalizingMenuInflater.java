package io.github.abdurazaaqmohammed.i18n;

import android.content.Context;
import android.view.Menu;

import androidx.appcompat.view.SupportMenuInflater;

/** MenuInflater that translates XML menu titles from the active pack. */
public final class LocalizingMenuInflater extends SupportMenuInflater {

    private final Context context;

    public LocalizingMenuInflater(Context context) {
        super(context);
        this.context = context;
    }

    @Override
    public void inflate(int menuRes, Menu menu) {
        super.inflate(menuRes, menu);
        TranslationViews.translateMenu(menu, context.getResources());
    }
}
