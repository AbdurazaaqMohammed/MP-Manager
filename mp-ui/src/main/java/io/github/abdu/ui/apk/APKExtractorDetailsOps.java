// APKExtractorActivity icon and extracted-index detail loading. Bodies move verbatim from APKExtractorActivity.

package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsApkExtract;
import io.github.abdu.feature.apk.ExtractedApksIndex;
import io.github.abdu.domain.apk.extract.ApkExtractPort;
import io.github.abdu.domain.apk.extract.ExtractedApkEntry;
import io.github.abdu.domain.apk.extract.PackageDetails;
import io.github.abdu.util.misc.AppExecutors;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class APKExtractorDetailsOps {
    private APKExtractorDetailsOps() {}

    public static Bitmap drawableToBitmap(APKExtractorActivity host, Drawable drawable) {
        if (drawable instanceof BitmapDrawable)
            return ((BitmapDrawable) drawable).getBitmap();
        Bitmap bitmap = Bitmap.createBitmap(drawable.getIntrinsicWidth(), drawable.getIntrinsicHeight(),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);
        return bitmap;
    }
    static void loadAdditionalDetails(APKExtractorActivity host, List<PackageDetails> apps, AppRecyclerViewAdapter adapter) {
        // Also scan Extracted APKs folder to populate corner status badges
        ApkExtractPort extract = UiPortsApkExtract.apkExtractOperations();
        try {
            Map<String, List<ExtractedApkEntry>> portIndex = extract.scanExtractedIndex();
            final Map<String, List<ExtractedApksIndex.Entry>> extractedIndex = new HashMap<>();
            if (portIndex != null) {
                for (Map.Entry<String, List<ExtractedApkEntry>> e : portIndex.entrySet()) {
                    List<ExtractedApksIndex.Entry> rows = new ArrayList<>();
                    if (e.getValue() != null) {
                        for (ExtractedApkEntry entry : e.getValue()) {
                            if (entry != null) {
                                rows.add(new ExtractedApksIndex.Entry(entry.file, entry.version));
                            }
                        }
                    }
                    extractedIndex.put(e.getKey(), rows);
                }
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (host.appAdapter[0] != null) host.appAdapter[0].setExtractedIndex(extractedIndex);
                if (host.appAdapter[1] != null) host.appAdapter[1].setExtractedIndex(extractedIndex);
            });
        } catch (Exception ignored) {}

        for (int i = 0; i < apps.size(); i++) {
            PackageDetails app = apps.get(i);
            try {
                if (app.packageName != null) {
                    extract.getCachedOrLoadIcon(app.packageName, (int) app.getVersionCode());
                }
            } catch (Exception ignored) {}
        }
    }
}
