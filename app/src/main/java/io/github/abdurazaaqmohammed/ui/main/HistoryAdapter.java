package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.feature.files.network.RemoteFile;

import io.github.abdurazaaqmohammed.util.io.SafFile;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import android.text.TextUtils;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.files.NavigationHistoryEntry;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;

public class HistoryAdapter extends ArrayAdapter<NavigationHistoryEntry> {
    private final MainActivity context;
    private boolean batchMode;
    private Set<Integer> selectedPositions = Collections.emptySet();

    public HistoryAdapter(MainActivity context, List<NavigationHistoryEntry> values) {
        super(context, android.R.layout.simple_list_item_1, new ArrayList<>());
        this.context = context;
        if (values != null) addNewestFirst(values);
    }

    /** Sets the batch selection state. The adapter copies the position set. */
    public void setBatchSelection(boolean batchMode, Set<Integer> selected) {
        this.batchMode = batchMode;
        this.selectedPositions = selected == null || selected.isEmpty()
                ? Collections.emptySet() : new HashSet<>(selected);
    }

    public void setData(List<NavigationHistoryEntry> values) {
        setNotifyOnChange(false);
        clear();
        if (values != null) addNewestFirst(values);
        notifyDataSetChanged();
    }

    /** Shows the newest history entry first and older entries below it. */
    private void addNewestFirst(List<NavigationHistoryEntry> values) {
        for (int i = values.size() - 1; i >= 0; i--) {
            add(values.get(i));
        }
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(context).inflate(R.layout.item_history, parent, false);
        }
        boolean selected = batchMode && selectedPositions.contains(position);
        int cardBg = MaterialColors.getColor(convertView,
                selected
                        ? com.google.android.material.R.attr.colorPrimaryContainer
                        : com.google.android.material.R.attr.colorSurfaceContainerHigh,
                Color.TRANSPARENT);
        if (convertView instanceof MaterialCardView card) {
            card.setCardBackgroundColor(cardBg);
        } else {
            convertView.setBackgroundColor(selected ? cardBg : Color.TRANSPARENT);
        }
        NavigationHistoryEntry entry = getItem(position);
        if (entry == null) return convertView;
        TextView fileNameView = convertView.findViewById(R.id.fileName);
        ImageView fileIconView = convertView.findViewById(R.id.fileIcon);
        TextView fileDateView = convertView.findViewById(R.id.fileDate);

        File file = entry.file();
        String fileName = file.getName();
        String path = SafFile.displayPathOf(file);
        if (file instanceof RemoteFile remote) path = remote.displayPath();
        if (entry.isZip() && !TextUtils.isEmpty(entry.zipPath())) {
            fileName = new File(entry.zipPath()).getName() + " (" + fileName + ")";
            path = path + "!/" + entry.zipPath();
        }
        FileNameTextView.setFileName(fileNameView, fileName, !entry.isOpenedFile());
        fileDateView.setText(path);
        fileDateView.setContentDescription(context.rss.getString(R.string.filepath));

        fileIconView.setColorFilter(null);
        if (entry.isOpenedFile()) {
            fileIconView.setImageDrawable(FileIconSpec.drawableForPath(context, fileName, false, context.theme));
        } else {
            fileIconView.setImageDrawable((entry.isZip() ? FileIconSpec.ARCHIVE : FileIconSpec.FOLDER).drawable(context));
        }
        return convertView;
    }
}
