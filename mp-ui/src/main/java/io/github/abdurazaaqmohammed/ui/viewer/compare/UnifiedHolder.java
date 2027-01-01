package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Shared unified diff-row holder for both compare adapters. */
class UnifiedHolder extends RecyclerView.ViewHolder {
    final View rowOld;
    final View rowNew;
    final TextView numOld;
    final TextView markerOld;
    final TextView textOld;
    final TextView numNew;
    final TextView markerNew;
    final TextView textNew;

    UnifiedHolder(View view) {
        super(view);
        rowOld = view.findViewById(R.id.unified_row_old);
        rowNew = view.findViewById(R.id.unified_row_new);
        numOld = view.findViewById(R.id.unified_num_old);
        markerOld = view.findViewById(R.id.unified_marker_old);
        textOld = view.findViewById(R.id.unified_text_old);
        numNew = view.findViewById(R.id.unified_num_new);
        markerNew = view.findViewById(R.id.unified_marker_new);
        textNew = view.findViewById(R.id.unified_text_new);
    }
}
