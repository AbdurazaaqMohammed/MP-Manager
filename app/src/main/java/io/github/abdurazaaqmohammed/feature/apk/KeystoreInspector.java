package io.github.abdurazaaqmohammed.feature.apk;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.Key;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

/**
 * Reads a signing keystore and lists its private-key entries so the signing
 * dialog can offer the right alias instead of silently using the first one.
 *
 * <p>Store type comes from the file extension: {@code .jks} → JKS,
 * {@code .bks} → BKS, {@code .p12}/{@code .pfx}/{@code .pkcs12} → PKCS12.
 * A {@code .keystore} file or an unknown extension is probed in that order.
 * PK8/PEM keys hold a single key with no alias, so the inspector returns an
 * empty list for them and the dialog hides the alias picker.
 *
 * <p>Loading happens on a caller-supplied background thread; the class holds
 * no Android types and is covered by JVM tests.
 */
public final class KeystoreInspector {

    /** One private-key entry: alias plus certificate summary for display. */
    public static final class KeyAlias {
        public final String alias;
        public final String subject;
        public final long notAfterMillis;

        public KeyAlias(String alias, String subject, long notAfterMillis) {
            this.alias = alias;
            this.subject = subject;
            this.notAfterMillis = notAfterMillis;
        }

        /** Alias when it is short enough; alias plus subject owner otherwise. */
        public String displayName() {
            if (subject == null || subject.isEmpty()) return alias;
            return alias + " — " + subject;
        }

        @Override
        public String toString() {
            return displayName();
        }
    }

    private static final String[] PROBE_ORDER = {"JKS", "PKCS12", "BKS"};

    private KeystoreInspector() {
    }

    /** True when the file is a keystore (has aliases) rather than PK8/PEM. */
    public static boolean isKeystore(File keyFile) {
        if (keyFile == null) return false;
        String name = keyFile.getName().toLowerCase(Locale.ROOT);
        return !name.endsWith(".pk8") && !name.endsWith(".pem");
    }

    /**
     * Lists private-key entries in the keystore.
     *
     * @param keyFile       keystore path
     * @param storePassword store password (also used for the key entries; the
     *                      signer itself assumes one passphrase)
     * @return key entries sorted by alias; empty for PK8/PEM
     * @throws Exception when the file cannot be opened with this password
     */
    public static List<KeyAlias> listKeyAliases(File keyFile, String storePassword)
            throws Exception {
        if (keyFile == null || !keyFile.isFile()) {
            throw new IOException("Key file not found");
        }
        if (!isKeystore(keyFile)) return Collections.emptyList();
        char[] password = storePassword == null ? new char[0] : storePassword.toCharArray();
        Exception lastError = null;
        for (String type : candidateTypes(keyFile)) {
            try {
                KeyStore keyStore = load(keyFile, type, password);
                return keyEntries(keyStore, password);
            } catch (Exception e) {
                lastError = e;
            }
        }
        throw lastError != null ? lastError : new IOException("Could not read keystore");
    }

    /** Store type from the extension, or {@code null} when it must be probed. */
    public static String typeFor(File keyFile) {
        if (keyFile == null) return null;
        String name = keyFile.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".jks")) return "JKS";
        if (name.endsWith(".bks")) return "BKS";
        if (name.endsWith(".p12") || name.endsWith(".pfx") || name.endsWith(".pkcs12")) {
            return "PKCS12";
        }
        return null;
    }

    static List<String> candidateTypes(File keyFile) {
        String known = typeFor(keyFile);
        if (known != null) return Collections.singletonList(known);
        List<String> types = new ArrayList<>();
        Collections.addAll(types, PROBE_ORDER);
        return types;
    }

    private static KeyStore load(File keyFile, String type, char[] password)
            throws Exception {
        KeyStore keyStore = BouncyCastleKeystoreGenerator.newKeyStore(type);
        try (InputStream in = new FileInputStream(keyFile)) {
            keyStore.load(in, password);
        }
        return keyStore;
    }

    private static List<KeyAlias> keyEntries(KeyStore keyStore, char[] password)
            throws Exception {
        List<KeyAlias> entries = new ArrayList<>();
        Enumeration<String> aliases = keyStore.aliases();
        while (aliases.hasMoreElements()) {
            String alias = aliases.nextElement();
            if (!keyStore.isKeyEntry(alias)) continue;
            // getKey() proves the passphrase opens this entry; an entry that
            // rejects it cannot be used for signing and is skipped.
            Key key = keyStore.getKey(alias, password);
            if (key == null) continue;
            Certificate certificate = keyStore.getCertificate(alias);
            String subject = "";
            long notAfter = 0L;
            if (certificate instanceof X509Certificate) {
                X509Certificate x509 = (X509Certificate) certificate;
                subject = x509.getSubjectX500Principal().getName();
                notAfter = x509.getNotAfter().getTime();
            }
            entries.add(new KeyAlias(alias, subject, notAfter));
        }
        entries.sort((a, b) -> a.alias.compareToIgnoreCase(b.alias));
        return entries;
    }
}
