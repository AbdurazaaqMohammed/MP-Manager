package io.github.abdurazaaqmohammed.domain.apk;

import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.AdvWidget;
import io.github.abdurazaaqmohammed.domain.apk.OverlayOptions.DialogOptions;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Patch model helpers moved out of OverlayInjectorUtil.java (SE.md card 3 rows 11-12). */
public class OverlayPatchModel {

    /** Moved from OverlayInjectorUtil.java:2522-2545. */
    public static Map<String, byte[]> collectFontAssets(DialogOptions dialog, Consumer<String> debugLog) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        if (dialog == null) return out;
        List<String> paths = new ArrayList<>();
        if (dialog.dlgFontPath != null && !dialog.dlgFontPath.isEmpty()) paths.add(dialog.dlgFontPath);
        if (dialog.widgets != null) {
            for (AdvWidget w : dialog.widgets) {
                if (w != null && w.fontPath != null && !w.fontPath.isEmpty() && !paths.contains(w.fontPath)) {
                    paths.add(w.fontPath);
                }
            }
        }
        for (String p : paths) {
            try {
                File f = new File(p);
                if (!f.isFile() || f.length() <= 0 || f.length() > 10 * 1024 * 1024) continue;
                byte[] b = readBytes(f);
                if (b.length > 0) out.put(p, b);
            } catch (Exception e) {
                debugLog.accept("font skip " + p + ": " + e);
            }
        }
        return out;
    }

    /** Moved from OverlayInjectorUtil.java:2547-2555. */
    public static byte[] readBytes(File f) throws IOException {
        try (InputStream is = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    /** Moved from OverlayInjectorUtil.java:2557-2569. */
    public static File inferPatchRoot(File smaliFile, String className) {
        File dir = smaliFile.getParentFile();
        if (dir == null || className == null || !className.contains(".")) return dir;
        String[] parts = className.split("\\.");
        for (int i = parts.length - 2; i >= 0; i--) {
            if (dir != null && parts[i].equals(dir.getName())) {
                dir = dir.getParentFile();
            } else {
                break;
            }
        }
        return dir != null ? dir : smaliFile.getParentFile();
    }

    /** Moved from OverlayInjectorUtil.java:2765-2768. */
    public static String targetTypeDesc(String classDescriptor, String suffix, OverlayProtect.ProtectSpec ps) {
        if (ps != null) return ps.nextType();
        return classDescriptor.substring(0, classDescriptor.length() - 1) + suffix + ";";
    }

    /** Moved from OverlayInjectorUtil.java:2789-2795. */
    public static boolean hasVideo(DialogOptions opts) {
        return opts != null && notEmpty(opts.videoPath);
    }

    /** Moved from OverlayInjectorUtil.java:2789-2795. */
    public static boolean hasAudio(DialogOptions opts) {
        return opts != null && notEmpty(opts.audioPath);
    }

    /** Moved from OverlayInjectorUtil.java:2821-2832. */
    public static boolean hasUrl(DialogOptions opts) {
        return notEmpty(opts.positiveUrl) || notEmpty(opts.negativeUrl) || notEmpty(opts.neutralUrl);
    }

    /** Moved from OverlayInjectorUtil.java:2821-2832. */
    public static boolean hasAdvButtonUrl(DialogOptions opts) {
        if (opts.advanced && opts.widgets != null) {
            for (AdvWidget w : opts.widgets) {
                if (w != null && "button".equals(w.kind) && notEmpty(w.url)) return true;
            }
        }
        return false;
    }

    /** Moved from OverlayInjectorUtil.java:2834-2860. */
    public static boolean needsDismiss(DialogOptions opts) {
        if (!opts.advanced || opts.widgets == null) return false;
        for (AdvWidget w : opts.widgets) {
            if (w != null && "button".equals(w.kind)
                    && (w.url == null || w.url.trim().isEmpty())) return true;
        }
        return false;
    }

    /** Moved from OverlayInjectorUtil.java:2834-2860. */
    public static boolean needsBlink(DialogOptions opts) {
        if (!opts.advanced || opts.widgets == null) return false;
        for (AdvWidget w : opts.widgets) {
            if (w != null && w.btnAnim && !opts.rainbowAnim) return true;
        }
        return false;
    }

    /** Moved from OverlayInjectorUtil.java:2834-2860. */
    public static boolean needsWave(DialogOptions opts, float animBorderDp) {
        if (opts == null) return false;
        if (opts.animBorder && animBorderDp > 0) return true;
        if (opts.advanced && opts.widgets != null) {
            for (AdvWidget w : opts.widgets) {
                if (w != null && "button".equals(w.kind) && w.btnAnim) return true;
            }
        }
        return false;
    }

    /** Moved from OverlayInjectorUtil.java:2862-2864. */
    public static boolean notEmpty(String s) {
        return s != null && !s.trim().isEmpty();
    }

    /** Moved from OverlayInjectorUtil.java:2797-2819. */
    public static String resolveAudioAssetName(DialogOptions opts, OverlayProtect.ProtectSpec ps) {
        if (ps != null) return ps.audioAssetName;
        String ext = safeAudioExt(opts != null ? opts.audioPath : null);
        return "mpaud." + ext;
    }

    /** Moved from OverlayInjectorUtil.java:2797-2819. */
    public static String resolveAudioAssetName(DialogOptions opts, OverlayProtect.ProtectShared shared) {
        if (shared != null) return shared.audioAssetName;
        String ext = safeAudioExt(opts != null ? opts.audioPath : null);
        return "mpaud." + ext;
    }

    /** Moved from OverlayInjectorUtil.java:2797-2819. */
    public static String safeAudioExt(String path) {
        if (path == null) return "mp3";
        int dot = path.lastIndexOf('.');
        if (dot < 0 || dot + 1 >= path.length()) return "mp3";
        String ext = path.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        if ("mp3".equals(ext) || "m4a".equals(ext) || "ogg".equals(ext)
                || "wav".equals(ext) || "aac".equals(ext)) {
            return ext;
        }
        return "mp3";
    }
}
