package io.github.abdu.privilege.internal;

import io.github.abdu.privilege.api.ShellSession.ShellResult;
import io.github.abdu.util.text.ShellQuote;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

// RootManager single file read, write, append, touch, link. Bodies move verbatim from RootManager.
public final class RootFileIoOps {

    private RootFileIoOps() {
    }

    public static void touch(RootManager host, String path) throws IOException {
        if (NativeRootManager.rootTouch(host.context, path, -1L)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.executeFs(host, "touch " + ShellQuote.escapeShellArg(path), 30);
        if (!result.isSuccess()) throw new IOException("touch failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    public static void ln(RootManager host, String target, String link) throws IOException {
        if (NativeRootManager.rootSymlink(host.context, target, link, true)) {
            RootListCacheOps.invalidateListCache(host);
            return;
        }
        ShellResult result = RootExecOps.executeFs(host, "ln -sf " + ShellQuote.escapeShellArg(target) + " " + ShellQuote.escapeShellArg(link), 30);
        if (!result.isSuccess()) throw new IOException("ln failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }

    public static String readFile(RootManager host, String path) throws IOException {
        ShellResult result = RootExecOps.execute(host, "cat " + ShellQuote.escapeShellArg(path));
        if (!result.isSuccess()) throw new IOException("read failed: " + result.error());
        return result.output();
    }

    public static void writeFile(RootManager host, String path, String content) throws IOException {
        if (!RootAccessOps.isRootUsable(host)) {
            throw new IOException("Root mode is disabled");
        }
        synchronized (host.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{RootAccessOps.suBinary(host)});
                DataOutputStream stdin = new DataOutputStream(process.getOutputStream());
                String delimiter = "ENDOFFILE_" + UUID.randomUUID().toString().replace("-", "");
                if (content == null) content = "";
                // UTF-8 bytes, not writeBytes: the path may contain non-ASCII
                // characters that writeBytes would truncate (see executeWithInput).
                stdin.write(("cat > " + ShellQuote.escapeShellArg(path) + " << '" + delimiter + "'\n")
                        .getBytes(StandardCharsets.UTF_8));
                stdin.write(content.getBytes(StandardCharsets.UTF_8));
                stdin.writeBytes("\n" + delimiter + "\n");
                stdin.writeBytes("exit\n");
                stdin.flush();

                boolean finished = process.waitFor(30, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new IOException("write timed out");
                }
                if (process.exitValue() != 0) {
                    BufferedReader stderr = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                    StringBuilder err = new StringBuilder();
                    String line;
                    while ((line = stderr.readLine()) != null) {
                        if (err.length() > 0) err.append("\n");
                        err.append(line);
                    }
                    throw new IOException("write failed: " + err);
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("write failed: " + e.getMessage());
            }
        }
    }

    public static void appendFile(RootManager host, String path, String content) throws IOException {
        if (!RootAccessOps.isRootUsable(host)) {
            throw new IOException("Root mode is disabled");
        }
        synchronized (host.lock) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{RootAccessOps.suBinary(host)});
                DataOutputStream stdin = new DataOutputStream(process.getOutputStream());
                String delimiter = "ENDOFFILE_" + UUID.randomUUID().toString().replace("-", "");
                if (content == null) content = "";
                // UTF-8 bytes, not writeBytes: the path may contain non-ASCII
                // characters that writeBytes would truncate (see executeWithInput).
                stdin.write(("cat >> " + ShellQuote.escapeShellArg(path) + " << '" + delimiter + "'\n")
                        .getBytes(StandardCharsets.UTF_8));
                stdin.write(content.getBytes(StandardCharsets.UTF_8));
                stdin.writeBytes("\n" + delimiter + "\n");
                stdin.writeBytes("exit\n");
                stdin.flush();

                boolean finished = process.waitFor(30, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    throw new IOException("append timed out");
                }
                if (process.exitValue() != 0) {
                    BufferedReader stderr = new BufferedReader(new InputStreamReader(process.getErrorStream()));
                    StringBuilder err = new StringBuilder();
                    String line;
                    while ((line = stderr.readLine()) != null) {
                        if (err.length() > 0) err.append("\n");
                        err.append(line);
                    }
                    throw new IOException("append failed: " + err);
                }
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("append failed: " + e.getMessage());
            }
        }
    }

    public static void copyToRoot(RootManager host, File localSource, String rootPath) throws IOException {
        ShellResult result = RootExecOps.executeFs(host, "cp " + ShellQuote.escapeShellArg(localSource.getAbsolutePath()) + " " + ShellQuote.escapeShellArg(rootPath), 60);
        if (!result.isSuccess()) throw new IOException("copy to root failed: " + result.error());
        RootListCacheOps.invalidateListCache(host);
    }
}
