package io.github.abdurazaaqmohammed.ui.system.adb;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.StringRes;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Shows one setup step at a time, so no step hides below the fold. */
final class AdbSetupSteps {

    private final View[] pages;
    private final TextView count;
    private final MaterialButton next;
    private final MaterialButton previous;
    private int current;

    AdbSetupSteps(View root, int first) {
        pages = new View[]{root.findViewById(R.id.adbStep1), root.findViewById(R.id.adbStep2),
                root.findViewById(R.id.adbStep3)};
        count = root.findViewById(R.id.adbStepCount);
        LinearLayout container = root.findViewById(R.id.adbPairing);
        next = button(container, R.string.adb_step_next, UiButtons.Variant.TONAL);
        previous = button(container, R.string.adb_step_previous, UiButtons.Variant.OUTLINED);
        next.setOnClickListener(v -> show(current + 1));
        previous.setOnClickListener(v -> show(current - 1));
        show(first);
        watchOverflow(root);
    }

    private void show(int index) {
        current = Math.max(0, Math.min(index, pages.length - 1));
        for (int i = 0; i < pages.length; i++) {
            pages[i].setVisibility(i == current ? View.VISIBLE : View.GONE);
        }
        count.setText(count.getContext().getString(
                R.string.adb_step_count, current + 1, pages.length));
        next.setVisibility(current < pages.length - 1 ? View.VISIBLE : View.GONE);
        previous.setVisibility(current > 0 ? View.VISIBLE : View.GONE);
    }

    /** Small screens can still overflow, so say that more text is below. */
    private static void watchOverflow(View root) {
        ScrollView scroll = root.findViewById(R.id.adbScroll);
        View more = root.findViewById(R.id.adbMore);
        Runnable update = () -> {
            int wanted = scroll.canScrollVertically(1) ? View.VISIBLE : View.GONE;
            if (more.getVisibility() != wanted) more.setVisibility(wanted);
        };
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(update::run);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> update.run());
    }

    private static MaterialButton button(LinearLayout parent, @StringRes int label,
                                         UiButtons.Variant variant) {
        MaterialButton button = UiButtons.create(parent.getContext(), label, variant);
        parent.addView(button, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return button;
    }
}
