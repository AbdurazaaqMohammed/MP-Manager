package io.github.abdurazaaqmohammed.ui.main;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;


public class BookmarksAdapter extends ArrayAdapter<File> {

    public interface Callbacks {
        String labelOf(File file);

        boolean isBatchMode();

        boolean isBatchSelected(int position);
    }

    private final MainActivity context;
    public final ArrayList<File> values;
    private final Callbacks callbacks;

    public BookmarksAdapter(MainActivity context, ArrayList<File> values, Callbacks callbacks) {
        super(context, R.layout.item_bookmark, values);
        this.context = context;
        this.values = values;
        this.callbacks = callbacks;
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_bookmark, parent, false);
        }
        File file = values.get(position);
        TextView fileNameView = convertView.findViewById(R.id.bookmarkName);
        TextView filePathView = convertView.findViewById(R.id.bookmarkPath);
        ImageView fileIconView = convertView.findViewById(R.id.bookmarkIcon);
        ImageView dragHandle = convertView.findViewById(R.id.bookmarkDragHandle);

        String label = callbacks != null ? callbacks.labelOf(file) : null;
        bindBookmarkItem(context, file, label, fileIconView, fileNameView, filePathView);

        boolean batch = callbacks != null && callbacks.isBatchMode();
        convertView.setBackgroundColor(batch && callbacks.isBatchSelected(position)
                ? MaterialColors.getColor(convertView, com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY)
                : Color.TRANSPARENT);

        if (dragHandle != null) {
            dragHandle.setVisibility(View.GONE);
        }

        return convertView;
    }

    public static void bindBookmarkItem(
            MainActivity activity,
            File rawFile,
            String customLabel,
            ImageView iconView,
            TextView nameView,
            TextView pathView) {
        File file = SafFs.wrap(rawFile);
        String displayPath = SafFile.displayPathOf(file);
        String name = (customLabel != null && !customLabel.isEmpty()) ? customLabel : file.getName();
        if (name == null || name.isEmpty()) {
            name = displayPath;
        }
        nameView.setText(name);
        if (pathView != null) {
            if (displayPath == null || displayPath.isEmpty()) {
                pathView.setVisibility(View.GONE);
            } else {
                pathView.setText(displayPath);
                pathView.setVisibility(View.VISIBLE);
            }
        }
        iconView.setColorFilter(null);
        iconView.setImageDrawable(
                FileIconSpec.forPath(file.getPath(), !file.isFile(), activity.theme).drawable(activity));
    }
}
