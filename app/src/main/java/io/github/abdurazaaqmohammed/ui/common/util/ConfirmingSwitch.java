package io.github.abdurazaaqmohammed.ui.common.util;

import android.widget.CompoundButton;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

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
 * confirmed callback. To turn the toggle off programmatically, call
 * {@link Handle#revert}. Do not call {@code setChecked} from outside
 * this helper, and do not replace the toggle's listener.</p>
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
     * @param toggle      the switch to drive
     * @param buildDialog receives the toggle; returns the confirmation
     *                    dialog builder, or null to revert at once
     * @param onConfirmed runs after the user confirms; the toggle is on
     * @param onReverted  runs after the user cancels, dismisses, or a
     *                    null dialog reverts; the toggle is off
     * @return the handle used for programmatic reverts and initial state
     */
    public static Handle attach(@NonNull CompoundButton toggle,
                                @NonNull DialogFactory buildDialog,
                                @Nullable Runnable onConfirmed,
                                @Nullable Runnable onReverted) {
        Handle handle = new Handle(toggle, buildDialog, onConfirmed, onReverted);
        handle.install();
        return handle;
    }

    /** Drives one confirmed toggle after installation. */
    public static final class Handle {
        @NonNull
        private final CompoundButton toggle;
        @NonNull
        private final DialogFactory buildDialog;
        @Nullable
        private final Runnable onConfirmed;
        @Nullable
        private final Runnable onReverted;
        /** True while a programmatic move is in flight; stops recursion. */
        private boolean moving;

        private Handle(@NonNull CompoundButton toggle,
                       @NonNull DialogFactory buildDialog,
                       @Nullable Runnable onConfirmed,
                       @Nullable Runnable onReverted) {
            this.toggle = toggle;
            this.buildDialog = buildDialog;
            this.onConfirmed = onConfirmed;
            this.onReverted = onReverted;
        }

        /** Sets the visual state without firing the callbacks. */
        public void setCheckedQuietly(boolean checked) {
            if (toggle.isChecked() == checked) return;
            moving = true;
            toggle.setChecked(checked);
            moving = false;
        }

        /**
         * Turns the toggle off and runs the revert side effect. Use this
         * when the environment rejects the enabled state.
         */
        public void revert() {
            setCheckedQuietly(false);
            if (onReverted != null) onReverted.run();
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
                builder.setPositiveButton(
                        buttonView.getResources().getString(android.R.string.ok),
                        (d, w) -> {
                            if (onConfirmed != null) onConfirmed.run();
                        });
                DialogUtil.showHorizontal(builder);
            } else {
                if (onReverted != null) onReverted.run();
            }
        }
    }
}
