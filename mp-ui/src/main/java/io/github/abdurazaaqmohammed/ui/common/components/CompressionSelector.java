package io.github.abdurazaaqmohammed.ui.common.components;

import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import io.github.abdurazaaqmohammed.ui.common.util.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/** Binds the four APK compression choices to an existing field. */
public final class CompressionSelector {
    private CompressionSelector() {}

    public static void bindApk(AutoCompleteTextView input, String saved, Consumer<String> onSelected) {
        List<String> levels = CompressionLevelLabels.apkLevels();
        List<String> labels = new ArrayList<>(levels.size());
        for (String level : levels) labels.add(CompressionLevelLabels.apkLabel(input.getContext(), level));
        int index = Math.max(0, levels.indexOf(CompressionLevelLabels.normalizeApkLevel(saved)));
        input.setAdapter(new ArrayAdapter<>(input.getContext(), android.R.layout.simple_dropdown_item_1line, labels));
        input.setText(labels.get(index), false);
        input.setOnItemClickListener((parent, view, position, id) -> onSelected.accept(levels.get(position)));
        AppFont.applyTo(input);
    }
}
