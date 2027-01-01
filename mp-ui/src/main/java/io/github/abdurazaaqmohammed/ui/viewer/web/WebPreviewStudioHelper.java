package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Same-package helpers for the Web Preview Studio library rows.
 * Bodies moved verbatim from {@link WebPreviewStudioActivity}; every
 * member is static and works only on its parameters.
 */
final class WebPreviewStudioHelper {

    static final class VH extends RecyclerView.ViewHolder {
        final ImageView icon;
        final ImageView composeIcon;
        final TextView title, meta, status, path, dates;
        final ImageButton moreBtn;

        VH(View v) {
            super(v);
            icon = v.findViewById(R.id.wp_item_icon);
            composeIcon = v.findViewById(R.id.wp_item_compose_icon);
            title = v.findViewById(R.id.wp_item_title);
            meta = v.findViewById(R.id.wp_item_meta);
            status = v.findViewById(R.id.wp_item_status);
            path = v.findViewById(R.id.wp_item_path);
            dates = v.findViewById(R.id.wp_item_dates);
            moreBtn = v.findViewById(R.id.wp_item_more);
        }
    }
}