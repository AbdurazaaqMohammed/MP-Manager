package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.res.Resources;
import android.os.Handler;
import android.view.View;

/** Host surface the antisplit merge flow needs from the owner screen. */
public interface MergeUtilHost {
    Context hostContext();
    boolean uiAlive();
    Handler mainHandler();
    Resources rss();
    <T extends View> T findViewById(int id);
    View.OnClickListener showSignSettingsDialog();
    void reloadCurrentFolder();
}