package io.github.abdurazaaqmohammed.feature.httpserv;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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
    /** Request line ceiling; ordinary browsers stay far below this. */
    public static final int MAX_REQUEST_LINE_BYTES = 8 * 1024;
    /** Combined header ceiling, including the request line. */
    public static final int MAX_HEADER_BYTES = 32 * 1024;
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
        if (port < 0 || port > 65535) {
            throw new IllegalArgumentException("Choose a port from 1024 to 65535");
        }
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
            Request request;
            try {
                request = readRequest(connection.getInputStream());
            } catch (RequestException e) {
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

    private void handle(Socket socket, Request request) throws IOException {
        String route = request.path;
        Map<String, String> query = parseQuery(request.query);

        if (!pinMatches(query.get("pin"))) {
            if ("/".equals(route) && query.get("pin") == null) {
                writeText(socket, request, 401, loginPage());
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
    private void servePut(Socket socket, Request request, String relative)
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
                    "Body larger than " + formatSize(MAX_WRITE_BYTES));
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
                copyRequired(request.bodyStream(socket), out, length);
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
    private void serveDelete(Socket socket, Request request, String relative)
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
    private void serveMkcol(Socket socket, Request request, String relative)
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

    private void serveListing(Socket socket, Request request, String relative) throws IOException {
        File target = resolve(relative);
        if (!target.isDirectory()) {
            writeText(socket, request, 404, "Not found");
            return;
        }
        byte[] body = listingPage(displayPath(relative), target).getBytes(StandardCharsets.UTF_8);
        writeBytes(socket, request, 200, CONTENT_TYPE_HTML, body, true, (String[]) null);
    }

    private void serveDownload(Socket socket, Request request, String relative) throws IOException {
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
                long[] slice = parseRange(range, size);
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
                            + encodeQuery(target.getName()).replace("+", "%20"),
                    "Content-Security-Policy", DOWNLOAD_POLICY));
            if (contentRange != null) {
                headers.add("Content-Range");
                headers.add(contentRange);
            }
            writeHead(socket, partial ? 206 : 200, contentType(target.getName()), length,
                    true, headers.toArray(new String[0]));
            if (!"HEAD".equals(request.method) && length > 0) {
                skipFully(file, start);
                copyLimited(file, socket.getOutputStream(), length);
            }
            socket.getOutputStream().flush();
        }
    }

    /** Resolves a browser-supplied path and rejects anything outside the root. */
    File resolve(String relative) throws IOException {
        String path = relative == null ? "" : relative;
        if (path.indexOf('\0') >= 0) throw new SecurityException("Invalid path");
        while (path.startsWith("/")) path = path.substring(1);
        File candidate = path.isEmpty() ? root : new File(root, path);
        File canonical = candidate.getCanonicalFile();
        String base = root.getPath();
        String resolved = canonical.getPath();
        if (!resolved.equals(base) && !resolved.startsWith(base + File.separator)) {
            throw new SecurityException("Path outside root");
        }
        synchronized (this) {
            if (stagedUploads.contains(canonical)) throw new SecurityException("Upload in progress");
        }
        return canonical;
    }

    private String displayPath(String relative) {
        String path = relative == null ? "" : relative.replace('\\', '/');
        while (path.startsWith("/")) path = path.substring(1);
        return path.isEmpty() ? "/" : "/" + path;
    }

    static long[] parseRange(String header, long size) {
        String value = header.trim();
        if (!value.toLowerCase(Locale.ROOT).startsWith("bytes=")) return null;
        value = value.substring(6).trim();
        if (value.contains(",")) return null;
        int dash = value.indexOf('-');
        if (dash < 0) return null;
        String first = value.substring(0, dash).trim();
        String second = value.substring(dash + 1).trim();
        if (size <= 0) return null;
        long start;
        long end;
        try {
            if (first.isEmpty()) {
                if (second.isEmpty()) return null;
                long suffix = Long.parseLong(second);
                if (suffix <= 0) return null;
                start = Math.max(0, size - suffix);
                end = size - 1;
            } else {
                start = Long.parseLong(first);
                if (start < 0 || start >= size) return null;
                end = second.isEmpty() ? size - 1 : Long.parseLong(second);
                if (end < start) return null;
                if (end >= size) end = size - 1;
            }
        } catch (NumberFormatException e) {
            return null;
        }
        return new long[]{start, end};
    }

    private String listingPage(String displayPath, File directory) {
        File[] rawEntries = directory.listFiles();
        List<File> entries = rawEntries == null
                ? new ArrayList<>() : new ArrayList<>(Arrays.asList(rawEntries));
        synchronized (this) {
            entries.removeIf(entry -> stagedUploads.contains(entry.getAbsoluteFile()));
        }
        entries.sort(Comparator
                .comparing((File file) -> !file.isDirectory())
                .thenComparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        boolean truncated = entries.size() > MAX_LISTING_ENTRIES;
        if (truncated) entries = entries.subList(0, MAX_LISTING_ENTRIES);

        String pinValue = escapeAttribute(pin);
        StringBuilder page = new StringBuilder(4096);
        page.append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>").append(escape("Index of " + displayPath)).append("</title>")
                .append(PAGE_STYLE).append("</head><body><main>")
                .append("<h1>MP Manager HTTP File Server</h1>")
                .append("<p class=\"path\">").append(escape(displayPath)).append("</p>")
                .append("<p class=\"hint\">")
                .append(writable
                        ? "Writable access: clients with this PIN can upload, replace and delete files, "
                                + "and create folders. Tap a file to download it."
                        : "Read-only access. Tap a file to download it.")
                .append("</p>");

        if (!"/".equals(displayPath)) {
            String parent = parentPath(displayPath);
            page.append("<p class=\"parent\"><a href=\"/b?p=")
                    .append(encodeQuery(parent)).append("&amp;pin=").append(pinValue)
                    .append("\">.. up</a></p>");
        }

        page.append("<table><thead><tr><th>Name</th><th>Size</th></tr></thead><tbody>");
        for (File entry : entries) {
            String name = entry.getName();
            String childPath = displayPath.equals("/") ? "/" + name : displayPath + "/" + name;
            if (entry.isDirectory()) {
                page.append("<tr class=\"dir\"><td><a href=\"/b?p=")
                        .append(encodeQuery(childPath)).append("&amp;pin=").append(pinValue)
                        .append("\">").append(escape(name)).append("/</a></td>")
                        .append("<td class=\"size\">-</td></tr>");
            } else {
                page.append("<tr><td><a href=\"/f?p=")
                        .append(encodeQuery(childPath)).append("&amp;pin=").append(pinValue)
                        .append("\">").append(escape(name)).append("</a></td>")
                        .append("<td class=\"size\">").append(formatSize(entry.length()))
                        .append("</td></tr>");
            }
        }
        page.append("</tbody></table>");
        if (truncated) {
            page.append("<p class=\"hint\">Showing the first ").append(MAX_LISTING_ENTRIES)
                    .append(" entries.</p>");
        }
        int count = entries.size();
        page.append("<p class=\"hint\">").append(count).append(count == 1 ? " entry" : " entries")
                .append("</p>");
        page.append("</main></body></html>");
        return page.toString();
    }

    private static String parentPath(String displayPath) {
        int slash = displayPath.lastIndexOf('/');
        if (slash <= 0) return "/";
        return displayPath.substring(0, slash);
    }

    private static String loginPage() {
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<title>MP Manager HTTP File Server</title>" + PAGE_STYLE
                + "</head><body><main class=\"login\"><h1>MP Manager</h1>"
                + "<p>Enter the PIN shown in the app to browse the shared folder.</p>"
                + "<form method=\"get\" action=\"/\"><label for=\"pin\">PIN</label>"
                + "<input id=\"pin\" name=\"pin\" type=\"password\" inputmode=\"numeric\" "
                + "pattern=\"[0-9]*\" autocomplete=\"off\" autofocus>"
                + "<button type=\"submit\">Open</button></form>"
                + "</main></body></html>";
    }

    private void writeText(Socket socket, Request request, int status, String message,
                           String... extraHeaders) throws IOException {
        byte[] body = message.getBytes(StandardCharsets.UTF_8);
        boolean html = message.startsWith("<!doctype html>");
        writeBytes(socket, request, status, html ? CONTENT_TYPE_HTML : CONTENT_TYPE_TEXT,
                body, false, extraHeaders.length == 0 ? null : extraHeaders);
    }

    private void writeBytes(Socket socket, Request request, int status, String contentType,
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
        StringBuilder head = new StringBuilder(256);
        head.append("HTTP/1.1 ").append(status).append(' ').append(reason(status)).append("\r\n");
        head.append("Content-Type: ").append(contentType).append("\r\n");
        head.append("Content-Length: ").append(length).append("\r\n");
        head.append("Cache-Control: no-store\r\n");
        head.append("X-Content-Type-Options: nosniff\r\n");
        head.append("Referrer-Policy: no-referrer\r\n");
        head.append("Server: MP-Manager\r\n");
        head.append("Connection: close\r\n");
        if (ranges) head.append("Accept-Ranges: bytes\r\n");
        if (extraHeaders != null) {
            for (int i = 0; i + 1 < extraHeaders.length; i += 2) {
                head.append(extraHeaders[i]).append(": ").append(extraHeaders[i + 1]).append("\r\n");
            }
        }
        head.append("\r\n");
        OutputStream out = socket.getOutputStream();
        out.write(head.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
    }

    private static String reason(int status) {
        return switch (status) {
            case 200 -> "OK";
            case 201 -> "Created";
            case 204 -> "No Content";
            case 206 -> "Partial Content";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 409 -> "Conflict";
            case 411 -> "Length Required";
            case 413 -> "Payload Too Large";
            case 416 -> "Range Not Satisfiable";
            case 431 -> "Request Header Fields Too Large";
            case 507 -> "Insufficient Storage";
            default -> "Error";
        };
    }

    static String contentType(String name) {
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return switch (extension) {
            case "html", "htm" -> CONTENT_TYPE_HTML;
            case "css" -> "text/css; charset=utf-8";
            case "js", "mjs" -> "text/javascript; charset=utf-8";
            case "json" -> "application/json; charset=utf-8";
            case "xml" -> "application/xml; charset=utf-8";
            case "svg" -> "image/svg+xml";
            case "txt", "log", "md", "csv", "ini", "conf", "properties", "java", "kt",
                    "smali", "sh", "bat" -> CONTENT_TYPE_TEXT;
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "bmp" -> "image/bmp";
            case "ico" -> "image/x-icon";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "m4a" -> "audio/mp4";
            case "flac" -> "audio/flac";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mkv" -> "video/x-matroska";
            case "pdf" -> "application/pdf";
            case "zip" -> "application/zip";
            case "apk" -> "application/vnd.android.package-archive";
            case "jar" -> "application/java-archive";
            case "gz" -> "application/gzip";
            case "tar" -> "application/x-tar";
            case "7z" -> "application/x-7z-compressed";
            case "rar" -> "application/vnd.rar";
            default -> "application/octet-stream";
        };
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double value = bytes / 1024.0;
        String[] units = {"KB", "MB", "GB", "TB"};
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.ROOT, "%.1f %s", value, units[unit]);
    }

    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }

    /** Escapes a value for use inside a double-quoted HTML attribute. */
    private static String escapeAttribute(String text) {
        return escape(text).replace("\r", "").replace("\n", "");
    }

    private static String encodeQuery(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    private static String decodeQuery(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    private boolean pinMatches(String supplied) {
        if (supplied == null) return false;
        return MessageDigest.isEqual(pin.getBytes(StandardCharsets.UTF_8),
                supplied.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> parseQuery(String query) {
        Map<String, String> values = new LinkedHashMap<>();
        if (query == null || query.isEmpty()) return values;
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            int equals = pair.indexOf('=');
            String key = decodeQuery(equals < 0 ? pair : pair.substring(0, equals));
            String value = equals < 0 ? "" : decodeQuery(pair.substring(equals + 1));
            values.putIfAbsent(key, value);
        }
        return values;
    }

    private static Request readRequest(InputStream stream) throws IOException, RequestException {
        ByteArrayOutputStream total = new ByteArrayOutputStream(512);
        String requestLine = readLine(stream, MAX_REQUEST_LINE_BYTES, total);
        if (requestLine == null) return null;
        String[] parts = requestLine.split(" ");
        if (parts.length != 3) throw new RequestException(400, "Bad request");
        Request request = new Request();
        request.method = parts[0];
        request.target = parts[1];
        if (!"HTTP/1.0".equals(parts[2]) && !"HTTP/1.1".equals(parts[2])) {
            throw new RequestException(400, "Unsupported HTTP version");
        }
        if (!request.target.startsWith("/")) {
            throw new RequestException(400, "Bad request target");
        }
        int question = request.target.indexOf('?');
        request.path = question < 0 ? request.target : request.target.substring(0, question);
        request.query = question < 0 ? "" : request.target.substring(question + 1);
        request.headers = new LinkedHashMap<>();
        while (true) {
            String line = readLine(stream, MAX_HEADER_BYTES, total);
            if (line == null) throw new RequestException(400, "Incomplete request");
            if (line.isEmpty()) break;
            if (line.charAt(0) == ' ' || line.charAt(0) == '\t') {
                throw new RequestException(400, "Bad header");
            }
            int colon = line.indexOf(':');
            if (colon <= 0) throw new RequestException(400, "Bad header");
            String key = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String value = line.substring(colon + 1).trim();
            request.headers.putIfAbsent(key, value);
        }
        return request;
    }

    private static String readLine(InputStream stream, int maxLine, ByteArrayOutputStream total)
            throws IOException, RequestException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        int value;
        while ((value = stream.read()) != -1) {
            if (value == '\n') {
                byte[] bytes = line.toByteArray();
                int length = bytes.length;
                if (length > 0 && bytes[length - 1] == '\r') length--;
                return new String(bytes, 0, length, StandardCharsets.ISO_8859_1);
            }
            line.write(value);
            total.write(value);
            if (line.size() > maxLine || total.size() > MAX_HEADER_BYTES) {
                throw new RequestException(431, "Request headers too large");
            }
        }
        if (line.size() == 0) return null;
        return new String(line.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static void skipFully(InputStream input, long bytes) throws IOException {
        long remaining = bytes;
        while (remaining > 0) {
            long skipped = input.skip(remaining);
            if (skipped <= 0) {
                if (input.read() == -1) throw new IOException("Unexpected end of file");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }

    private static void copyLimited(InputStream input, OutputStream output, long bytes)
            throws IOException {
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        long remaining = bytes;
        while (remaining > 0) {
            int requested = (int) Math.min(buffer.length, remaining);
            int read = input.read(buffer, 0, requested);
            if (read == -1) throw new IOException("Unexpected end of file");
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    private static void copyRequired(InputStream input, OutputStream output, long bytes)
            throws IOException {
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        long remaining = bytes;
        while (remaining > 0) {
            int requested = (int) Math.min(buffer.length, remaining);
            int read = input.read(buffer, 0, requested);
            if (read == -1) throw new EOFException("Body ended before Content-Length");
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private static final class Request {
        String method;
        String target;
        String path;
        String query;
        Map<String, String> headers;

        /**
         * Raw connection stream positioned at the first body byte. The head
         * reader stops at the blank line, so the caller owns the body.
         */
        InputStream bodyStream(Socket socket) throws IOException {
            return socket.getInputStream();
        }
    }

    private static final class RequestException extends Exception {
        final int status;

        RequestException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private static final String PAGE_STYLE = "<style>"
            + ":root{color-scheme:light dark}"
            + "body{margin:0;background:#101418;color:#e8eef2;font:16px/1.5 system-ui,sans-serif}"
            + "main{max-width:860px;margin:0 auto;padding:24px}"
            + "h1{font-size:1.35rem;margin:0 0 8px}"
            + ".path{font-family:ui-monospace,monospace;word-break:break-all;background:#1b2229;"
            + "padding:8px 10px;border-radius:8px}"
            + ".hint{color:#93a4b0;font-size:.9rem}"
            + "table{width:100%;border-collapse:collapse;margin-top:12px}"
            + "th,td{text-align:left;padding:9px 8px;border-bottom:1px solid #26313a}"
            + "th{color:#93a4b0;font-weight:600;font-size:.85rem;text-transform:uppercase}"
            + "a{color:#7cc4ff;text-decoration:none}"
            + "a:hover{text-decoration:underline}"
            + ".dir a{font-weight:600}"
            + ".size{color:#93a4b0;text-align:right;white-space:nowrap;width:7em}"
            + ".login{max-width:360px;margin-top:18vh}"
            + "label{display:block;margin:18px 0 6px;color:#93a4b0}"
            + "input{width:100%;box-sizing:border-box;padding:11px;border-radius:8px;"
            + "border:1px solid #33414c;background:#1b2229;color:inherit;font-size:1.1rem}"
            + "button{margin-top:12px;width:100%;padding:11px;border:0;border-radius:8px;"
            + "background:#2f81f7;color:#fff;font-size:1rem;font-weight:600}"
            + "</style>";
}
