package io.github.abdurazaaqmohammed.domain.perf2;

public final class StorageListPathRules {

    public static final StorageListPathRules defaultInstance = new StorageListPathRules();

    private StorageListPathRules() {
    }

    public boolean isPackageRootDir(String norm) {
        if (norm == null) return false;
        return norm.equals("/sdcard/Android/data") || norm.equals("/sdcard/Android/obb")
                || norm.matches("^/storage/emulated/\\d+/Android/(?:data|obb)$");
    }
}
