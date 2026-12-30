package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.widget.TextView;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.function.IntConsumer;

/** Reports AXML verification progress on the UI thread. */
final class AxmlVerifyProgress {

    private AxmlVerifyProgress() {
    }

    static IntConsumer callback(CompareAxmlActivity activity, TextView view, int total) {
        return done -> AppExecutors.runOnUiIfAlive(activity, () -> {
            if (!activity.isFinishing() && !activity.isDestroyed() && view != null) {
                view.setText(activity.getString(R.string.axml_verifying) + " " + done + "/" + total);
            }
        });
    }
}
