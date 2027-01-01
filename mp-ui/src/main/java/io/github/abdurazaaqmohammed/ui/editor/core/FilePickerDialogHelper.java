package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.Comparator;
import java.util.Locale;

/** Static clusters moved out of FilePickerDialog; method bodies are unchanged. */
public final class FilePickerDialogHelper {

    private FilePickerDialogHelper() { }

    public static Comparator<File> sortComparator(int sortBy, boolean reverse) {
        return (f1, f2) -> {
            int result;
            switch (sortBy) {
                case 1:
                    result = Long.compare(f1.length(), f2.length());
                    break;
                case 2:
                    result = Long.compare(f1.lastModified(), f2.lastModified());
                    break;
                case 3:
                    result = extOf(f1).compareToIgnoreCase(extOf(f2));
                    if (result == 0) result = FileSorting.compareNaturalIgnoreCase(f1.getName(), f2.getName());
                    break;
                default:
                    result = FileSorting.compareNaturalIgnoreCase(f1.getName(), f2.getName());
                    break;
            }
            if (f1.isDirectory() && !f2.isDirectory()) return -1;
            if (!f1.isDirectory() && f2.isDirectory()) return 1;
            return reverse ? -result : result;
        };
    }

    private static String extOf(File f) {
        return FilenameUtils.getExtension(f.getName());
    }

    public static boolean passesExtension(File f, String[] extensions) {
        if (extensions == null || extensions.length == 0) return true;
        String ext = FilenameUtils.getExtension(f.getName()).toLowerCase(Locale.ROOT);
        for (String allowed : extensions) {
            String a = allowed.toLowerCase(Locale.ROOT);
            if (a.startsWith(".")) a = a.substring(1);
            if (ext.equals(a)) return true;
        }
        return false;
    }

    public static boolean matchesFilter(File f, int filter) {
        if (filter == 0) return true;
        return (filter == 1) ? f.isFile() : f.isDirectory();
    }

    public static RadioGroup buildSortOptions(Context dialogContext, String[] options, int sortBy) {
        RadioGroup group = new RadioGroup(dialogContext);
        group.setPadding(dp(dialogContext, 16), dp(dialogContext, 8),
                dp(dialogContext, 16), dp(dialogContext, 8));
        for (int i = 0; i < options.length; i++) {
            RadioButton rb = new RadioButton(dialogContext);
            rb.setText(options[i]);
            rb.setId(i);
            rb.setMinimumHeight(dp(dialogContext, 48));
            AppFont.applyTo(rb);
            if (i == sortBy) rb.setChecked(true);
            group.addView(rb);
        }
        return group;
    }

    public static void applyAppFontToTexts(View root) {
        if (root instanceof TextView text) AppFont.applyTo(text);
        if (root instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyAppFontToTexts(group.getChildAt(i));
            }
        }
    }

    public static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }
}