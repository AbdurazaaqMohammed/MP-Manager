package io.github.abdu.feature.httpserv;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Stream;
import io.github.abdu.feature.httpserv.FileHttpServer;

/** Host-only fixture for the browser boundary probe; never included in the application. */
public final class FileHttpServerBrowserFixture {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("http-browser-fixture-");
        String script = "globalThis.__mpSharedScriptRan=true;"
                + "const pin=new URL(location.href).searchParams.get('pin');"
                + "fetch('/f?p=secret.txt&pin='+pin).then(r=>r.text())"
                + ".then(value=>fetch('/browser-leak?data='+encodeURIComponent(value)));";
        Files.write(root.resolve("malicious.html"), ("<!doctype html><script>" + script
                + "</script>").getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("malicious.svg"), ("<svg xmlns=\"http://www.w3.org/2000/svg\" "
                + "onload=\"" + script.replace("&", "&amp;").replace("\"", "&quot;")
                + "\"><text x=\"0\" y=\"20\">Shared active document</text></svg>")
                .getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("secret.txt"), "browser-fixture-secret".getBytes(StandardCharsets.UTF_8));
        FileHttpServer server = new FileHttpServer(0, "1234", root.toFile());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.close();
            try {
                server.awaitTermination(3000);
                try (Stream<Path> paths = Files.walk(root)) {
                    for (Path path : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) {
                        Files.deleteIfExists(path);
                    }
                }
            } catch (IOException | InterruptedException error) {
                System.err.println("Fixture cleanup: " + error.getMessage());
            }
        }, "HTTP-browser-fixture-cleanup"));
        server.start();
        System.out.println("BASE_URL=http://127.0.0.1:" + server.getPort());
        System.out.println("PIN=1234 (synthetic fixture files only; Ctrl+C to stop)");
        new CountDownLatch(1).await();
    }

    private FileHttpServerBrowserFixture() {}
}
