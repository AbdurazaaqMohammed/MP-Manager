package io.github.abdurazaaqmohammed.ui.common.views;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Spanned;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import java.util.Objects;

import io.github.abdurazaaqmohammed.ui.common.util.FileNameEllipsizer;

/**
 * {@link AppCompatTextView} that keeps file extensions visible when long file
 * names overflow single-line or multi-line bounds (for example,
 * {@code prefix….apk}). Directories and extensionless names fall back to the
 * view's standard ellipsize mode.
 */
public class FileNameTextView extends AppCompatTextView {

    private CharSequence rawText = "";
    private boolean preserveExtension = true;
    private boolean updatingDisplay;

    private String lastRaw;
    private int lastWidth = -1;
    private int lastMaxLines = -1;
    private float lastTextSize = -1f;
    private Typeface lastTypeface;
    private boolean lastPreserve;
    private String lastRendered;

    public FileNameTextView(@NonNull Context context) {
        super(context);
    }

    public FileNameTextView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public FileNameTextView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        if (!updatingDisplay) {
            rawText = text != null ? text : "";
            lastRendered = null;
        }
        super.setText(text, type);
    }

    /** Controls whether truncation keeps a trailing file extension visible. */
    public void setPreserveExtension(boolean preserve) {
        if (preserveExtension != preserve) {
            preserveExtension = preserve;
            lastRendered = null;
            requestLayout();
        }
    }

    /** Returns the un-ellipsized text supplied to this view. */
    @NonNull
    public CharSequence getRawText() {
        return rawText;
    }

    /**
     * Binds a file or directory name to {@code view}, preserving the trailing
     * extension for files when {@code view} is a {@link FileNameTextView}.
     */
    public static void setFileName(@Nullable TextView view, @Nullable CharSequence name, boolean isDirectory) {
        if (view == null) {
            return;
        }
        if (view instanceof FileNameTextView fnv) {
            fnv.setPreserveExtension(!isDirectory);
        }
        view.setText(name);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int widthSize = MeasureSpec.getSize(widthMeasureSpec);
        if (widthMode != MeasureSpec.UNSPECIFIED && widthSize > 0 && !(rawText instanceof Spanned)) {
            int available = widthSize - getCompoundPaddingLeft() - getCompoundPaddingRight();
            int maxLines = getMaxLines();
            float textSize = getTextSize();
            Typeface tf = getTypeface();
            String raw = rawText.toString();
            if (lastRendered == null
                    || !raw.equals(lastRaw)
                    || lastWidth != available
                    || lastMaxLines != maxLines
                    || Float.compare(lastTextSize, textSize) != 0
                    || !Objects.equals(lastTypeface, tf)
                    || lastPreserve != preserveExtension) {
                lastRaw = raw;
                lastWidth = available;
                lastMaxLines = maxLines;
                lastTextSize = textSize;
                lastTypeface = tf;
                lastPreserve = preserveExtension;
                lastRendered = FileNameEllipsizer.ellipsizeForTextView(
                        this, raw, available, maxLines, preserveExtension);
            }
            if (lastRendered != null && !TextUtils.equals(getText(), lastRendered)) {
                updatingDisplay = true;
                try {
                    super.setText(lastRendered, BufferType.NORMAL);
                } finally {
                    updatingDisplay = false;
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
