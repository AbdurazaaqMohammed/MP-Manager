package io.github.abdurazaaqmohammed.ui.viewer.image;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.image.NinePatchRules;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.ninepatch.NinePatchChunk;
import io.github.abdurazaaqmohammed.util.ninepatch.NinePatchPng;

/**
 * Editor for the stretch regions of a compiled nine-patch PNG.
 *
 * <p>Shows the bitmap with the current x/y divs overlaid. Tap inside the image
 * to add a div on the selected axis; long-press near a div to remove it. Divs
 * define the stretchable bands: lines pair up in order, so a region needs an
 * even number of divs - Save reports an incomplete pair instead of writing an
 * invalid chunk.
 *
 * <p>Only the {@code npTc} chunk is changed. The padding colors and every other
 * PNG chunk are preserved byte-for-byte. Loose .9.png files that were never
 * compiled through {@code aapt} have no chunk and are rejected with a message.
 */
public final class NinePatchEditorDialog {

    private NinePatchEditorDialog() {
    }

    /** Opens the editor for {@code pngFile}; {@code onSaved} runs after a successful write. */
    public static void show(Activity activity, File pngFile, Runnable onSaved) {
        if (activity == null || pngFile == null || activity.isFinishing()
                || activity.isDestroyed()) return;
        AppExecutors.io().execute(() -> {
            final byte[] original;
            final NinePatchChunk chunk;
            final Bitmap bitmap;
            try {
                original = Files.readAllBytes(pngFile.toPath());
                if (!NinePatchPng.isPng(original)) throw new IOException("Not a PNG");
                chunk = NinePatchPng.chunkOf(original);
                if (chunk == null) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            DialogUtil.showHorizontal(BaseDialog.builder(activity)
                                    .setTitle(R.string.nine_patch_title)
                                    .setMessage(R.string.nine_patch_no_chunk)
                                    .setPositiveButton(android.R.string.ok, null)));
                    return;
                }
                bitmap = BitmapFactory.decodeByteArray(original, 0, original.length);
                if (bitmap == null) throw new IOException("Image could not be decoded");
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity, activity.getString(R.string.nine_patch_open_failed,
                                Exceptions.briefMessage(e)),
                                null));
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () ->
                    showEditor(activity, pngFile, onSaved, original, chunk, bitmap));
        });
    }

    private static void showEditor(Activity activity, File pngFile, Runnable onSaved,
                                   byte[] original, NinePatchChunk chunk, Bitmap bitmap) {

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        int pad = dp(context, 16);

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(pad, dp(context, 8), pad, 0);
        // The padding fields pushed the editor past a short screen; keep the
        // canvas and the fields reachable without shrinking the preview.
        View scroll = KeyboardUtil.boundedScroll(context, body);

        TextView hint = new TextView(context);
        hint.setText(R.string.nine_patch_hint);
        hint.setTextSize(13);
        hint.setTextColor(MaterialColors.getColor(hint,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(hint);
        body.addView(hint);

        MaterialButtonToggleGroup axisGroup = new MaterialButtonToggleGroup(context);
        axisGroup.setSingleSelection(true);
        axisGroup.setSelectionRequired(true);
        MaterialButton axisX = UiButtons.create(context, R.string.nine_patch_axis_x,
                UiButtons.Variant.OUTLINED);
        axisX.setId(View.generateViewId());
        MaterialButton axisY = UiButtons.create(context, R.string.nine_patch_axis_y,
                UiButtons.Variant.OUTLINED);
        axisY.setId(View.generateViewId());
        axisGroup.addView(axisX);
        axisGroup.addView(axisY);
        axisGroup.check(axisX.getId());
        LinearLayout.LayoutParams axisParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        axisParams.topMargin = dp(context, 8);
        body.addView(axisGroup, axisParams);

        int imageWidth = bitmap.getWidth();
        int imageHeight = bitmap.getHeight();
        int[] pixels = new int[imageWidth * imageHeight];
        bitmap.getPixels(pixels, 0, imageWidth, 0, 0, imageWidth, imageHeight);
        // Legacy chunks carry no padding block; prefill from the border rules
        // instead of silently saving zeros over the existing content box.
        int[] padding = chunk.hasPaddingBlock()
                ? chunk.padding()
                : ServiceLocator.get().ninePatchRules().inferPadding(pixels, imageWidth, imageHeight);
        PreviewView preview = new PreviewView(context, bitmap, chunk, pixels, padding);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(context, 280));
        previewParams.topMargin = dp(context, 8);
        body.addView(preview, previewParams);

        TextView summary = new TextView(context);
        summary.setTextSize(13);
        AppFont.applyTo(summary);
        summary.setPadding(0, dp(context, 6), 0, 0);
        body.addView(summary);
        Runnable updateSummary = () -> summary.setText(context.getString(R.string.nine_patch_summary,
                preview.xDivCount(), preview.yDivCount()));
        preview.onChanged = updateSummary;
        updateSummary.run();

        TextView paddingLabel = new TextView(context);
        paddingLabel.setText(R.string.nine_patch_padding_title);
        paddingLabel.setTextSize(13);
        paddingLabel.setTextColor(MaterialColors.getColor(paddingLabel,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(paddingLabel);
        paddingLabel.setPadding(0, dp(context, 10), 0, 0);
        body.addView(paddingLabel);

        TextInputLayout paddingLeft = paddingField(context,
                R.string.nine_patch_padding_left, padding[0]);
        TextInputLayout paddingRight = paddingField(context,
                R.string.nine_patch_padding_right, padding[1]);
        TextInputLayout paddingTop = paddingField(context,
                R.string.nine_patch_padding_top, padding[2]);
        TextInputLayout paddingBottom = paddingField(context,
                R.string.nine_patch_padding_bottom, padding[3]);
        LinearLayout.LayoutParams paddingRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        paddingRowParams.topMargin = dp(context, 6);
        body.addView(paddingRow(context, paddingLeft, paddingRight), paddingRowParams);
        LinearLayout.LayoutParams secondRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        secondRowParams.topMargin = dp(context, 6);
        body.addView(paddingRow(context, paddingTop, paddingBottom), secondRowParams);
        TextWatcher paddingWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            }
            @Override public void afterTextChanged(Editable s) {
                updatePreviewPadding(preview, paddingLeft, paddingTop, paddingRight, paddingBottom);
            }
        };
        for (TextInputLayout field : new TextInputLayout[]{
                paddingLeft, paddingTop, paddingRight, paddingBottom}) {
            EditText input = field.getEditText();
            if (input != null) input.addTextChangedListener(paddingWatcher);
        }

        axisGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            preview.setAxis(checkedId == axisX.getId() ? PreviewView.Axis.X : PreviewView.Axis.Y);
        });

        AlertDialog dialog = builder
                .setTitle(R.string.nine_patch_title)
                .setView(scroll)
                .setPositiveButton(R.string.nine_patch_save, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    int[][] axes = preview.divsForSave();
                    if (axes == null) {
                        MpFeedback.show(activity, activity.getString(R.string.nine_patch_odd), null);
                        return;
                    }
                    final int left = paddingValue(paddingLeft);
                    final int top = paddingValue(paddingTop);
                    final int right = paddingValue(paddingRight);
                    final int bottom = paddingValue(paddingBottom);
                    if (!ServiceLocator.get().ninePatchRules().isPaddingValid(left, right, top, bottom,
                            preview.imageWidth(), preview.imageHeight())) {
                        MpFeedback.show(activity,
                                activity.getString(R.string.nine_patch_padding_too_large,
                                        preview.imageWidth(), preview.imageHeight()), null);
                        return;
                    }
                    v.setEnabled(false);
                    AppExecutors.io().execute(() -> {
                        try {
                            NinePatchChunk updated = chunk
                                    .withXDivs(axes[0])
                                    .withYDivs(axes[1])
                                    .withPadding(left, right, top, bottom);
                            writeAtomic(pngFile, NinePatchPng.rewrite(original, updated));
                        } catch (Exception e) {
                            AppExecutors.runOnUiIfAlive(activity, () -> {
                                v.setEnabled(true);
                                MpFeedback.show(activity,
                                        activity.getString(R.string.nine_patch_write_failed,
                                                Exceptions.briefMessage(e)), null);
                            });
                            return;
                        }
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            dialog.dismiss();
                            MpFeedback.show(activity, activity.getString(R.string.nine_patch_saved), null);
                            if (onSaved != null) onSaved.run();
                        });
                    });
                }));
        dialog.setOnDismissListener(d -> bitmap.recycle());
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private static TextInputLayout paddingField(Context context, int labelRes, int value) {
        TextInputLayout field = MpFields.outlinedText(context, context.getString(labelRes), null, false);
        EditText input = field.getEditText();
        if (input != null) {
            input.setInputType(InputType.TYPE_CLASS_NUMBER);
            input.setText(String.valueOf(value));
            input.setSelectAllOnFocus(true);
        }
        return field;
    }

    private static LinearLayout paddingRow(Context context,
                                           TextInputLayout first, TextInputLayout second) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams firstParams =
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        firstParams.setMarginEnd(dp(context, 8));
        row.addView(first, firstParams);
        row.addView(second, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private static int paddingValue(TextInputLayout field) {
        EditText input = field.getEditText();
        if (input == null || input.getText().length() == 0) return 0;
        try {
            return Integer.parseInt(input.getText().toString());
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static void updatePreviewPadding(PreviewView preview, TextInputLayout left,
                                             TextInputLayout top, TextInputLayout right,
                                             TextInputLayout bottom) {
        preview.setContentPadding(paddingValue(left), paddingValue(top),
                paddingValue(right), paddingValue(bottom));
    }

    private static void writeAtomic(File target, byte[] data) throws IOException {
        File parent = target.getAbsoluteFile().getParentFile();
        File temp = Files.createTempFile(parent.toPath(), target.getName() + ".", ".tmp").toFile();
        boolean moved = false;
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) {
                out.write(data);
                out.getFD().sync();
            }
            if (!temp.renameTo(target)) {
                throw new IOException("Could not replace " + target.getName());
            }
            moved = true;
        } finally {
            if (!moved) {
                try {
                    Files.deleteIfExists(temp.toPath());
                } catch (IOException ignored) {
                    // Best-effort cleanup; the target was never touched.
                }
            }
        }
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Bitmap plus div overlay. Divs are kept sorted so the same chunk on disk
     * always loads into the same order, and the overlay does not flicker while
     * lines are added.
     */
    private static final class PreviewView extends View {

        enum Axis { X, Y }

        // Intentional editing-tool literals (triaged in §8.83): red/blue keep
        // the axes distinguishable in every theme, and the constant dark
        // backdrop keeps light bitmap edges visible in light themes.
        private static final int COLOR_X = 0xFFE53935;
        private static final int COLOR_Y = 0xFF1E88E5;
        private static final int COLOR_CONTENT = 0xFF43A047;
        private static final int COLOR_BACKDROP = 0xFF202124;

        private final Bitmap bitmap;
        private final List<Integer> xDivs = new ArrayList<>();
        private final List<Integer> yDivs = new ArrayList<>();
        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bandPaint = new Paint();
        private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint contentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int touchSlop;
        private Axis axis = Axis.X;
        private int cursor;
        private int[] contentPadding;
        Runnable onChanged;

        PreviewView(Context context, Bitmap bitmap, NinePatchChunk chunk,
                    int[] pixels, int[] initialPadding) {
            super(context);
            this.bitmap = bitmap;
            this.contentPadding = initialPadding.clone();
            for (int value : chunk.xDivs()) xDivs.add(value);
            for (int value : chunk.yDivs()) yDivs.add(value);
            if (xDivs.isEmpty()) {
                for (int value : ServiceLocator.get().ninePatchRules().stretchDivs(pixels,
                        bitmap.getWidth(), bitmap.getHeight(), true)) {
                    xDivs.add(value);
                }
            }
            if (yDivs.isEmpty()) {
                for (int value : ServiceLocator.get().ninePatchRules().stretchDivs(pixels,
                        bitmap.getWidth(), bitmap.getHeight(), false)) {
                    yDivs.add(value);
                }
            }
            Collections.sort(xDivs);
            Collections.sort(yDivs);
            linePaint.setStyle(Paint.Style.STROKE);
            linePaint.setStrokeWidth(context.getResources().getDisplayMetrics().density * 2f);
            bandPaint.setStyle(Paint.Style.FILL);
            cursorPaint.setStyle(Paint.Style.STROKE);
            cursorPaint.setStrokeWidth(context.getResources().getDisplayMetrics().density * 3f);
            cursorPaint.setAlpha(180);
            contentPaint.setStyle(Paint.Style.STROKE);
            contentPaint.setStrokeWidth(context.getResources().getDisplayMetrics().density * 1.5f);
            contentPaint.setPathEffect(new android.graphics.DashPathEffect(
                    new float[]{context.getResources().getDisplayMetrics().density * 4f,
                            context.getResources().getDisplayMetrics().density * 3f}, 0f));
            touchSlop = (int) (context.getResources().getDisplayMetrics().density * 12);
            setBackgroundColor(COLOR_BACKDROP);
            // Non-touch editing path: focusable canvas with a keyboard cursor
            // (arrows move, Enter toggles a div, Delete removes the nearest).
            setFocusable(true);
            setFocusableInTouchMode(true);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            cursor = axisCenter();
            updateContentDescription();
        }

        void setAxis(Axis axis) {
            this.axis = axis;
            cursor = axisCenter();
            updateContentDescription();
            invalidate();
        }

        private int axisLimit() {
            return axis == Axis.X ? bitmap.getWidth() : bitmap.getHeight();
        }

        private int axisCenter() {
            int limit = axisLimit();
            return clamp(limit / 2, 1, Math.max(1, limit - 2));
        }

        void setContentPadding(int left, int top, int right, int bottom) {
            int[] updated = new int[]{left, right, top, bottom};
            if (java.util.Arrays.equals(updated, contentPadding)) return;
            contentPadding = updated;
            updateContentDescription();
            invalidate();
        }

        private void updateContentDescription() {
            setContentDescription(getContext().getString(R.string.nine_patch_canvas_description,
                    getContext().getString(axis == Axis.X
                            ? R.string.nine_patch_axis_x : R.string.nine_patch_axis_y),
                    xDivs.size(), yDivs.size(),
                    contentPadding[0], contentPadding[2],
                    contentPadding[1], contentPadding[3]));
        }

        int xDivCount() {
            return xDivs.size();
        }

        int yDivCount() {
            return yDivs.size();
        }

        int imageWidth() {
            return bitmap.getWidth();
        }

        int imageHeight() {
            return bitmap.getHeight();
        }

        /**
         * Div arrays with consecutive duplicates collapsed (a file on disk may
         * carry them, and a tap can land on an existing div's coordinate), or
         * {@code null} when either axis has an unpaired line after collapsing.
         */
        int[][] divsForSave() {
            return ServiceLocator.get().ninePatchRules().pairedDivs(toArray(xDivs), toArray(yDivs));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float scale = Math.min(getWidth() / (float) bitmap.getWidth(),
                    getHeight() / (float) bitmap.getHeight());
            float dx = (getWidth() - bitmap.getWidth() * scale) / 2f;
            float dy = (getHeight() - bitmap.getHeight() * scale) / 2f;
            canvas.save();
            canvas.translate(dx, dy);
            canvas.scale(scale, scale);
            canvas.drawBitmap(bitmap, 0, 0, bitmapPaint);
            drawBands(canvas, xDivs, true);
            drawBands(canvas, yDivs, false);
            drawLines(canvas, xDivs, true);
            drawLines(canvas, yDivs, false);
            drawContentBox(canvas);
            if (hasFocus()) {
                cursorPaint.setColor(axis == Axis.X ? COLOR_X : COLOR_Y);
                if (axis == Axis.X) {
                    canvas.drawLine(cursor, 0, cursor, bitmap.getHeight(), cursorPaint);
                } else {
                    canvas.drawLine(0, cursor, bitmap.getWidth(), cursor, cursorPaint);
                }
            }
            canvas.restore();
        }

        private void drawBands(Canvas canvas, List<Integer> divs, boolean vertical) {
            bandPaint.setColor(vertical ? 0x33E53935 : 0x331E88E5);
            for (int i = 0; i + 1 < divs.size(); i += 2) {
                float start = divs.get(i);
                float end = divs.get(i + 1);
                if (vertical) canvas.drawRect(start, 0, end, bitmap.getHeight(), bandPaint);
                else canvas.drawRect(0, start, bitmap.getWidth(), end, bandPaint);
            }
        }

        private void drawLines(Canvas canvas, List<Integer> divs, boolean vertical) {
            linePaint.setColor(vertical ? COLOR_X : COLOR_Y);
            for (int value : divs) {
                if (vertical) canvas.drawLine(value, 0, value, bitmap.getHeight(), linePaint);
                else canvas.drawLine(0, value, bitmap.getWidth(), value, linePaint);
            }
        }

        /**
         * Content box stored by aapt: the area a view is allowed to draw text
         * or children in. A box that leaves no content area is not drawn; the
         * padding fields already flag the value and Save refuses it.
         */
        private void drawContentBox(Canvas canvas) {
            int[] box = ServiceLocator.get().ninePatchRules().contentBox(contentPadding,
                    bitmap.getWidth(), bitmap.getHeight());
            if (box == null) return;
            contentPaint.setColor(COLOR_CONTENT);
            canvas.drawRect(box[0], box[1], box[2], box[3], contentPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) requestFocus();
            if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
            float scale = Math.min(getWidth() / (float) bitmap.getWidth(),
                    getHeight() / (float) bitmap.getHeight());
            float dx = (getWidth() - bitmap.getWidth() * scale) / 2f;
            float dy = (getHeight() - bitmap.getHeight() * scale) / 2f;
            float imageX = (event.getX() - dx) / scale;
            float imageY = (event.getY() - dy) / scale;
            if (imageX < 0 || imageY < 0 || imageX >= bitmap.getWidth()
                    || imageY >= bitmap.getHeight()) return true;

            int limit = axisLimit();
            int coordinate = clamp(Math.round(axis == Axis.X ? imageX : imageY), 1, limit - 2);
            toggleAt(coordinate, scale);
            return true;
        }

        @Override
        public boolean onKeyDown(int keyCode, KeyEvent event) {
            int limit = axisLimit();
            int step = Math.max(1, limit / 24);
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_UP:
                    cursor = clamp(cursor - step, 1, Math.max(1, limit - 2));
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    cursor = clamp(cursor + step, 1, Math.max(1, limit - 2));
                    break;
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_DPAD_CENTER:
                    float scale = Math.min(getWidth() / (float) bitmap.getWidth(),
                            getHeight() / (float) bitmap.getHeight());
                    toggleAt(cursor, scale);
                    return true;
                case KeyEvent.KEYCODE_DEL:
                case KeyEvent.KEYCODE_FORWARD_DEL:
                    removeNearest(cursor);
                    break;
                default:
                    return super.onKeyDown(keyCode, event);
            }
            invalidate();
            return true;
        }

        private int nearestIndex(List<Integer> divs, int coordinate) {
            int nearest = -1;
            int nearestDistance = Integer.MAX_VALUE;
            for (int i = 0; i < divs.size(); i++) {
                int distance = Math.abs(divs.get(i) - coordinate);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearest = i;
                }
            }
            return nearest;
        }

        private void toggleAt(int coordinate, float scale) {
            List<Integer> divs = axis == Axis.X ? xDivs : yDivs;
            int nearest = nearestIndex(divs, coordinate);
            if (nearest >= 0 && Math.abs(divs.get(nearest) - coordinate) * scale <= touchSlop) {
                divs.remove(nearest);
            } else {
                divs.add(coordinate);
                Collections.sort(divs);
            }
            changed();
        }

        private void removeNearest(int coordinate) {
            List<Integer> divs = axis == Axis.X ? xDivs : yDivs;
            int nearest = nearestIndex(divs, coordinate);
            if (nearest < 0) return;
            divs.remove(nearest);
            changed();
        }

        private void changed() {
            updateContentDescription();
            if (onChanged != null) onChanged.run();
            invalidate();
        }

        private static int clamp(int value, int min, int max) {
            return Math.max(min, Math.min(max, value));
        }

        private static int[] toArray(List<Integer> values) {
            int[] out = new int[values.size()];
            for (int i = 0; i < out.length; i++) out[i] = values.get(i);
            return out;
        }
    }
}
