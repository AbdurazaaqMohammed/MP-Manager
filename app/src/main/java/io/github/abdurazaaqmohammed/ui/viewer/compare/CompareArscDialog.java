package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.Context;

import androidx.annotation.Nullable;

import java.io.File;

/** Entry point wrapper that opens the full ARSC comparison options dialog. */
public class CompareArscDialog {
    private final Context context;
    private final String file1;
    private final String file2;
    @Nullable
    private final String label1;
    @Nullable
    private final String label2;

    public CompareArscDialog(Context context, String file1, String file2) {
        this(context, file1, file2, null, null);
    }

    public CompareArscDialog(Context context, String file1, String file2,
                             @Nullable String label1, @Nullable String label2) {
        this.context = context;
        this.file1 = file1;
        this.file2 = file2;
        this.label1 = label1;
        this.label2 = label2;
    }

    public void show() {
        new CompareArscOptionsDialog(
                context, new File(file1), new File(file2), label1, label2).show();
    }
}
