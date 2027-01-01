package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;

/** Builds the shared diff-row holders for both compare adapters. */
final class DiffHolders {

    private DiffHolders() {
    }

    static RecyclerView.ViewHolder create(ViewGroup parent, boolean unified) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (unified) {
            return new UnifiedHolder(inflater.inflate(R.layout.item_dex_diff_unified, parent, false));
        }
        return new SideHolder(inflater.inflate(R.layout.item_dex_diff_side, parent, false));
    }
}
