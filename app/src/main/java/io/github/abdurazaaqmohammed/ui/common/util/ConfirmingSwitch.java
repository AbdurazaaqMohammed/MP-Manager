package io.github.abdurazaaqmohammed.ui.common.util;

import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Confirmed-toggle behavior for {@link CompoundButton} switches.
 *
 * <p>When the user flips the switch on, the thumb stays on and a
 * confirmation dialog decides whether the state holds. Cancel, dismiss,
 * or a failed check snaps the thumb back off with a complete animation.
 * This avoids the interrupted setChecked(false) rebound that leaves the
 * checked thumb undersized.</p>
 *
 * <p>Usage: keep the returned handle. Run side effects only in the
 * confirmed callback. Build the dialog with BaseDialog.builder. Set the
 * title and the message in the factory. Do not set dialog buttons in the
 * factory. The helper sets the positive button from the label parameter.
 * The helper sets the negative button to the system cancel label. The
 * helper applies the app font to the dialog chrome. To turn the toggle
 * off programmatically, call {@link Handle#revert}. Do not call
 * {@code setChecked} from outside this helper. Do not replace the
 * toggle listener.</p>
 */
public final class ConfirmingSwitch {

    private ConfirmingSwitch() {
    }

    /** Builds the confirmation dialog for one on-attempt. */
    public interface DialogFactory {
        /** @return the builder, or null to revert immediately */
        @Nullable MaterialAlertDialogBuilder create(@NonNull CompoundButton toggle);
    }

    /**
     * Attaches a confirmed on-path to the toggle. The off-path applies
     * immediately, matching plain switches.
     *
     * @param toggle         the switch to drive
     * @param buildDialog    receives the toggle; returns the confirmation
     *                       dialog builder, or null to revert at once
     * @param positiveLabel  label resource for the confirm button
     * @param onConfirmed    runs after the user confirms; the toggle is on
     * @param onReverted     runs after the user cancels, dismisses, or a
     *                       null dialog reverts; the toggle is off
     * @return the handle used for programmatic reverts and initial state
     */
    public static Handle attach(@NonNull CompoundButton toggle,
                                @NonNull DialogFactory buildDialog,
                                @StringRes int positiveLabel,
                                @Nullable Runnable onConfirmed,
                                @Nullable Runnable onReverted) {
        Handle handle = new Handle(toggle, buildDialog, positiveLabel, onConfirmed, onReverted);
        handle.install();
        return handle;
    }

    /** Drives one confirmed toggle after installation. */
    public static final class Handle {
        @NonNull
        private final CompoundButton toggle;
        @NonNull
        private final DialogFactory buildDialog;
        @StringRes
        private final int positiveLabel;
        @Nullable
        private final Runnable onConfirmed;
        @Nullable
        private final Runnable onReverted;
        /** True while a programmatic move is in flight; stops recursion. */
        private boolean moving;
        /** True after a confirm or a quiet set to on; gates the revert. */
        private boolean confirmedOn;

        private Handle(@NonNull CompoundButton toggle,
                       @NonNull DialogFactory buildDialog,
                       @StringRes int positiveLabel,
                       @Nullable Runnable onConfirmed,
                       @Nullable Runnable onReverted) {
            this.toggle = toggle;
            this.buildDialog = buildDialog;
            this.positiveLabel = positiveLabel;
            this.onConfirmed = onConfirmed;
            this.onReverted = onReverted;
        }

        /** Sets the visual state without firing the callbacks. */
        public void setCheckedQuietly(boolean checked) {
            if (toggle.isChecked() == checked) return;
            moving = true;
            try {
                toggle.setChecked(checked);
            } finally {
                moving = false;
            }
            confirmedOn = checked;
        }

        /**
         * Turns the toggle off and runs the revert side effect. Use this
         * when the environment rejects the enabled state. Do nothing when
         * the toggle already stays off.
         */
        public void revert() {
            boolean wasOn = confirmedOn || toggle.isChecked();
            setCheckedQuietly(false);
            confirmedOn = false;
            if (wasOn && onReverted != null) onReverted.run();
        }

        private void install() {
            toggle.setOnCheckedChangeListener(this::onChanged);
        }

        private void onChanged(CompoundButton buttonView, boolean isChecked) {
            if (moving) return;
            if (isChecked) {
                MaterialAlertDialogBuilder builder = buildDialog.create(buttonView);
                if (builder == null) {
                    revert();
                    return;
                }
                builder.setNegativeButton(android.R.string.cancel, (d, w) -> revert());
                builder.setOnCancelListener(d -> revert());
                builder.setPositiveButton(positiveLabel, (d, w) -> {
                    confirmedOn = true;
                    if (onConfirmed != null) onConfirmed.run();
                });
                DialogUtil.applyAppFont(DialogUtil.showHorizontal(builder));
            } else {
                confirmedOn = false;
                if (onReverted != null) onReverted.run();
            }
        }
    }
}
