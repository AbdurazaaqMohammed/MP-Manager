package io.github.abdurazaaqmohammed.feature.system.linux;

import android.content.Context;
import android.os.Build;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Entry point for Cortex's runtime package ({@code cortex-runtime-VERSION.zip}).
 *
 * <p>Cortex runs a glibc distribution with a Debian/Ubuntu layout without PRoot, container,
 * namespace or root: {@code libcortex-run.so} prepares the rootfs inside app-private storage
 * and then becomes the program itself, so its stdin, stdout, signals and exit code are the
 * program's. Android only executes files from the app's library directory, therefore the four
 * shipped libraries have to be unpacked there, which is what
 * {@code packaging { jniLibs { useLegacyPackaging = true } }} in {@code app/build.gradle} does.
 *
 * <p>Nothing here touches the network; {@link CortexRootfsManager} owns downloads.
 */
public final class CortexRuntime {

    /** The program the app starts. Everything else in the package is loaded by it. */
    public static final String RUN_SO = "libcortex-run.so";
    /** The ELF runner: libcortex-run.so executes this one to load a program of the rootfs. */
    public static final String EXEC_SO = "libcortex-exec.so";
    /** Preloaded into every program; maps /usr, /etc and the rest into the rootfs. */
    public static final String HOOK_SO = "libcortex-hook.so";
    /** The JNI library that creates a real PTY; the interactive shell runs on one. */
    public static final String PTY_SO = "libcortex-pty.so";

    /** Cortex's runtime is built for API 24 and newer. */
    public static final int MIN_API = 24;

    /** Architecture of the rootfs must match the ABI of the app's process. */
    private static final String ABI_ARM64 = "arm64-v8a";
    private static final String ABI_ARMHF = "armeabi-v7a";

    private static final String[] SHIPPED = {RUN_SO, EXEC_SO, HOOK_SO, PTY_SO};

    private static final String APT_SANDBOX_CONF =
            "APT::Sandbox::User \"root\";\nAPT::Sandbox::Seccomp \"false\";\n";

    private static final String RESOLV_CONF = "nameserver 1.1.1.1\n";

    private CortexRuntime() {
    }

    /** True when the device can run Cortex's runtime at all (API level and ABI). */
    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= MIN_API && preferredAbi() != null;
    }

    /** The ABI whose rootfs this device needs, or null when neither arm64 nor armhf is usable. */
    public static String preferredAbi() {
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis == null) {
            return null;
        }
        for (String abi : abis) {
            if (ABI_ARM64.equals(abi) || ABI_ARMHF.equals(abi)) {
                return abi;
            }
        }
        return null;
    }

    public static File runFile(Context context) {
        return new File(context.getApplicationInfo().nativeLibraryDir, RUN_SO);
    }

    /** True when all four libraries were unpacked into the app's library directory. */
    public static boolean isRuntimeShipped(Context context) {
        String dir = context.getApplicationInfo().nativeLibraryDir;
        if (dir == null || dir.isEmpty()) {
            return false;
        }
        for (String name : SHIPPED) {
            if (!new File(dir, name).isFile()) {
                return false;
            }
        }
        return true;
    }

    /** Base folder inside {@code no_backup/addons/cortex} holding rootfs and state stamp. */
    public static File cortexDir(Context context) {
        return io.github.abdurazaaqmohammed.util.misc.AddonsDir.dir(context, "cortex");
    }

    /** The rootfs. Cortex refuses one on /sdcard: it has to be app-private storage. */
    public static File rootfsDir(Context context) {
        return io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrate(
                new File(context.getFilesDir(), "rootfs"),
                new File(cortexDir(context), "rootfs"));
    }

    public static File downloadDir(Context context) {
        return new File(context.getCacheDir(), "cortex-download");
    }

    public static File aptStampFile(Context context) {
        return io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrate(
                new File(context.getFilesDir(), "cortex-apt.stamp"),
                new File(cortexDir(context), "cortex-apt.stamp"));
    }

    /** True when a usable glibc system is unpacked and its package manager is present. */
    public static boolean isRootfsInstalled(Context context) {
        File rootfs = rootfsDir(context);
        // exists() follows links: /bin/sh and /usr/bin/apt are symlinks in the Ubuntu base.
        return new File(rootfs, "etc/os-release").exists()
                && new File(rootfs, "bin/sh").exists()
                && new File(rootfs, "usr/bin/apt").exists();
    }

    public static boolean isAptConfigured(Context context) {
        return aptStampFile(context).isFile();
    }

    /**
     * Builds {@code libcortex-run.so --rootfs DIR [-w CWD] -- /bin/sh -c COMMAND}.
     *
     * @param cwd directory of the rootfs to start in, or null/empty for the user's home
     */
    public static List<String> buildCommand(Context context, String command, String cwd) {
        List<String> argv = new ArrayList<>();
        argv.add(runFile(context).getAbsolutePath());
        argv.add("--rootfs");
        argv.add(rootfsDir(context).getAbsolutePath());
        if (cwd != null && !cwd.isEmpty()) {
            argv.add("-w");
            argv.add(cwd);
        }
        argv.add("--");
        argv.add("/bin/sh");
        argv.add("-c");
        argv.add(command);
        return argv;
    }

    /**
     * Builds {@code libcortex-run.so --rootfs DIR -- /bin/sh -i}: the same start as
     * {@link #buildCommand}, for a shell that stays alive instead of one command.
     */
    /**
     * The shell of the rootfs, as the host path it has in app-private storage. Cortex's PTY library
     * only treats a program as part of the rootfs when the path starts with the rootfs, so passing
     * {@code /bin/sh} would start Android's own shell instead.
     */
    public static File shellFile(Context context) {
        File rootfs = rootfsDir(context);
        File shell = new File(rootfs, "bin/sh");
        return shell.exists() ? shell : new File(rootfs, "bin/bash");
    }

    /** The working directory of the shell; the rootfs has its own home, not the app's. */
    public static File homeDir(Context context) {
        File rootfs = rootfsDir(context);
        File home = new File(rootfs, "root");
        return home.isDirectory() ? home : rootfs;
    }

    /**
     * The Ubuntu base image has no {@code sudo}, and the shell already runs as root, so a
     * pass-through keeps the command people type out of habit working.
     */
    public static void ensureSudoShim(Context context) {
        File shim = new File(rootfsDir(context), "usr/local/bin/sudo");
        if (shim.isFile()) {
            return;
        }
        File parent = shim.getParentFile();
        if (parent == null || (!parent.isDirectory() && !parent.mkdirs())) {
            return;
        }
        try {
            writeText(shim, "#!/bin/sh\nexec \"$@\"\n");
            chmod(shim, 0755);
        } catch (IOException ignored) {
            // The shell works without it; this only spares the "sudo: not found" surprise.
        }
    }

    /**
     * Copies {@code libcortex-hook.so} into the rootfs. The loader reads it from there, and Android
     * keeps the shipped copy in the APK's library directory, which is not inside the rootfs.
     */
    public static void ensureHookLibrary(Context context) throws IOException {
        File target = new File(rootfsDir(context), "usr/lib/" + HOOK_SO);
        File source = new File(context.getApplicationInfo().nativeLibraryDir, HOOK_SO);
        if (target.length() > 0 && target.length() == source.length()) {
            return;
        }
        File parent = target.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create " + parent);
        }
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target, false)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        chmod(target, 0644);
    }

    /**
     * The whole environment of the interactive shell; a process started on a PTY gets nothing
     * from the app unless it is listed here.
     *
     * <p>No {@code LD_LIBRARY_PATH} on purpose: the only paths this app has would point the
     * rootfs's programs at Android's own libc. {@code TERM} is what makes a program draw its
     * progress bar and colours, and {@code PS1} keeps the prompt short.
     */
    public static String[] interactiveEnvironment(Context context) {
        String root = rootfsDir(context).getAbsolutePath();
        List<String> env = new ArrayList<>();
        env.add("TERM=xterm-256color");
        env.add("COLORTERM=truecolor");
        env.add("HOME=" + homeDir(context).getAbsolutePath());
        env.add("CORTEX_ROOT=" + root);
        env.add("TMPDIR=/tmp");
        env.add("PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:/system/bin");
        env.add("LD_LIBRARY_PATH=" + libraryPath(root));
        // glibc 2.35+ restarts threads through rseq, which the hook cannot follow into the rootfs.
        env.add("GLIBC_TUNABLES=glibc.pthread.rseq=0");
        env.add("LANG=C.UTF-8");
        env.add("LC_ALL=C.UTF-8");
        env.add("LOCPATH=" + root + "/usr/lib/locale");
        env.add("USER=root");
        env.add("LOGNAME=root");
        env.add("SHELL=/bin/sh");
        env.add("HOSTNAME=localhost");
        env.add("PS1=# ");
        env.add("DPKG_DEB_THREADS_MAX=1");
        env.add("XZ_OPT=-T1");
        env.add("XZ_DEFAULTS=-T1");
        env.add("DEBIAN_FRONTEND=noninteractive");
        env.add("DEBCONF_FRONTEND=noninteractive");
        env.add("DEBCONF_NONINTERACTIVE_SEEN=true");
        env.add("TZDIR=" + root + "/usr/share/zoneinfo");
        env.add("TERMINFO_DIRS=" + root + "/usr/share/terminfo:" + root + "/lib/terminfo");
        env.add("GCONV_PATH=" + gconvPath(root));
        // Both of them, never one instead of the other: the runner starts a rootfs program on the
        // loader of the rootfs, and the hook is what makes the paths that program opens resolve
        // inside the rootfs. Without the hook the shell still starts, but every command it runs is
        // resolved against Android's own file system, so `cat /etc/os-release` says "No such file".
        File runner = new File(context.getApplicationInfo().nativeLibraryDir, EXEC_SO);
        if (runner.isFile()) {
            env.add("CORTEX_EXEC_RUNNER=" + runner.getAbsolutePath());
        }
        File hook = new File(context.getApplicationInfo().nativeLibraryDir, HOOK_SO);
        if (hook.isFile()) {
            env.add("LD_PRELOAD=" + root + "/usr/lib/" + HOOK_SO);
        }
        return env.toArray(new String[0]);
    }

    /** Where a glibc program of the rootfs finds its libraries. */
    private static String libraryPath(String root) {
        String[] dirs = {
                "/usr/lib", "/lib", "/usr/local/lib",
                "/usr/lib/aarch64-linux-gnu", "/lib/aarch64-linux-gnu",
                "/usr/lib/arm-linux-gnueabihf", "/lib/arm-linux-gnueabihf",
                "/usr/lib/systemd", "/lib/systemd",
        };
        StringBuilder path = new StringBuilder();
        for (String dir : dirs) {
            if (path.length() > 0) {
                path.append(':');
            }
            path.append(root).append(dir);
        }
        return path.toString();
    }

    /** The locale conversion tables; apt prints its messages through them. */
    private static String gconvPath(String root) {
        String triplet = ABI_ARMHF.equals(preferredAbi()) ? "arm-linux-gnueabihf" : "aarch64-linux-gnu";
        return root + "/usr/lib/" + triplet + "/gconv";
    }

    /** Starts a command of the rootfs; the returned process is the program itself. */
    public static Process start(Context context, String command, String cwd) throws IOException {
        if (!isRuntimeShipped(context)) {
            throw new IOException("Cortex runtime libraries are missing from " + RUN_SO);
        }
        if (!isRootfsInstalled(context)) {
            throw new IOException("No rootfs installed at " + rootfsDir(context));
        }
        ProcessBuilder builder = new ProcessBuilder(buildCommand(context, command, cwd));
        builder.redirectErrorStream(true);
        Map<String, String> env = builder.environment();
        if (!env.containsKey("TERM")) {
            env.put("TERM", "xterm-256color");
        }
        if (!env.containsKey("LANG")) {
            env.put("LANG", "C.UTF-8");
        }
        return builder.start();
    }

    /** Runs a command and waits for it, discarding its output. Returns the exit code. */
    public static int runAndWait(Context context, String command, String cwd) throws IOException {
        Process process = start(context, command, cwd);
        AppExecutors.io().execute(() -> drain(process.getInputStream()));
        try {
            return process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while running: " + command, e);
        } finally {
            process.destroy();
        }
    }

    /**
     * Runs {@code --prepare}: makes the whole rootfs ready again, for instance after files were
     * unpacked into it later. Every ordinary start already does the checks that are missing.
     */
    public static int prepareRootfs(Context context) throws IOException {
        List<String> argv = new ArrayList<>();
        argv.add(runFile(context).getAbsolutePath());
        argv.add("--rootfs");
        argv.add(rootfsDir(context).getAbsolutePath());
        argv.add("--prepare");
        ProcessBuilder builder = new ProcessBuilder(argv);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        AppExecutors.io().execute(() -> drain(process.getInputStream()));
        try {
            return process.waitFor();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted while preparing the rootfs", e);
        } finally {
            process.destroy();
        }
    }

    /**
     * Writes what {@code apt} needs before it is used for the first time: its own sandbox cannot
     * work under Android's seccomp filter, and the rootfs has no resolver of its own.
     */
    public static void applyAptConfig(Context context) throws IOException {
        File rootfs = rootfsDir(context);
        File sandbox = new File(rootfs, "etc/apt/apt.conf.d/99sandbox");
        writeText(sandbox, APT_SANDBOX_CONF);
        File resolv = new File(rootfs, "etc/resolv.conf");
        deleteIfPresent(resolv);
        writeText(resolv, RESOLV_CONF);
    }

    /**
     * glibc and libc-bin have to be held: a newer libc replaces the files Cortex patched while
     * apt runs, and the next program apt starts would be ended by Android.
     */
    public static int holdLibcPackages(Context context) throws IOException {
        return runAndWait(context, "DEBIAN_FRONTEND=noninteractive apt-mark hold libc6 libc-bin", "/");
    }

    public static void markAptConfigured(Context context) throws IOException {
        writeText(aptStampFile(context), "1\n");
    }

    static void writeText(File file, String text) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("cannot create directory " + parent);
        }
        try (OutputStream out = new FileOutputStream(file, false)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    public static boolean isSymlink(File file) {
        try {
            StructStat stat = Os.lstat(file.getAbsolutePath());
            return (stat.st_mode & OsConstants.S_IFMT) == OsConstants.S_IFLNK;
        } catch (Exception e) {
            return false;
        }
    }

    /** Deletes a file or a symbolic link itself, never the file a link points at. */
    static void deleteIfPresent(File file) throws IOException {
        if (!file.exists() && !isSymlink(file)) {
            return;
        }
        if (!file.delete() && (file.exists() || isSymlink(file))) {
            throw new IOException("cannot delete " + file);
        }
    }

    /** chmod with the permission bits of a tar entry; failures are not fatal for a rootfs. */
    static void chmod(File file, int mode) {
        try {
            Os.chmod(file.getAbsolutePath(), mode & 07777);
        } catch (Exception ignored) {
            // A rootfs that keeps group/other bits is still usable; permissions of /bin/sh matter.
        }
    }

    private static void drain(InputStream stream) {
        byte[] buffer = new byte[8192];
        try (InputStream in = stream) {
            while (in.read(buffer) != -1) {
                // Discard: the caller only needs the exit code.
            }
        } catch (IOException ignored) {
            // The process may have been destroyed while we were reading.
        }
    }
}