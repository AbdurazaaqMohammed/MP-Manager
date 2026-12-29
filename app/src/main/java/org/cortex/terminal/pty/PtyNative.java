package org.cortex.terminal.pty;

/**
 * The functions of libcortex-pty.so, for apps that use Cortex's runtime with a root file system of
 * their own (docs/embedding.md). The name of the class and of its package are part of the library's: they
 * must stay as they are.
 */
public final class PtyNative {
    static {
        System.loadLibrary("cortex-pty");
    }

    private PtyNative() {}

    /**
     * Starts a program in a new terminal.
     *
     * @param cmd     the program's path, libcortex-run.so in nativeLibraryDir for one of the root file system
     * @param args    its arguments, without its name
     * @param envVars its whole environment, as "NAME=value"
     * @param cwd     the directory it starts in, a path of Android's, or null
     * @return the descriptor of the terminal's other side, to read from and write to, and the process
     *         id; null when it could not be started
     */
    public static native int[] createPty(
            String cmd, String[] args, String[] envVars, String cwd, int rows, int cols, int widthPx, int heightPx);

    /** Tells the programs in the terminal its new size. */
    public static native void setPtyWindowSize(int masterFd, int rows, int cols, int widthPx, int heightPx);

    /** Waits for the end of a process of {@link #createPty}: its exit code, or minus the signal that ended it. */
    public static native int waitForProcess(int pid);

    /** Sends a signal to a process, or to a process group (minus its id). */
    public static native void killProcess(int pid, int sig);

    public static native void closeFd(int fd);

    /**
     * Unpacks a tar archive (plain, or compressed with Zstandard) into a directory, its hard links as
     * symbolic ones or copies. 0 when all of it was unpacked. It is for archives of your own: one with an
     * entry or a link that leads out of the directory is refused, and an absolute link does.
     */
    public static native int extractTar(String tarPath, String destDir);

    /** The same, with the archive read from a descriptor, which stays open. */
    public static native int extractTarFd(int fd, String destDir);
}
