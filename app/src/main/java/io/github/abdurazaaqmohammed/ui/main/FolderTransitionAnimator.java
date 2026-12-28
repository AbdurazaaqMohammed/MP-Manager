package io.github.abdurazaaqmohammed.ui.main;

import android.view.View;
import android.view.animation.DecelerateInterpolator;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.UiPrefsPort;

/** Folder transition animation. The preference read stays in UiPrefs. */
public final class FolderTransitionAnimator {
    private static final DecelerateInterpolator INTERPOLATOR = new DecelerateInterpolator();

    private FolderTransitionAnimator() {
    }

    private static UiPrefsPort uiPrefs() {
        return ServiceLocator.get().uiPrefs();
    }

    public static void play(View pane) {
        if (pane == null) return;
        String mode = uiPrefs().folderAnim();
        if (UiPrefsPort.FOLDER_ANIM_OFF.equals(mode)) return;
        try {
            pane.animate().cancel();
            float density = pane.getResources().getDisplayMetrics().density;
            long dur = 170;
            DecelerateInterpolator interp = INTERPOLATOR;
            if (UiPrefsPort.FOLDER_ANIM_FADE.equals(mode)) {
                pane.setAlpha(0.35f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
                pane.animate().alpha(1f).setDuration(dur).setInterpolator(interp).start();
            } else if (UiPrefsPort.FOLDER_ANIM_SLIDE_UP.equals(mode)) {
                pane.setAlpha(0.4f);
                pane.setTranslationX(0f);
                pane.setTranslationY(22f * density);
                pane.animate().alpha(1f).translationY(0f).setDuration(dur).setInterpolator(interp).start();
            } else {
                pane.setAlpha(UiPrefsPort.FOLDER_ANIM_SLIDE.equals(mode) ? 0.55f : 0f);
                pane.setTranslationX(26f * density);
                pane.setTranslationY(0f);
                pane.animate().alpha(1f).translationX(0f).setDuration(dur).setInterpolator(interp).start();
            }
        } catch (Exception ignored) {
            try {
                pane.setAlpha(1f);
                pane.setTranslationX(0f);
                pane.setTranslationY(0f);
            } catch (Exception ignored2) {
            }
        }
    }
}