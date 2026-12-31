package io.github.abdurazaaqmohammed.feature.httpserv;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import io.github.abdurazaaqmohammed.domain.network.FileHttpServerRules;
import io.github.abdurazaaqmohammed.domain.network.http.HttpContentTypes;
import io.github.abdurazaaqmohammed.domain.network.http.HttpListingPage;
import io.github.abdurazaaqmohammed.domain.network.http.HttpPages;
import io.github.abdurazaaqmohammed.domain.network.http.HttpPathGuard;
import io.github.abdurazaaqmohammed.domain.network.http.HttpQueryRules;
import io.github.abdurazaaqmohammed.domain.network.http.HttpRangeRules;
import io.github.abdurazaaqmohammed.domain.network.http.HttpRequestParser;
import io.github.abdurazaaqmohammed.domain.network.http.HttpResponseHeaders;
import io.github.abdurazaaqmohammed.domain.network.http.HttpServerConfig;
import io.github.abdurazaaqmohammed.domain.network.http.HttpStreamUtils;
/**
 * Dependency-free HTTP file server rooted at a single folder, read-only by default.
 *
 * <p>Requests are handled on a small bounded worker pool, one connection per
 * request (HTTP/1.1 with {@code Connection: close}). Writes require an explicit
 * writable configuration. Every request must carry the configured numeric
 * PIN, either as the {@code pin} query parameter or through the login form at
 * {@code /}. Paths are resolved canonically and must stay inside the configured
 * root, so {@code ..} segments and symlinks cannot escape it.</p>
 */
public final class FileHttpServer implements Closeable {
    /** A listing longer than this is truncated with a note. */
    static final int MAX_LISTING_ENTRIES = 2000;
    private static final int SOCKET_TIMEOUT_MS = 15_000;
    private static final int COPY_BUFFER_BYTES = 64 * 1024;
    static final int WORKER_THREADS = 6;
    static final int QUEUED_CONNECTIONS = 6;
    static final int MAX_CONNECTIONS = WORKER_THREADS + QUEUED_CONNECTIONS;
    /** Largest single PUT body; the browser UI is not expected to exceed this. */
    static final long MAX_WRITE_BYTES = 2L * 1024 * 1024 * 1024;
    /** Keep this much headroom on the volume after an upload. */
    static final long FREE_SPACE_MARGIN = 64L * 1024 * 1024;
    /** Methods accepted by the dispatcher; anything else gets a 405. */
    private static final Map<String, Boolean> ALLOWED_METHODS = Map.of(
            "GET", Boolean.TRUE,
            "HEAD", Boolean.TRUE,
            "PUT", Boolean.TRUE,
            "DELETE", Boolean.TRUE,
            "MKCOL", Boolean.TRUE);
    private static final String READ_ONLY_ALLOW = "GET, HEAD";
    private static final String WRITABLE_ALLOW = "GET, HEAD, PUT, DELETE, MKCOL";
    private static final String DOWNLOAD_POLICY = "sandbox; default-src 'none'; "
            + "base-uri 'none'; form-action 'none'; frame-ancestors 'none'";

    private static final String CONTENT_TYPE_HTML = "text/html; charset=utf-8";
    private static final String CONTENT_TYPE_TEXT = "text/plain; charset=utf-8";

    private final int requestedPort;
    private final String pin;
    private final File root;
    private final boolean writable;
    private final ThreadPoolExecutor workers;
    // shortcut: this server needs a bounded worker pool with rejection and
    // awaitTermination; AppExecutors pools are shared and unbounded. Upgrade
    // when AppExecutors offers a bounded server pool.
    // Guarded by this, together with admission, Stop and every filesystem commit.
    private final Set<Socket> connections = new HashSet<>();
    private final Set<File> stagedUploads = new HashSet<>();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private boolean closed;
    private volatile ServerSocket serverSocket;
    private volatile Thread acceptor;

    public FileHttpServer(int port, String pin, File root) {
        this(port, pin, root, false);
    }

    public FileHttpServer(int port, String pin, File root, boolean writable) {
        HttpServerConfig.requireValidPort(port);
        if (!HttpServerConfig.isValidPin(pin)) {
            throw new IllegalArgumentException("Use a PIN of 4 to 12 digits");
        }
        if (!HttpServerConfig.isValidRoot(root)) {
            throw new IllegalArgumentException("Choose an existing readable folder");
        }
        if (writable && !root.canWrite()) {
            throw new IllegalArgumentException("Choose a writable folder to allow changes");
        }
        try {
            this.root = root.getCanonicalFile();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not resolve the shared folder", e);
        }
        this.requestedPort = port;
        this.pin = pin;
        this.writable = writable;
        this.workers = new ThreadPoolExecutor(WORKER_THREADS, WORKER_THREADS,
                0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(QUEUED_CONNECTIONS), runnable -> {
            Thread thread = new Thread(runnable, "HttpFileServer-Worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Starts the listener. Port {@code 0} asks the OS for an ephemeral port. */
    public synchronized void start() throws IOException {
        if (closed) throw new IllegalStateException("Server is closed; create a new instance");
        if (running.get()) throw new IllegalStateException("Server is already running");
        ServerSocket socket = new ServerSocket();
        try {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(requestedPort), MAX_CONNECTIONS);
        } catch (IOException e) {
            socket.close();
            throw e;
        }
        serverSocket = socket;
        running.set(true);
        Thread thread = new Thread(() -> acceptLoop(socket), "HttpFileServer-Acceptor");
        thread.setDaemon(true);
        acceptor = thread;
        thread.start();
    }

    @Override
    public synchronized void close() {
        closed = true;
        running.set(false);
        ServerSocket socket = serverSocket;
        serverSocket = null;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
        for (Socket connection : connections) closeQuietly(connection);
        connections.clear();
        workers.shutdownNow();
    }

    public boolean isRunning() {
        return running.get();
    }

    /** Bound port; useful when the constructor was given port {@code 0}. */
    public int getPort() {
        ServerSocket socket = serverSocket;
        return socket == null ? requestedPort : socket.getLocalPort();
    }

    public File getRoot() {
        return root;
    }

    public boolean isWritable() {
        return writable;
    }

    synchronized int connectionCount() {
        return connections.size();
    }

    boolean awaitTermination(long timeoutMillis) throws InterruptedException {
        long started = System.nanoTime();
        if (!workers.awaitTermination(timeoutMillis, TimeUnit.MILLISECONDS)) return false;
        Thread listener = acceptor;
        if (listener == null) return true;
        long remaining = TimeUnit.MILLISECONDS.toNanos(timeoutMillis) - (System.nanoTime() - started);
        if (remaining > 0) listener.join(Math.max(1, TimeUnit.NANOSECONDS.toMillis(remaining)));
        return !listener.isAlive();
    }

    private String allowHeader() {
        return writable ? WRITABLE_ALLOW : READ_ONLY_ALLOW;
    }

    private void acceptLoop(ServerSocket listener) {
        while (running.get()) {
            try {
                Socket socket = listener.accept();
                synchronized (this) {
                    if (!running.get() || connections.size() >= MAX_CONNECTIONS) {
                        closeQuietly(socket);
                        continue;
                    }
                    try {
                        socket.setSoTimeout(SOCKET_TIMEOUT_MS);
                        socket.setTcpNoDelay(true);
                        connections.add(socket);
                        workers.execute(() -> serve(socket));
                    } catch (IOException | RejectedExecutionException e) {
                        connections.remove(socket);
                        closeQuietly(socket);
                    }
                }
            } catch (SocketException e) {
                break;
            } catch (IOException e) {
                if (!running.get()) break;
                try {
                    Thread.sleep(50);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    private void serve(Socket socket) {
        try (Socket connection = socket) {
            if (!running.get()) return;
            HttpRequestParser.Request request;
            try {
                request = HttpRequestParser.readRequest(connection.getInputStream());
            } catch (HttpRequestParser.RequestException e) {
                writeText(connection, null, e.status, e.getMessage());
                return;
            }
            if (request == null) {
                writeText(connection, null, 400, "Bad request");
                return;
            }
            if (!ALLOWED_METHODS.containsKey(request.method)) {
                writeText(connection, request, 405, "Method not allowed",
                        "Allow", allowHeader());
                return;
            }
            try {
                handle(connection, request);
            } catch (SecurityException e) {
                writeText(connection, request, 404, "Not found");
            } catch (IllegalArgumentException e) {
                writeText(connection, request, 400, "Bad request");
            } catch (IOException e) {
                // The peer disconnected or the file vanished mid-transfer.
            }
        } catch (IOException ignored) {
            // Connection setup or teardown failed; nothing useful to send.
        } catch (Throwable error) {
            try {
                writeText(socket, null, 500, "Internal error");
            } catch (Exception ignored) {
            }
        } finally {
            synchronized (this) {
                connections.remove(socket);
            }
        }
    }

    private void handle(Socket socket, HttpRequestParser.Request request) throws IOException {
        String route = request.path;
        Map<String, String> query = HttpQueryRules.parseQuery(request.query);

        if (!HttpServerConfig.pinMatches(pin, query.get("pin"))) {
            if ("/".equals(route) && query.get("pin") == null) {
                writeText(socket, request, 401, HttpPages.loginPage());
            } else {
                writeText(socket, request, 401, "Unauthorized. Open / and enter the PIN.");
            }
            return;
        }

        if (!writable && !"GET".equals(request.method) && !"HEAD".equals(request.method)) {
            writeText(socket, request, 403, "Read-only access. Changes are disabled.",
                    "Allow", READ_ONLY_ALLOW);
            return;
        }

        if ("PUT".equals(request.method)) {
            servePut(socket, request, query.get("p"));
            return;
        }
        if ("DELETE".equals(request.method)) {
            serveDelete(socket, request, query.get("p"));
            return;
        }
        if ("MKCOL".equals(request.method)) {
            serveMkcol(socket, request, query.get("p"));
            return;
        }
        if ("/".equals(route) || "/b".equals(route)) {
            serveListing(socket, request, query.get("p"));
        } else if ("/f".equals(route)) {
            serveDownload(socket, request, query.get("p"));
        } else {
            writeText(socket, request, 404, "Not found");
        }
    }

    /**
     * PUT /f?p=path writes the request body to the file, replacing it when
     * present. The body is streamed to a sibling temp file and moved into
     * place only after the byte count matches the declared length.
     */
    private void servePut(Socket socket, HttpRequestParser.Request request, String relative)
            throws IOException {
        if (!"/f".equals(request.path)) {
            writeText(socket, request, 405, "PUT targets /f?p=path only",
                    "Allow", allowHeader());
            return;
        }
        if (request.headers.containsKey("transfer-encoding")) {
            writeText(socket, request, 411, "Send Content-Length with the body");
            return;
        }
        String lengthHeader = request.headers.get("content-length");
        long length;
        try {
            length = Long.parseLong(lengthHeader == null ? "" : lengthHeader);
        } catch (NumberFormatException e) {
            writeText(socket, request, 411, "Send Content-Length with the body");
            return;
        }
        if (length < 0) {
            writeText(socket, request, 400, "Bad Content-Length");
            return;
        }
        if (length > MAX_WRITE_BYTES) {
            writeText(socket, request, 413,
                    "Body larger than " + FileHttpServerRules.defaultInstance.formatSize(MAX_WRITE_BYTES));
            return;
        }
        File target = resolve(relative);
        if (target.equals(root)) {
            writeText(socket, request, 400, "Cannot replace the shared root");
            return;
        }
        File parent = target.getParentFile();
        if (parent == null || !parent.isDirectory()) {
            writeText(socket, request, 409, "Parent folder does not exist");
            return;
        }
        if (target.isDirectory()) {
            writeText(socket, request, 409, "A folder exists at this path");
            return;
        }
        if (parent.getUsableSpace() < length + FREE_SPACE_MARGIN) {
            writeText(socket, request, 507, "Not enough free space");
            return;
        }
        File temp;
        synchronized (this) {
            requireWritableRunning();
            temp = File.createTempFile(".upload-", ".tmp", parent);
            stagedUploads.add(temp); // The parent is already canonical and absolute.
        }
        boolean moved = false;
        boolean existed;
        try {
            try (OutputStream out = new java.io.BufferedOutputStream(
                    new FileOutputStream(temp), COPY_BUFFER_BYTES)) {
                HttpStreamUtils.copyRequired(socket.getInputStream(), out, length);
            } catch (EOFException e) {
                writeText(socket, request, 400, "Body shorter than Content-Length");
                return;
            }
            if (temp.length() != length) {
                writeText(socket, request, 400, "Body shorter than Content-Length");
                return;
            }
            synchronized (this) {
                requireWritableRunning();
                // Recheck containment and conflicts after streaming, before replacing any bytes.
                if (!target.equals(resolve(relative)) || target.isDirectory()) {
                    throw new IOException("Upload target changed");
                }
                existed = target.isFile();
                // No delete/copy fallback: an unsupported atomic replacement must preserve the old file.
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                moved = true;
            }
        } finally {
            if (!moved) temp.delete();
            synchronized (this) {
                stagedUploads.remove(temp);
            }
        }
        writeHead(socket, existed ? 204 : 201, CONTENT_TYPE_TEXT, 0, false);
        socket.getOutputStream().flush();
    }

    /** DELETE removes a file or an empty directory; the root is refused. */
    private void serveDelete(Socket socket, HttpRequestParser.Request request, String relative)
            throws IOException {
        if (!"/f".equals(request.path) && !"/b".equals(request.path)) {
            writeText(socket, request, 404, "Not found");
            return;
        }
        int status;
        synchronized (this) {
            requireWritableRunning();
            File target = resolve(relative);
            if (target.equals(root)) {
                status = 400;
            } else if (target.isDirectory()) {
                String[] children = target.list();
                status = children != null && children.length > 0 ? 409
                        : target.delete() ? 204 : 409;
            } else if (target.isFile()) {
                status = target.delete() ? 204 : 409;
            } else {
                status = 404;
            }
        }
        if (status != 204) {
            writeText(socket, request, status, switch (status) {
                case 400 -> "Cannot delete the shared root";
                case 409 -> "Could not delete file or empty folder";
                default -> "Not found";
            });
            return;
        }
        writeHead(socket, 204, CONTENT_TYPE_TEXT, 0, false);
        socket.getOutputStream().flush();
    }

    /** MKCOL creates one directory; the parent must already exist. */
    private void serveMkcol(Socket socket, HttpRequestParser.Request request, String relative)
            throws IOException {
        if (!"/b".equals(request.path)) {
            writeText(socket, request, 405, "MKCOL targets /b?p=path only",
                    "Allow", allowHeader());
            return;
        }
        int status;
        synchronized (this) {
            requireWritableRunning();
            File target = resolve(relative);
            File parent = target.getParentFile();
            if (target.equals(root) || target.exists()) {
                status = 405;
            } else if (parent == null || !parent.isDirectory()) {
                status = 409;
            } else {
                status = target.mkdir() ? 201 : 409;
            }
        }
        if (status != 201) {
            writeText(socket, request, status,
                    status == 405 ? "Path already exists" : "Could not create folder");
            return;
        }
        writeHead(socket, 201, CONTENT_TYPE_TEXT, 0, false);
        socket.getOutputStream().flush();
    }

    private void requireWritableRunning() throws IOException {
        if (!running.get() || !writable) throw new IOException("Server is stopped or read-only");
    }

    private void serveListing(Socket socket, HttpRequestParser.Request request, String relative) throws IOException {
        File target = resolve(relative);
        if (!target.isDirectory()) {
            writeText(socket, request, 404, "Not found");
            return;
        }
        Set<File> stagedSnapshot;
        synchronized (this) {
            stagedSnapshot = new HashSet<>(stagedUploads);
        }
        byte[] body = HttpListingPage.render(target, stagedSnapshot,
                HttpPathGuard.displayPath(relative), pin, writable, MAX_LISTING_ENTRIES)
                .getBytes(StandardCharsets.UTF_8);
        writeBytes(socket, request, 200, CONTENT_TYPE_HTML, body, true, (String[]) null);
    }

    private void serveDownload(Socket socket, HttpRequestParser.Request request, String relative) throws IOException {
        File target = resolve(relative);
        if (!target.isFile()) {
            writeText(socket, request, 404, "Not found");
            return;
        }
        FileInputStream input;
        try {
            input = new FileInputStream(target);
        } catch (IOException e) {
            writeText(socket, request, 404, "Not found");
            return;
        }
        try (InputStream file = new BufferedInputStream(input, COPY_BUFFER_BYTES)) {
            long size = target.length();
            long start = 0;
            long end = size - 1;
            boolean partial = false;
            String range = request.headers.get("range");
            if (range != null && !range.isEmpty()) {
                long[] slice = HttpRangeRules.parseRange(range, size);
                if (slice == null) {
                    String contentRange = "bytes */" + size;
                    writeText(socket, request, 416, "Requested range not satisfiable",
                            "Content-Range", contentRange);
                    return;
                }
                start = slice[0];
                end = slice[1];
                partial = true;
            }
            long length = size == 0 ? 0 : end - start + 1;
            String contentRange = partial ? "bytes " + start + "-" + end + "/" + size : null;
            List<String> headers = new ArrayList<>(Arrays.asList(
                    "Content-Disposition", "attachment; filename=\"download\"; filename*=UTF-8''"
                            + HttpListingPage.encodeQuery(target.getName()).replace("+", "%20"),
                    "Content-Security-Policy", DOWNLOAD_POLICY));
            if (contentRange != null) {
                headers.add("Content-Range");
                headers.add(contentRange);
            }
            writeHead(socket, partial ? 206 : 200, HttpContentTypes.contentType(target.getName()), length,
                    true, headers.toArray(new String[0]));
            if (!"HEAD".equals(request.method) && length > 0) {
                HttpStreamUtils.skipFully(file, start);
                HttpStreamUtils.copyLimited(file, socket.getOutputStream(), length);
            }
            socket.getOutputStream().flush();
        }
    }

    /** Resolves a browser-supplied path and rejects anything outside the root. */
    File resolve(String relative) throws IOException {
        File canonical = HttpPathGuard.canonicalInsideRoot(root, relative);
        synchronized (this) {
            if (stagedUploads.contains(canonical)) throw new SecurityException("Upload in progress");
        }
        return canonical;
    }

    private void writeText(Socket socket, HttpRequestParser.Request request, int status, String message,
                           String... extraHeaders) throws IOException {
        byte[] body = message.getBytes(StandardCharsets.UTF_8);
        boolean html = message.startsWith("<!doctype html>");
        writeBytes(socket, request, status, html ? CONTENT_TYPE_HTML : CONTENT_TYPE_TEXT,
                body, false, extraHeaders.length == 0 ? null : extraHeaders);
    }

    private void writeBytes(Socket socket, HttpRequestParser.Request request, int status, String contentType,
                            byte[] body, boolean ranges, String... extraHeaders) throws IOException {
        writeHead(socket, status, contentType, body.length, ranges, extraHeaders);
        if (request == null || !"HEAD".equals(request.method)) {
            OutputStream out = socket.getOutputStream();
            out.write(body);
            out.flush();
        }
    }

    private void writeHead(Socket socket, int status, String contentType,
                           long length, boolean ranges, String... extraHeaders) throws IOException {
        String head = HttpResponseHeaders.render(status, contentType, length, ranges, extraHeaders);
        OutputStream out = socket.getOutputStream();
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

}
