package io.github.abdurazaaqmohammed.ui.database.graph;

import android.view.View;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.domain.database.graph.SchemaColumn;
import io.github.abdurazaaqmohammed.domain.database.graph.SchemaNode;

/** Theme-resolved colors for the schema graph canvas and detail panel. */
public final class GraphPalette {

    public final int canvas;
    public final int card;
    public final int viewCard;
    public final int header;
    public final int rowAlt;
    public final int stroke;
    public final int strokeSelected;
    public final int text;
    public final int muted;
    public final int edge;
    public final int inferred;
    public final int selectedEdge;
    public final int primary;
    public final int surfaceHigh;

    private final int tableBadge;
    private final int tableBadgeText;
    private final int recordBadge;
    private final int recordBadgeText;
    private final int viewBadge;
    private final int viewBadgeText;
    private final int junctionBadge;
    private final int junctionBadgeText;
    private final int ftsBadge;
    private final int ftsBadgeText;
    private final int pkColor;
    private final int fkColor;
    private final int notNullColor;
    private final int uniqueColor;

    public GraphPalette(View view) {
        canvas = color(view, com.google.android.material.R.attr.colorSurfaceContainerLowest);
        card = color(view, com.google.android.material.R.attr.colorSurface);
        viewCard = color(view, com.google.android.material.R.attr.colorSurfaceContainer);
        header = color(view, com.google.android.material.R.attr.colorSurfaceContainerHigh);
        rowAlt = color(view, com.google.android.material.R.attr.colorSurfaceContainerLow);
        stroke = color(view, com.google.android.material.R.attr.colorOutlineVariant);
        strokeSelected = color(view, com.google.android.material.R.attr.colorPrimary);
        text = color(view, com.google.android.material.R.attr.colorOnSurface);
        muted = color(view, com.google.android.material.R.attr.colorOnSurfaceVariant);
        edge = color(view, com.google.android.material.R.attr.colorOnSurfaceVariant);
        inferred = color(view, com.google.android.material.R.attr.colorTertiary);
        selectedEdge = color(view, com.google.android.material.R.attr.colorPrimary);
        primary = color(view, com.google.android.material.R.attr.colorPrimary);
        surfaceHigh = color(view, com.google.android.material.R.attr.colorSurfaceContainerHigh);
        tableBadge = color(view, com.google.android.material.R.attr.colorSecondaryContainer);
        tableBadgeText = color(view, com.google.android.material.R.attr.colorOnSecondaryContainer);
        recordBadge = color(view, com.google.android.material.R.attr.colorPrimaryContainer);
        recordBadgeText = color(view, com.google.android.material.R.attr.colorOnPrimaryContainer);
        viewBadge = color(view, com.google.android.material.R.attr.colorTertiaryContainer);
        viewBadgeText = color(view, com.google.android.material.R.attr.colorOnTertiaryContainer);
        junctionBadge = color(view, com.google.android.material.R.attr.colorPrimaryContainer);
        junctionBadgeText = color(view, com.google.android.material.R.attr.colorOnPrimaryContainer);
        ftsBadge = color(view, com.google.android.material.R.attr.colorSurfaceContainerHighest);
        ftsBadgeText = color(view, com.google.android.material.R.attr.colorOnSurfaceVariant);
        pkColor = color(view, com.google.android.material.R.attr.colorPrimary);
        fkColor = color(view, com.google.android.material.R.attr.colorTertiary);
        notNullColor = color(view, com.google.android.material.R.attr.colorOnSurfaceVariant);
        uniqueColor = color(view, com.google.android.material.R.attr.colorSecondary);
    }

    private static int color(View view, int attr) {
        return MaterialColors.getColor(view, attr);
    }

    public int badgeBackground(SchemaNode node) {
        if (node.record) return recordBadge;
        if (node.fts) return ftsBadge;
        if (node.view) return viewBadge;
        if (node.junction) return junctionBadge;
        return tableBadge;
    }

    public int badgeText(SchemaNode node) {
        if (node.record) return recordBadgeText;
        if (node.fts) return ftsBadgeText;
        if (node.view) return viewBadgeText;
        if (node.junction) return junctionBadgeText;
        return tableBadgeText;
    }

    public int indicatorColor(String label, SchemaColumn column) {
        if ("PK".equals(label)) return pkColor;
        if ("FK".equals(label)) return fkColor;
        if ("UNIQUE".equals(label)) return uniqueColor;
        return notNullColor;
    }
}
