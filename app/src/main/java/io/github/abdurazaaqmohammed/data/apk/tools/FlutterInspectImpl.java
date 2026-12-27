package io.github.abdurazaaqmohammed.data.apk.tools;

import io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterDetector;
import io.github.abdurazaaqmohammed.feature.apk.flutter.FlutterInfo;
import io.github.abdurazaaqmohammed.domain.apk.tools.FlutterInspect;
import io.github.abdurazaaqmohammed.domain.apk.tools.FlutterVersionInfo;
import io.github.abdurazaaqmohammed.util.archive.ZipCompat;

import net.lingala.zip4j.model.FileHeader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** Flutter detection, metadata parsing, and asset extraction adapter. */
public final class FlutterInspectImpl implements FlutterInspect {

    public FlutterInspectImpl() {
    }

    public FlutterInspectImpl(android.content.Context context) {
    }

    @Override
    public boolean isFlutterLib(String fileName) {
        return FlutterDetector.isFlutterLib(fileName);
    }

    @Override
    public boolean isFlutterApk(File apkFile) {
        return FlutterDetector.isFlutterApk(apkFile);
    }

    @Override
    public List<String> flutterAbis(File apkFile) {
        return FlutterDetector.getFlutterAbis(apkFile);
    }

    @Override
    public FlutterVersionInfo parseFromApk(File apkFile) {
        return toDomain(FlutterInfo.parseFromApk(apkFile));
    }

    @Override
    public FlutterVersionInfo parseFromLibrary(File libFile) {
        return toDomain(FlutterInfo.parseFromLibrary(libFile));
    }

    @Override
    public File extractAssets(File apkFile, File outputDir) throws IOException {
        if (apkFile == null || !apkFile.isFile()) throw new IOException("Invalid APK file");
        File dir = outputDir != null ? outputDir
                : new File(apkFile.getParentFile(), defaultAssetsDirName(apkFile.getName()));
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Cannot create output directory: " + dir);
        List<FileHeader> headers = ZipCompat.listHeaders(apkFile);
        if (headers != null) {
            for (FileHeader fh : headers) {
                if (fh == null || fh.isDirectory()) continue;
                String name = fh.getFileName();
                if (name == null || !name.startsWith(FlutterDetector.FLUTTER_ASSETS_DIR)) continue;
                String rel = name.substring(FlutterDetector.FLUTTER_ASSETS_DIR.length());
                if (rel.isEmpty() || rel.contains("..")) continue;
                File target = new File(dir, rel);
                File parent = target.getParentFile();
                if (parent != null && !parent.exists()) parent.mkdirs();
                try (InputStream is = ZipCompat.openEntry(apkFile, name);
                     OutputStream os = new FileOutputStream(target)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = is.read(buf)) != -1) os.write(buf, 0, n);
                }
            }
        }
        return dir;
    }

    @Override
    public String defaultAssetsDirName(String apkName) {
        if (apkName == null) return "flutter_assets_";
        return "flutter_assets_" + apkName.replace(".apk", "");
    }

    @Override
    public String formatFullInfo(FlutterVersionInfo info) {
        if (info == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("• Engine Commit: \n  ").append(info.engineCommit()).append("\n\n");
        sb.append("• Dart Snapshot Hash: \n  ").append(info.dartSnapshotHash()).append("\n\n");
        if (!info.dartFeatures().isEmpty()) {
            sb.append("• Snapshot Features: \n  ").append(info.dartFeatures()).append("\n\n");
        }
        if (!info.abis().isEmpty()) {
            sb.append("• Target ABIs: \n  ").append(String.join(", ", info.abis())).append("\n\n");
        }
        sb.append("• Assets: \n  ").append(info.assetsCount()).append(" files (Manifest: ")
                .append(info.hasManifest() ? "yes" : "no").append(")");
        return sb.toString();
    }

    @Override
    public String truncate(String value, int max) {
        if (value == null) return "Unknown";
        return value.length() > max ? value.substring(0, max) + "…" : value;
    }

    private static FlutterVersionInfo toDomain(FlutterInfo info) {
        if (info == null) return null;
        return new FlutterVersionInfo(info.engineCommit, info.dartSnapshotHash, info.dartFeatures,
                info.abis, info.assetsCount, info.hasManifest);
    }
}
