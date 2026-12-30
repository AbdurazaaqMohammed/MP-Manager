package io.github.abdurazaaqmohammed.domain.network.lan;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Client side of the revision-1 LAN transfer protocol. Plain
 * {@link HttpURLConnection} keeps the feature dependency-free; every call is
 * blocking and belongs on an IO executor.
 */
public final class LanTransferClient {

    public record Info(String name, int version) {
    }

    public record Share(String token, String name, long size) {
    }

    public record UploadResult(String name, long bytes) {
    }

    public interface Progress {
        void onProgress(long bytes, long total);
    }

    private static final int CONNECT_TIMEOUT_MS = 4_000;
    private static final int READ_TIMEOUT_MS = 30_000;
    private static final int BUFFER_SIZE = 64 * 1024;
    private static final int MAX_JSON_BYTES = 1 << 20;

    public Info info(String host, int port) throws IOException {
        return info(host, port, null);
    }

    public Info info(String host, int port, TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        HttpURLConnection connection = open(host, port,
                LanTransferProtocol.API_PREFIX + "/info", null, "GET");
        TransferControl.Listener cancelListener = new TransferControl.Listener() {
            @Override
            public void onCancel() {
                try {
                    connection.disconnect();
                } catch (Exception ignored) {
                }
            }
        };
        if (control != null) control.addListener(cancelListener);
        try {
            requireOk(connection);
            JsonObject json = JsonParser.parseString(readBody(connection)).getAsJsonObject();
            return new Info(json.get("name").getAsString(), json.get("version").getAsInt());
        } catch (IOException e) {
            if (control != null && control.isCancelled()) {
                throw new TransferCancelledException("LAN info cancelled");
            }
            throw e;
        } finally {
            if (control != null) control.removeListener(cancelListener);
            connection.disconnect();
        }
    }

    public List<Share> shares(String host, int port, String pin) throws IOException {
        HttpURLConnection connection = open(host, port,
                LanTransferProtocol.API_PREFIX + "/shares", pin, "GET");
        try {
            requireOk(connection);
            JsonArray array = JsonParser.parseString(readBody(connection)).getAsJsonArray();
            List<Share> shares = new ArrayList<>(array.size());
            for (JsonElement element : array) {
                JsonObject json = element.getAsJsonObject();
                shares.add(new Share(json.get("token").getAsString(),
                        json.get("name").getAsString(), json.get("size").getAsLong()));
            }
            return shares;
        } finally {
            connection.disconnect();
        }
    }

    public File download(String host, int port, String pin, Share share,
                         File destination, Progress progress) throws IOException {
        HttpURLConnection connection = open(host, port,
                LanTransferProtocol.API_PREFIX + "/file/" + share.token(), pin, "GET");
        try {
            requireOk(connection);
            long total = connection.getContentLengthLong();
            try (LanTransferFiles staged = new LanTransferFiles(
                    destination.getAbsoluteFile().getParentFile())) {
                long done = 0;
                try (InputStream in = new BufferedInputStream(connection.getInputStream());
                     OutputStream out = staged.output()) {
                    byte[] buffer = new byte[BUFFER_SIZE];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        done += read;
                        if (progress != null) progress.onProgress(done, total);
                    }
                }
                if ((total >= 0 && done != total) || (share.size() >= 0 && done != share.size())) {
                    throw new IOException("Truncated or changed download");
                }
                return staged.commit(destination);
            }
        } finally {
            connection.disconnect();
        }
    }

    public UploadResult upload(String host, int port, String pin, File file,
                               Progress progress) throws IOException {
        return upload(host, port, pin, file, progress, null);
    }

    public UploadResult upload(String host, int port, String pin, File file,
                               Progress progress, TransferControl control) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            return upload(host, port, pin, file.getName(), file.length(), in, progress, control);
        }
    }

    public UploadResult uploadText(String host, int port, String pin, String name,
                                   String text, Progress progress) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return upload(host, port, pin, name, bytes.length,
                new ByteArrayInputStream(bytes), progress, null);
    }

    private UploadResult upload(String host, int port, String pin, String name, long length,
                                InputStream source, Progress progress, TransferControl control) throws IOException {
        if (control != null) control.checkpoint();
        String encoded = URLEncoder.encode(name == null ? "payload.bin" : name, "UTF-8");
        HttpURLConnection connection = open(host, port,
                LanTransferProtocol.API_PREFIX + "/upload?name=" + encoded, pin, "POST");
        final AtomicReference<HttpURLConnection> connRef = new AtomicReference<>(connection);
        TransferControl.Listener cancelListener = new TransferControl.Listener() {
            @Override
            public void onCancel() {
                HttpURLConnection c = connRef.get();
                if (c != null) {
                    try {
                        c.disconnect();
                    } catch (Exception ignored) {
                    }
                }
            }
        };
        if (control != null) control.addListener(cancelListener);
        connection.setDoOutput(true);
        connection.setFixedLengthStreamingMode(length);
        try {
            try (OutputStream out = new BufferedOutputStream(connection.getOutputStream())) {
                byte[] buffer = new byte[BUFFER_SIZE];
                long done = 0;
                int read;
                while ((read = source.read(buffer)) > 0) {
                    if (control != null) control.checkpoint();
                    out.write(buffer, 0, read);
                    done += read;
                    if (progress != null) progress.onProgress(done, length);
                }
            }
            if (control != null) control.checkpoint();
            requireOk(connection);
            JsonObject json = JsonParser.parseString(readBody(connection)).getAsJsonObject();
            return new UploadResult(json.get("name").getAsString(),
                    json.get("bytes").getAsLong());
        } catch (IOException e) {
            if (control != null && control.isCancelled()) {
                throw new TransferCancelledException("LAN upload cancelled");
            }
            throw e;
        } finally {
            if (control != null) control.removeListener(cancelListener);
            connRef.set(null);
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String host, int port, String path, String pin,
                                          String method) throws IOException {
        URL url = new URL("http", host, port, path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setUseCaches(false);
        if (pin != null) {
            connection.setRequestProperty(LanTransferProtocol.PIN_HEADER, pin);
        }
        return connection;
    }

    private static void requireOk(HttpURLConnection connection) throws IOException {
        int status = connection.getResponseCode();
        if (status == 200) return;
        StringBuilder detail = new StringBuilder("HTTP ").append(status);
        InputStream stream = connection.getErrorStream();
        if (stream != null) {
            try (InputStream in = stream) {
                String body = readLimited(in, 512);
                if (!body.isEmpty()) detail.append(": ").append(body);
            }
        }
        throw new IOException(detail.toString());
    }

    private static String readBody(HttpURLConnection connection) throws IOException {
        try (InputStream in = connection.getInputStream()) {
            return readLimited(in, MAX_JSON_BYTES);
        }
    }

    private static String readLimited(InputStream in, int maxBytes) throws IOException {
        byte[] buffer = new byte[8 * 1024];
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int read;
        while ((read = in.read(buffer)) > 0) {
            if (out.size() + read > maxBytes) throw new IOException("Response too large");
            out.write(buffer, 0, read);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
