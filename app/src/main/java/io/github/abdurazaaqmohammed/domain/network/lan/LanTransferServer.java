package io.github.abdurazaaqmohammed.domain.network.lan;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Plain-HTTP peer receiver for quick LAN transfers. Runs while its screen is
 * open, advertises itself through NSD, and accepts uploads only from callers
 * that present the session PIN.
 *
 * <p>The server never exposes arbitrary paths: downloads are limited to files
 * the user explicitly put on the share list, keyed by unguessable tokens.
 * Uploaded names are stripped of path components and published without
 * replacing existing paths. See {@link LanTransferFiles} for filesystems that
 * do not support atomic hard-link publication.</p>
 */
public final class LanTransferServer implements AutoCloseable {

    static final int WORKER_COUNT = 4;
    static final int MAX_QUEUED_CONNECTIONS = 4;
    private static final int READ_TIMEOUT_MILLIS = 30_000;

    public interface Listener {
        void onUploadSaved(File file);
    }

    public record Share(String token, File file) {
    }

    private final File incomingDir;
    private final String deviceName;
    private final String pin;
    private final int requestedPort;
    private final LanTransferFiles.Linker linker;
    private final List<Share> shares = new CopyOnWriteArrayList<>();
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile boolean stopRequested;
    private boolean closed;

    private volatile ServerSocket serverSocket;
    private volatile ThreadPoolExecutor workers;
    private volatile Thread acceptThread;
    private volatile Listener listener;

    public LanTransferServer(File incomingDir, String deviceName, String pin, int port) {
        this(incomingDir, deviceName, pin, port, Files::createLink);
    }

    LanTransferServer(File incomingDir, String deviceName, String pin, int port,
                      LanTransferFiles.Linker linker) {
        if (incomingDir == null) throw new IllegalArgumentException("incomingDir");
        if (pin == null || pin.length() < 4) {
            throw new IllegalArgumentException("PIN must have at least 4 characters");
        }
        this.incomingDir = incomingDir;
        this.deviceName = deviceName == null ? "MP Manager" : deviceName;
        this.pin = pin;
        this.requestedPort = port;
        this.linker = linker;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Binds the socket and starts accepting. Call from a worker thread. */
    public synchronized void start() throws IOException {
        if (closed || stopRequested) throw new IOException("Receiver is closed");
        if (running.get()) return;
        if (!incomingDir.isDirectory() && !incomingDir.mkdirs() && !incomingDir.isDirectory()) {
            throw new IOException("Cannot create " + incomingDir);
        }
        ServerSocket socket = new ServerSocket();
        try {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(requestedPort), 16);
            socket.setSoTimeout(500);
        } catch (IOException | RuntimeException e) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
            throw e;
        }
        serverSocket = socket;
        // shortcut: this server needs a bounded worker pool with an abort
        // policy; AppExecutors pools are shared and unbounded. Upgrade when
        // AppExecutors offers a bounded server pool.
        workers = new ThreadPoolExecutor(WORKER_COUNT, WORKER_COUNT, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(MAX_QUEUED_CONNECTIONS), runnable -> {
                    Thread thread = new Thread(runnable, "mp-lan-io");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        running.set(true);
        if (stopRequested) {
            close();
            throw new IOException("Receiver stopped during startup");
        }
        // shortcut: one acceptor thread blocked in accept() for the
        // listener lifetime; a server acceptor cannot share a pool.
        acceptThread = new Thread(this::acceptLoop, "mp-lan-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Actual bound port, or -1 before start. */
    public int port() {
        ServerSocket socket = serverSocket;
        return socket == null ? -1 : socket.getLocalPort();
    }

    public String pin() {
        return pin;
    }

    public String deviceName() {
        return deviceName;
    }

    public Share share(File file) {
        if (file == null || !file.isFile()) {
            throw new IllegalArgumentException("Only existing files can be shared");
        }
        for (Share share : shares) {
            if (share.file().getAbsolutePath().equals(file.getAbsolutePath())) return share;
        }
        Share share = new Share(
                UUID.randomUUID().toString().replace("-", ""), file);
        shares.add(share);
        return share;
    }

    public void unshare(String token) {
        if (token == null) return;
        shares.removeIf(share -> share.token().equals(token));
    }

    public List<Share> shares() {
        return List.copyOf(shares);
    }

    /** Nonblocking cancellation signal. Only close() guarantees publication has finished. */
    public void requestStop() {
        stopRequested = true;
        listener = null;
        running.set(false);
    }

    /** Cancels pending transfers and waits for any publication already in progress. */
    @Override
    public synchronized void close() {
        closed = true;
        requestStop();
        ServerSocket socket = serverSocket;
        serverSocket = null;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
        // Remove queued requests before closing active sockets can free their workers.
        ThreadPoolExecutor pool = workers;
        workers = null;
        if (pool != null) pool.shutdownNow();
        // Every admitted socket is tracked, including tasks removed by shutdownNow().
        for (Socket client : clients) {
            try {
                client.close();
            } catch (IOException ignored) {
            }
        }
        clients.clear();
        Thread thread = acceptThread;
        acceptThread = null;
        if (thread != null) thread.interrupt();
    }

    // ------------------------------------------------------------------
    // transport

    private void acceptLoop() {
        while (running.get()) {
            try {
                ServerSocket accepting = serverSocket;
                if (accepting == null) return;
                Socket client = accepting.accept();
                long acceptedAt = System.nanoTime();
                synchronized (this) {
                    ThreadPoolExecutor pool = workers;
                    if (!running.get() || pool == null) {
                        client.close();
                        return;
                    }
                    clients.add(client);
                    try {
                        pool.execute(() -> handle(client, acceptedAt));
                    } catch (RejectedExecutionException fullOrStopped) {
                        // Never block the acceptor or run a stalled request on it.
                        clients.remove(client);
                        client.close();
                    }
                }
            } catch (SocketTimeoutException ignored) {
                // Re-check running and keep listening.
            } catch (IOException e) {
                if (!running.get()) return;
            }
        }
    }

    private void handle(Socket client, long acceptedAt) {
        try (Socket socket = client) {
            if (!running.get()) return;
            long remaining = READ_TIMEOUT_MILLIS
                    - TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - acceptedAt);
            if (remaining <= 0) return;
            // Time spent queued consumes the initial read timeout rather than granting
            // a fresh timeout to a connection which already waited behind stalled peers.
            socket.setSoTimeout((int) remaining);
            InputStream in = new BufferedInputStream(socket.getInputStream());
            OutputStream out = new BufferedOutputStream(socket.getOutputStream());
            String requestLine = readLine(in, LanTransferProtocol.MAX_HEADER_BYTES);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 3) {
                writeJson(out, 400, error("Bad request"));
                return;
            }
            String method = parts[0];
            String target = parts[1];
            Map<String, String> headers = readHeaders(in);
            URI uri;
            try {
                uri = new URI(target);
            } catch (URISyntaxException e) {
                writeJson(out, 400, error("Bad target"));
                return;
            }
            String path = uri.getPath() == null ? "" : uri.getPath();
            if ("GET".equals(method) && path.equals(LanTransferProtocol.API_PREFIX + "/info")) {
                writeJson(out, 200, infoJson());
                return;
            }
            if (!pinMatches(headers)) {
                writeJson(out, 401, error("PIN required"));
                return;
            }
            if ("GET".equals(method) && path.equals(LanTransferProtocol.API_PREFIX + "/shares")) {
                writeJson(out, 200, sharesJson().toString());
                return;
            }
            String filePrefix = LanTransferProtocol.API_PREFIX + "/file/";
            if ("GET".equals(method) && path.startsWith(filePrefix)) {
                download(out, path.substring(filePrefix.length()));
                return;
            }
            if ("POST".equals(method) && path.equals(LanTransferProtocol.API_PREFIX + "/upload")) {
                upload(in, out, headers, queryParam(uri.getRawQuery(), "name"));
                return;
            }
            writeJson(out, 404, error("Not found"));
        } catch (IOException ignored) {
            // Peer vanished mid-request; nothing to report to the user.
        } finally {
            clients.remove(client);
        }
    }

    private Map<String, String> readHeaders(InputStream in) throws IOException {
        Map<String, String> headers = new HashMap<>();
        int consumed = 0;
        while (consumed < LanTransferProtocol.MAX_HEADER_BYTES) {
            String line = readLine(in, LanTransferProtocol.MAX_HEADER_BYTES - consumed);
            if (line == null || line.isEmpty()) break;
            consumed += line.length() + 2;
            int colon = line.indexOf(':');
            if (colon > 0) {
                headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT),
                        line.substring(colon + 1).trim());
            }
        }
        return headers;
    }

    private boolean pinMatches(Map<String, String> headers) {
        String provided = headers.get(LanTransferProtocol.PIN_HEADER.toLowerCase(Locale.ROOT));
        if (provided == null) return false;
        return MessageDigest.isEqual(
                pin.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }

    private JsonObject infoJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", deviceName);
        json.addProperty("version", LanTransferProtocol.VERSION);
        json.addProperty("pinRequired", true);
        return json;
    }

    private JsonArray sharesJson() {
        JsonArray array = new JsonArray();
        for (Share share : shares) {
            File file = share.file();
            if (!file.isFile()) continue;
            JsonObject json = new JsonObject();
            json.addProperty("token", share.token());
            json.addProperty("name", file.getName());
            json.addProperty("size", file.length());
            array.add(json);
        }
        return array;
    }

    private void download(OutputStream out, String token) throws IOException {
        Share share = null;
        for (Share candidate : shares) {
            if (candidate.token().equals(token)) {
                share = candidate;
                break;
            }
        }
        if (share == null || !share.file().isFile()) {
            writeJson(out, 404, error("Share not found"));
            return;
        }
        File file = share.file();
        writeHeaders(out, 200, "application/octet-stream", file.length());
        out.write(("Content-Disposition: attachment; filename=\""
                + file.getName().replace("\"", "") + "\"\r\n").getBytes(StandardCharsets.UTF_8));
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) out.write(buffer, 0, read);
        }
        out.flush();
    }

    private void upload(InputStream in, OutputStream out, Map<String, String> headers,
                        String rawName) throws IOException {
        long length;
        try {
            length = Long.parseLong(headers.getOrDefault("content-length", "-1"));
        } catch (NumberFormatException e) {
            length = -1;
        }
        if (length < 0) {
            writeJson(out, 411, error("Content-Length required"));
            return;
        }
        if (length > LanTransferProtocol.MAX_UPLOAD_BYTES) {
            writeJson(out, 413, error("File too large"));
            return;
        }
        String name = safeName(rawName);
        File target;
        try (LanTransferFiles staged = new LanTransferFiles(incomingDir, linker)) {
            long remaining = length;
            try (OutputStream fileOut = staged.output()) {
                byte[] buffer = new byte[64 * 1024];
                while (remaining > 0) {
                    int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read < 0) throw new IOException("Truncated upload");
                    fileOut.write(buffer, 0, read);
                    remaining -= read;
                }
            }
            synchronized (this) {
                // Stop must also wait for the exclusive-copy fallback to finish. Body
                // reads and response writes stay outside this monitor for cancellation.
                if (!running.get()) throw new IOException("Receiver stopped");
                target = staged.commit(new File(incomingDir, name));
            }
        }
        JsonObject json = new JsonObject();
        json.addProperty("name", target.getName());
        json.addProperty("bytes", length);
        writeJson(out, 200, json);
        Listener current = listener;
        if (current != null) current.onUploadSaved(target);
    }

    /** Keeps only the final path component and strips control characters. */
    public static String safeName(String rawName) {
        String name = rawName == null ? "" : rawName;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) name = name.substring(slash + 1);
        name = name.replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty() || ".".equals(name) || "..".equals(name)) return "received.bin";
        if (name.length() > 128) {
            int dot = name.lastIndexOf('.');
            String extension = dot > 0 && name.length() - dot <= 16
                    ? name.substring(dot) : "";
            name = name.substring(0, 128 - extension.length()) + extension;
        }
        return name;
    }

    private static String queryParam(String rawQuery, String key) {
        if (rawQuery == null) return null;
        for (String pair : rawQuery.split("&")) {
            int equals = pair.indexOf('=');
            String name = equals >= 0 ? pair.substring(0, equals) : pair;
            if (!key.equals(name)) continue;
            if (equals < 0) return "";
            try {
                return URLDecoder.decode(pair.substring(equals + 1), "UTF-8");
            } catch (Exception e) {
                return pair.substring(equals + 1);
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // HTTP helpers

    private static String readLine(InputStream in, int maxBytes) throws IOException {
        StringBuilder line = new StringBuilder();
        int read;
        int count = 0;
        while ((read = in.read()) >= 0) {
            if (read == '\n') break;
            if (read == '\r') continue;
            if (++count > maxBytes) throw new IOException("Header line too long");
            line.append((char) read);
        }
        if (read < 0 && line.length() == 0) return null;
        return line.toString();
    }

    private static void writeJson(OutputStream out, int status, JsonObject json)
            throws IOException {
        writeJson(out, status, json.toString());
    }

    private static void writeJson(OutputStream out, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        writeHeaders(out, status, "application/json; charset=utf-8", body.length);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        out.write(body);
        out.flush();
    }

    private static void writeHeaders(OutputStream out, int status, String contentType,
                                     long contentLength) throws IOException {
        String reason = switch (status) {
            case 200 -> "OK";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 404 -> "Not Found";
            case 411 -> "Length Required";
            case 413 -> "Payload Too Large";
            default -> "Internal Server Error";
        };
        String head = "HTTP/1.1 " + status + " " + reason + "\r\n"
                + "Content-Type: " + contentType + "\r\n"
                + "Content-Length: " + contentLength + "\r\n"
                + "Connection: close\r\n";
        out.write(head.getBytes(StandardCharsets.UTF_8));
    }

    private static JsonObject error(String message) {
        JsonObject json = new JsonObject();
        json.addProperty("error", message);
        return json;
    }
}
