package io.github.abdurazaaqmohammed.feature.webpreview.ui;

import android.view.View;

import androidx.compose.ui.platform.ComposeView;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;

/**
 * Legacy row indicator stub kept for source compatibility after removing File Explorer
 * preview badges. Never instantiates Compose content or starts background scans.
 */
public final class PreviewAvailabilityIndicator {

    private PreviewAvailabilityIndicator() {}

    public static void clear(ComposeView indicator) {
        if (indicator != null) {
            indicator.setTag(null);
            indicator.setVisibility(View.GONE);
        }
    }

    public static void bind(ComposeView indicator, File target, boolean isInZip, int position) {
        clear(indicator);
    }

    public static void bindZipEntry(ComposeView indicator, ZipEntryInfo entry, int position) {
        clear(indicator);
    }
}
