import com.tencent.mm.resourceproguard.InputParam;
import com.tencent.mm.resourceproguard.Main;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;

public final class RunAndResGuard {
    public static void main(String[] args) throws Exception {
        String in = args[0];
        String outDir = args[1];
        String zipalign = args.length > 2 && !args[2].isEmpty() ? args[2] : null;
        String fixed = args.length > 3 && !args[3].isEmpty() ? args[3] : "radhe";
        String whitelist = args.length > 4 ? args[4] : "io.github.abdurazaaqmohammed.MPManager.R.drawable.*";

        new File(outDir).mkdirs();
        enableCaseSensitivity(new File(outDir));
        // gradleRun() copies finalApkBackupPath -> backup.apk before running,
        // then writes the processed APK to the same path. Feed it a copy so
        // the original signed APK is never touched.
        File working = new File(outDir, "final.apk");
        copy(new File(in), working);

        ArrayList<String> white = new ArrayList<>();
        for (String item : whitelist.split(",")) {
            if (!item.trim().isEmpty()) white.add(item.trim());
        }

        InputParam param = new InputParam.Builder()
                .setApkPath(new File(in).getAbsolutePath())
                .setOutBuilder(new File(outDir).getAbsolutePath())
                .setFinalApkBackupPath(working.getAbsolutePath())
                .setUse7zip(false)
                .setUseSign(false)
                .setKeepRoot(false)
                .setMergeDuplicatedRes(Boolean.getBoolean("mp.mergeDuplicatedRes"))
                .setWhiteList(white)
                .setFixedResName(fixed)
                .setCompressFilePattern(new ArrayList<>())
                .setZipAlign(zipalign)
                .setMinSDKVersion(23)
                .setTargetSDKVersion(37)
                .create();

        Main.gradleRun(param);
    }

    private static void enableCaseSensitivity(File dir) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        try {
            Process p = new ProcessBuilder("fsutil", "file", "setCaseSensitiveInfo",
                    dir.getAbsolutePath(), "enable")
                    .redirectErrorStream(true)
                    .start();
            p.getInputStream().transferTo(OutputStream.nullOutputStream());
            p.waitFor();
        } catch (Exception ignored) {
            // Older Windows builds may lack fsutil support; the run still
            // works, only case-differing resource names would merge.
        }
    }

    private static void copy(File from, File to) throws Exception {
        try (InputStream in = new FileInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }
}
