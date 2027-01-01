package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Shared side-by-side diff-row holder for both compare adapters. */
class SideHolder extends RecyclerView.ViewHolder {
    final TextView numOld;
    final TextView old;
    final TextView numNew;
    final TextView newText;

    SideHolder(View view) {
        super(view);
        numOld = view.findViewById(R.id.side_num_old);
        old = view.findViewById(R.id.side_old);
        numNew = view.findViewById(R.id.side_num_new);
        newText = view.findViewById(R.id.side_new);
    }
}
