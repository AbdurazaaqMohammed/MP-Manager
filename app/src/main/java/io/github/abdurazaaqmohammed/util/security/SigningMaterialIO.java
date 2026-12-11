package io.github.abdurazaaqmohammed.util.security;

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.RSAPrivateKey;
import org.bouncycastle.util.encoders.Base64;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

/**
 * Portable signing material: PKCS#12 store plus PEM certificate/key export,
 * and import back into a local PKCS#12 file.
 *
 * <p>Export reads a JKS/BKS/PKCS#12 store (or the first private-key entry when
 * no alias is given), then writes:
 *
 * <ul>
 *   <li>{@code <base>.p12} — PKCS#12 protected by the export passphrase;</li>
 *   <li>{@code <base>-cert.pem} — the certificate chain, leaf first;</li>
 *   <li>{@code <base>-key.pem} — the private key as unencrypted PKCS#8 PEM.</li>
 * </ul>
 *
 * <p>Import accepts a PKCS#12/PFX/JKS/BKS store, copies it into a local
 * PKCS#12 file, and verifies the copy before returning the alias and subject.
 * PEM import takes a certificate file (leaf plus optional chain) and a PKCS#8
 * or PKCS#1 RSA key, then builds the PKCS#12 container itself. Encrypted
 * PKCS#8 keys are rejected with a plain message; the PKCS#12 route is the
 * protected one.
 *
 * <p>No Android types: the class runs in JVM tests.
 */
public final class SigningMaterialIO {

    /** Files written by {@link #export}; all three are always present. */
    public record Export(File pkcs12, File certificatePem, File privateKeyPem) {
        public Export {
            if (pkcs12 == null || certificatePem == null || privateKeyPem == null) {
                throw new IllegalArgumentException("export files required");
            }
        }
    }

    /** Local copy produced by an import. */
    public record Imported(File keystore, String alias, String subject) {}

    private static final String[] PROBE_ORDER = {"JKS", "PKCS12", "BKS"};
    private static final String[] KEY_ALGORITHMS = {"RSA", "EC", "DSA"};

    private SigningMaterialIO() {}

    /**
     * Exports one private-key entry to PKCS#12 + PEM.
     *
     * @param source      existing keystore
     * @param alias       entry alias; blank picks the first private-key entry
     * @param storePass   store passphrase
     * @param keyPass     key passphrase; blank falls back to {@code storePass}
     * @param outDir      destination directory, created when missing
     * @param baseName    file stem; sanitized, defaults to the source file name
     * @param exportPass  passphrase protecting the new PKCS#12 file
     */
    public static Export export(File source, String alias, char[] storePass,
                                char[] keyPass, File outDir, String baseName,
                                char[] exportPass) throws Exception {
        requireFile(source);
        if (outDir == null) throw new IllegalArgumentException("destination required");
        if (exportPass == null || exportPass.length == 0) {
            throw new IllegalArgumentException("export passphrase required");
        }
        char[] storePassword = storePass == null ? new char[0] : storePass;
        char[] keyPassword = keyPass == null || keyPass.length == 0 ? storePassword : keyPass;

        KeyStore keyStore = loadAny(source, storePassword);
        String entryAlias = resolveAlias(keyStore, alias, keyPassword);
        KeyStore.PrivateKeyEntry entry = BouncyCastleKeystoreGenerator
                .readPrivateKeyEntry(keyStore, keyPassword, entryAlias);
        String stem = sanitize(baseName == null || baseName.trim().isEmpty()
                ? source.getName() : baseName, "signing");

        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IOException("Cannot create " + outDir);
        }
        File pkcs12 = unused(new File(outDir, stem + ".p12"));
        File certPem = unused(new File(outDir, stem + "-cert.pem"));
        File keyPem = unused(new File(outDir, stem + "-key.pem"));

        BouncyCastleKeystoreGenerator.ensureProviderRegistered();
        KeyStore portable = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        portable.load(null, exportPass);
        portable.setKeyEntry(entryAlias, entry.getPrivateKey(), exportPass,
                entry.getCertificateChain());
        try (OutputStream out = new FileOutputStream(pkcs12)) {
            portable.store(out, exportPass);
        }

        writePem(certPem, "CERTIFICATE", encodedChain(entry));
        writePem(keyPem, "PRIVATE KEY", entry.getPrivateKey().getEncoded());
        return new Export(pkcs12, certPem, keyPem);
    }

    /**
     * Copies any readable keystore into a local PKCS#12 file and verifies it.
     *
     * @param source   PKCS#12/PFX/JKS/BKS file
     * @param pass     store and key passphrase
     * @param outDir   destination directory
     * @param baseName file stem; sanitized
     */
    public static Imported importKeyStore(File source, char[] pass, File outDir,
                                          String baseName) throws Exception {
        requireFile(source);
        if (outDir == null) throw new IllegalArgumentException("destination required");
        char[] password = pass == null ? new char[0] : pass;
        KeyStore keyStore = loadAny(source, password);
        String alias = resolveAlias(keyStore, "", password);
        KeyStore.PrivateKeyEntry entry = BouncyCastleKeystoreGenerator
                .readPrivateKeyEntry(keyStore, password, alias);
        String stem = sanitize(baseName == null || baseName.trim().isEmpty()
                ? stripExtension(source.getName()) : baseName, "imported");

        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IOException("Cannot create " + outDir);
        }
        File target = unused(new File(outDir, stem + ".p12"));
        KeyStore portable = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        portable.load(null, password);
        portable.setKeyEntry(alias, entry.getPrivateKey(), password,
                entry.getCertificateChain());
        File temp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (OutputStream out = new FileOutputStream(temp)) {
            portable.store(out, password);
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);

        KeyStore check = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(target)) {
            check.load(in, password);
        }
        BouncyCastleKeystoreGenerator.readPrivateKeyEntry(check, password, alias);
        String subject = subjectOf(entry.getCertificate());
        return new Imported(target, alias, subject);
    }

    /**
     * Builds a PKCS#12 file from a certificate PEM and a PKCS#8/PKCS#1 key PEM.
     *
     * @param certificatePem certificate file, leaf first, chain optional
     * @param privateKeyPem  unencrypted key file
     * @param pass           passphrase for the new PKCS#12 file
     * @param outDir         destination directory
     * @param baseName       file stem; sanitized
     */
    public static Imported importPem(File certificatePem, File privateKeyPem, char[] pass,
                                     File outDir, String baseName) throws Exception {
        requireFile(certificatePem);
        requireFile(privateKeyPem);
        if (outDir == null) throw new IllegalArgumentException("destination required");
        char[] password = pass == null ? new char[0] : pass;

        List<X509Certificate> chain = readCertificates(certificatePem);
        if (chain.isEmpty()) throw new IOException("No certificate in " + certificatePem.getName());
        PrivateKey key = readPrivateKey(privateKeyPem);
        String stem = sanitize(baseName == null || baseName.trim().isEmpty()
                ? stripExtension(certificatePem.getName()) : baseName, "imported");
        String alias = "imported";
        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IOException("Cannot create " + outDir);
        }
        File target = unused(new File(outDir, stem + ".p12"));
        KeyStore portable = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        portable.load(null, password);
        portable.setKeyEntry(alias, key, password, chain.toArray(new Certificate[0]));
        File temp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (OutputStream out = new FileOutputStream(temp)) {
            portable.store(out, password);
        }
        Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);

        KeyStore check = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(target)) {
            check.load(in, password);
        }
        BouncyCastleKeystoreGenerator.readPrivateKeyEntry(check, password, alias);
        return new Imported(target, alias, subjectOf(chain.get(0)));
    }

    /** Loads a keystore without knowing its format. */
    static KeyStore loadAny(File file, char[] password) throws Exception {
        BouncyCastleKeystoreGenerator.ensureProviderRegistered();
        Exception last = null;
        for (String type : PROBE_ORDER) {
            try (InputStream in = new FileInputStream(file)) {
                KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore(type);
                store.load(in, password);
                return store;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new IOException("Unreadable keystore") : last;
    }

    private static String resolveAlias(KeyStore keyStore, String alias, char[] keyPassword)
            throws Exception {
        if (alias != null && !alias.trim().isEmpty()) return alias.trim();
        Exception last = null;
        Enumeration<String> aliases = keyStore.aliases();
        while (aliases.hasMoreElements()) {
            String candidate = aliases.nextElement();
            if (!keyStore.isKeyEntry(candidate)) continue;
            try {
                if (keyStore.getKey(candidate, keyPassword) != null) return candidate;
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null
                ? new IOException("No private-key entry in the store")
                : last;
    }

    private static List<byte[]> encodedChain(KeyStore.PrivateKeyEntry entry) throws Exception {
        List<byte[]> chain = new ArrayList<>();
        for (Certificate certificate : entry.getCertificateChain()) {
            chain.add(certificate.getEncoded());
        }
        if (chain.isEmpty()) chain.add(entry.getCertificate().getEncoded());
        return chain;
    }

    private static void writePem(File file, String label, byte[] der) throws IOException {
        writePem(file, label, List.of(der));
    }

    private static void writePem(File file, String label, List<byte[]> blocks) throws IOException {
        StringBuilder pem = new StringBuilder();
        for (byte[] der : blocks) {
            String base64 = Base64.toBase64String(der);
            pem.append("-----BEGIN ").append(label).append("-----\n");
            for (int i = 0; i < base64.length(); i += 64) {
                pem.append(base64, i, Math.min(i + 64, base64.length())).append('\n');
            }
            pem.append("-----END ").append(label).append("-----\n");
        }
        try (OutputStream out = new FileOutputStream(file)) {
            out.write(pem.toString().getBytes(StandardCharsets.US_ASCII));
        }
    }

    private static List<X509Certificate> readCertificates(File file) throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        try (InputStream in = new FileInputStream(file)) {
            List<X509Certificate> certificates = new ArrayList<>();
            for (Certificate certificate : factory.generateCertificates(in)) {
                if (certificate instanceof X509Certificate) {
                    certificates.add((X509Certificate) certificate);
                }
            }
            return certificates;
        }
    }

    private static PrivateKey readPrivateKey(File file) throws Exception {
        String text = Files.readString(file.toPath(), StandardCharsets.US_ASCII);
        String label = pemLabel(text);
        byte[] der = pemBytes(text);
        if (label == null || der == null) {
            throw new IOException("No PEM key block in " + file.getName());
        }
        if (label.contains("ENCRYPTED")) {
            throw new IOException("Encrypted PKCS#8 key; use a PKCS#12 export instead");
        }
        if ("RSA PRIVATE KEY".equals(label)) {
            RSAPrivateKey rsa = RSAPrivateKey.getInstance(der);
            PrivateKeyInfo info = new PrivateKeyInfo(
                    new org.bouncycastle.asn1.x509.AlgorithmIdentifier(
                            org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers.rsaEncryption,
                            org.bouncycastle.asn1.DERNull.INSTANCE),
                    rsa);
            der = info.getEncoded();
        } else if (!"PRIVATE KEY".equals(label)) {
            throw new IOException("Unsupported key block: " + label);
        }
        Exception last = null;
        for (String algorithm : KEY_ALGORITHMS) {
            try {
                return KeyFactory.getInstance(algorithm)
                        .generatePrivate(new PKCS8EncodedKeySpec(der));
            } catch (Exception e) {
                last = e;
            }
        }
        throw last == null ? new IOException("Unsupported key") : last;
    }

    private static String pemLabel(String text) {
        int begin = text.indexOf("-----BEGIN ");
        if (begin < 0) return null;
        int end = text.indexOf("-----", begin + 11);
        if (end < 0) return null;
        return text.substring(begin + 11, end).trim();
    }

    private static byte[] pemBytes(String text) {
        int begin = text.indexOf("-----BEGIN ");
        if (begin < 0) return null;
        int bodyStart = text.indexOf('\n', begin);
        if (bodyStart < 0) return null;
        int end = text.indexOf("-----END ", bodyStart);
        if (end < 0) return null;
        String body = text.substring(bodyStart, end).replaceAll("\\s", "");
        try {
            return Base64.decode(body);
        } catch (Exception e) {
            return null;
        }
    }

    private static String subjectOf(Certificate certificate) {
        if (certificate instanceof X509Certificate) {
            return ((X509Certificate) certificate)
                    .getSubjectX500Principal().getName();
        }
        return "";
    }

    private static void requireFile(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Not a file: " + file);
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** Keeps letters, digits, dot, dash and underscore; replaces runs of the rest. */
    static String sanitize(String name, String fallback) {
        String cleaned = name == null ? "" : name.trim().replaceAll("[^A-Za-z0-9._-]+", "-");
        while (cleaned.startsWith(".")) cleaned = cleaned.substring(1);
        return cleaned.isEmpty() ? fallback : cleaned;
    }

    /** Appends {@code -1}, {@code -2} … until the name is free. */
    private static File unused(File file) {
        if (!file.exists()) return file;
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            File candidate = new File(file.getParentFile(), stem + "-" + i + extension);
            if (!candidate.exists()) return candidate;
        }
        return new File(file.getParentFile(), stem + "-" + System.nanoTime() + extension);
    }
}
