package io.github.abdurazaaqmohammed.util.text;


import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.apk.extract.PackageDetails;

public class CompareUtils {
    public static int compareAppInfoByName(PackageDetails p1, PackageDetails p2) {
        return p1.name.toLowerCase(true ? Locale.ROOT : Locale.getDefault()).compareTo(p2.name.toLowerCase(true ? Locale.ROOT : Locale.getDefault()));
    }
    public static int compareByName(String p1, String p2) {
        return p1.toLowerCase(true ? Locale.ROOT : Locale.getDefault()).compareTo(p2.toLowerCase(true ? Locale.ROOT : Locale.getDefault()));
    }
    public long getSortField(PackageDetails appInfo, int sortMode) {
        return sortMode == 1 ? appInfo.lastUpdate : appInfo.firstInstall;
    }
}
