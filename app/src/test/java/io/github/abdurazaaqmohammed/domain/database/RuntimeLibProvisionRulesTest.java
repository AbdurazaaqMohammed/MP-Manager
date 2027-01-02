package io.github.abdurazaaqmohammed.domain.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import io.github.abdu.domain.database.RuntimeLibCatalog.UnavailableException;
import io.github.abdu.util.hash.HashUtil;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import org.bouncycastle.asn1.x500.X500Name;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import okio.Buffer;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import io.github.abdu.domain.database.RuntimeLibCatalog;
import io.github.abdu.domain.database.RuntimeLibProvisionRules;

/**
 * Bake cases 5-14 of cards/A2.md (DatabaseRuntimeLibs targets).
 * Cases 6 and 7 use a loopback HTTPS fixture; no external network.
 * Case 15 is device-only; it stays with Realm*InstrumentedTest
 * and EngineProbeTest.java:92.
 */
public class RuntimeLibProvisionRulesTest {

    private static final String ZERO_SHA =
            "0000000000000000000000000000000000000000000000000000000000000000";

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private static MockWebServer server;
    private static String baseUrl;

    @BeforeClass
    public static void startLoopbackHttpsFixture() throws Exception {
        BouncyCastleKeystoreGenerator.ensureProviderRegistered();
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        X509Certificate cert = BouncyCastleKeystoreGenerator.buildSelfSignedX509Certificate(
                pair, new X500Name("CN=localhost"),
                new Date(), new Date(System.currentTimeMillis() + 86400000L));
        KeyStore store = KeyStore.getInstance(KeyStore.getDefaultType());
        store.load(null, "fixture-pass".toCharArray());
        store.setEntry("fixture",
                new KeyStore.PrivateKeyEntry(pair.getPrivate(), new Certificate[]{cert}),
                new KeyStore.PasswordProtection("fixture-pass".toCharArray()));
        KeyManagerFactory keyManagers =
                KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(store, "fixture-pass".toCharArray());
        SSLContext serverContext = SSLContext.getInstance("TLS");
        serverContext.init(keyManagers.getKeyManagers(), null, null);

        // Trust-all client defaults for the self-signed fixture certificate.
        SSLContext clientContext = SSLContext.getInstance("TLS");
        clientContext.init(null, new TrustManager[]{new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) { }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) { }

            @Override
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        }}, new SecureRandom());
        HttpsURLConnection.setDefaultSSLSocketFactory(clientContext.getSocketFactory());
        HttpsURLConnection.setDefaultHostnameVerifier((host, sslSession) -> true);

        server = new MockWebServer();
        server.useHttps(serverContext.getSocketFactory(), false);
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getPath();
                if (path != null && path.startsWith("/redirect")) {
                    return new MockResponse().setResponseCode(302)
                            .setHeader("Location", "http://evil.example.com/h2.jar");
                }
                return new MockResponse().setBody(new Buffer().write(new byte[]{1, 2, 3, 4}));
            }
        });
        server.start();
        baseUrl = "https://127.0.0.1:" + server.getPort();
    }

    @AfterClass
    public static void stopLoopbackHttpsFixture() throws Exception {
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    public void downloadVerifiedRejectsPlainHttp() throws Exception {
        // Bake case 5. The HTTPS guard runs before any socket opens.
        // NOTE: the guard IOException is retried once, then wrapped in
        // UnavailableException; the message still carries the guard text.
        File dest = new File(temp.getRoot(), "h2.jar");
        try {
            RuntimeLibProvisionRules.downloadVerified(
                    "http://repo1.maven.org/maven2/com/h2database/h2/1.4.200/h2-1.4.200.jar",
                    dest, ZERO_SHA, 16L * 1024 * 1024, "H2");
            fail("expected plain-HTTP rejection");
        } catch (Exception e) {
            assertTrue(String.valueOf(e.getMessage()).contains("download requires HTTPS"));
        }
    }

    @Test
    public void downloadVerifiedRejectsUntrustedRedirect() throws Exception {
        // Bake case 6. Loopback HTTPS answers 302 to http://evil.example.com.
        File dest = new File(temp.getRoot(), "h2-redirect.jar");
        try {
            RuntimeLibProvisionRules.downloadVerified(
                    baseUrl + "/redirect", dest, ZERO_SHA, 16L * 1024 * 1024, "H2");
            fail("expected untrusted-redirect rejection");
        } catch (Exception e) {
            assertTrue("caught: " + e, String.valueOf(e.getMessage())
                    .contains("redirected to an untrusted host"));
        }
    }

    @Test
    public void downloadVerifiedDiscardsShaMismatch() throws Exception {
        // Bake case 7. Loopback HTTPS serves 4 bytes; the pin cannot match.
        File dest = new File(temp.getRoot(), "h2-mismatch.jar");
        try {
            RuntimeLibProvisionRules.downloadVerified(
                    baseUrl + "/mismatch", dest, ZERO_SHA, 16L * 1024 * 1024, "H2");
            fail("expected integrity failure");
        } catch (UnavailableException e) {
            assertTrue("caught: " + e, e.getMessage().contains("failed its integrity check"));
        }
        assertFalse(dest.exists());
        assertFalse(new File(dest.getParentFile(), dest.getName() + ".part").exists());
    }

    @Test
    public void extractLibrariesExtractsWantedLibs() throws Exception {
        // Bake case 8. Zip entry jni/arm64-v8a/librealm-jni.so.
        byte[] lib = "realm-jni-payload".getBytes(StandardCharsets.US_ASCII);
        File aar = temp.newFile("realm.aar");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(aar))) {
            zip.putNextEntry(new ZipEntry("jni/arm64-v8a/librealm-jni.so"));
            zip.write(lib);
            zip.closeEntry();
        }
        MessageDigest digest = HashUtil.newSha256();
        digest.update(lib);
        String sha = HashUtil.toHex(digest.digest());
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("librealm-jni.so", sha);
        File destDir = new File(temp.getRoot(), "libs");
        RuntimeLibProvisionRules.extractLibraries(aar, "arm64-v8a", wanted, destDir, "Realm");
        File extracted = new File(destDir, "librealm-jni.so");
        assertTrue(extracted.isFile());
        assertTrue(RuntimeLibProvisionRules.isFileWithHash(extracted, sha));
    }

    @Test
    public void extractLibrariesRejectsCorruptLib() throws Exception {
        // Bake case 9. Entry bytes hash to a different sha than the pin.
        byte[] lib = "realm-jni-payload".getBytes(StandardCharsets.US_ASCII);
        File aar = temp.newFile("realm-corrupt.aar");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(aar))) {
            zip.putNextEntry(new ZipEntry("jni/arm64-v8a/librealm-jni.so"));
            zip.write(lib);
            zip.closeEntry();
        }
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("librealm-jni.so", ZERO_SHA);
        File destDir = new File(temp.getRoot(), "libs-corrupt");
        try {
            RuntimeLibProvisionRules.extractLibraries(aar, "arm64-v8a", wanted, destDir, "Realm");
            fail("expected integrity failure");
        } catch (UnavailableException e) {
            assertTrue(e.getMessage().contains("failed its integrity check"));
        }
        assertFalse(aar.exists());
        assertFalse(new File(destDir, "librealm-jni.so.part").exists());
    }

    @Test
    public void extractLibrariesRejectsMissingAbi() throws Exception {
        // Bake case 10. Zip carries armeabi-v7a only; device abi is arm64-v8a.
        File aar = temp.newFile("realm-otherabi.aar");
        try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(aar))) {
            zip.putNextEntry(new ZipEntry("jni/armeabi-v7a/librealm-jni.so"));
            zip.write("payload".getBytes(StandardCharsets.US_ASCII));
            zip.closeEntry();
        }
        Map<String, String> wanted = new LinkedHashMap<>();
        wanted.put("librealm-jni.so", ZERO_SHA);
        File destDir = new File(temp.getRoot(), "libs-otherabi");
        try {
            RuntimeLibProvisionRules.extractLibraries(aar, "arm64-v8a", wanted, destDir, "Realm");
            fail("expected missing-abi rejection");
        } catch (UnavailableException e) {
            assertTrue(e.getMessage()
                    .contains("does not contain the libraries for this device (arm64-v8a)"));
        }
    }

    @Test
    public void copyVerifiedRoundTrip() throws Exception {
        // Bake case 11. The second call must return early (no-op).
        File from = temp.newFile("from.bin");
        Files.write(from.toPath(), "0123456789".getBytes(StandardCharsets.US_ASCII));
        String sha = RuntimeLibCatalog.sha256(from);
        File to = new File(temp.getRoot(), "to.bin");
        RuntimeLibProvisionRules.copyVerified(from, to, sha);
        assertTrue(to.isFile());
        assertTrue(RuntimeLibProvisionRules.isFileWithHash(to, sha));
        // Deleting `from` proves the second call returns before any read.
        assertTrue(from.delete());
        RuntimeLibProvisionRules.copyVerified(from, to, sha);
        assertTrue(to.isFile());
    }

    @Test
    public void isFileWithHashCases() throws Exception {
        // Bake case 12. Results: true; false; false; false; false.
        File good = temp.newFile("good.bin");
        Files.write(good.toPath(), "abc".getBytes(StandardCharsets.US_ASCII));
        String sha = RuntimeLibCatalog.sha256(good);
        assertTrue(RuntimeLibProvisionRules.isFileWithHash(good, sha));
        assertFalse(RuntimeLibProvisionRules.isFileWithHash(good, ZERO_SHA));
        assertFalse(RuntimeLibProvisionRules.isFileWithHash(
                new File(temp.getRoot(), "missing.bin"), sha));
        assertFalse(RuntimeLibProvisionRules.isFileWithHash(good, null));
        File empty = temp.newFile("empty.bin");
        assertFalse(RuntimeLibProvisionRules.isFileWithHash(empty, sha));
    }

    @Test
    public void sha256MatchesKnownVector() throws Exception {
        // Bake case 13. Mirrors DatabaseRuntimeLibsTest.java lines 26-29
        // through the RuntimeLibCatalog.sha256 delegator.
        File file = temp.newFile("abc-vector.bin");
        Files.write(file.toPath(), "abc".getBytes(StandardCharsets.US_ASCII));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                RuntimeLibCatalog.sha256(file));
    }

    @Test
    public void isMavenHostAllowList() throws Exception {
        // Bake case 14. isMavenHost is a private helper; reflect into it.
        Method isMavenHost = RuntimeLibProvisionRules.class
                .getDeclaredMethod("isMavenHost", String.class);
        isMavenHost.setAccessible(true);
        assertTrue((Boolean) isMavenHost.invoke(null, "repo1.maven.org"));
        assertTrue((Boolean) isMavenHost.invoke(null, "repo.maven.apache.org"));
        assertTrue((Boolean) isMavenHost.invoke(null, "REPO1.MAVEN.ORG"));
        assertFalse((Boolean) isMavenHost.invoke(null, "example.com"));
    }
}