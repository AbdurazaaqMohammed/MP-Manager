package mt.signature.generate;

import android.sun.security.provider.JavaKeyStoreProvider;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.DERBitString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.asn1.x509.TBSCertificate;
import org.bouncycastle.asn1.x509.Time;
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Key;
import java.security.KeyStoreException;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Enumeration;
import java.util.Date;

/**
 * Pure-Java BouncyCastle RSA (2048/4096-bit) keystore and X.509 v3 certificate generator
 * supporting {@code .jks}, {@code .bks}, and {@code .pk8} + {@code .x509.pem} outputs.
 */
public final class BouncyCastleKeystoreGenerator {

    private static final Provider BC_PROVIDER = new BouncyCastleProvider();
    private static final Provider JKS_PROVIDER = new JavaKeyStoreProvider();

    public static final class GenerationRequest {
        public int keySize = 2048;
        @NonNull public String alias = "key";
        @NonNull public String storePass = "";
        @NonNull public String keyPass = "";
        public long validityDays = 365L * 25L;
        @NonNull public String commonName = "MP Manager";
        @Nullable public String organizationUnit;
        @Nullable public String organizationName;
        @Nullable public String localityName;
        @Nullable public String stateName;
        @Nullable public String country;
        @Nullable public File jksFile;
        @Nullable public File bksFile;
        @Nullable public File pk8File;
        @Nullable public File pemFile;
    }

    private BouncyCastleKeystoreGenerator() {
    }

    public static void ensureProviderRegistered() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BC_PROVIDER);
        }
    }

    @NonNull
    public static Provider bcProvider() {
        return BC_PROVIDER;
    }

    /** Use the bundled implementations even when Android already has a stripped-down BC provider. */
    @NonNull
    public static KeyStore newKeyStore(@NonNull String type) throws KeyStoreException {
        if ("JKS".equals(type)) {
            return KeyStore.getInstance(type, JKS_PROVIDER);
        }
        if ("BKS".equals(type) || "PKCS12".equals(type)) {
            return KeyStore.getInstance(type, BC_PROVIDER);
        }
        return KeyStore.getInstance(type);
    }

    public static int validateRsaKeySize(int requestedBits) {
        if (requestedBits == 2048 || requestedBits == 4096) {
            return requestedBits;
        }
        throw new IllegalArgumentException("Unsupported RSA key size: " + requestedBits + " (expected 2048 or 4096)");
    }

    @NonNull
    public static X509Certificate generate(@NonNull GenerationRequest req) throws Exception {
        ensureProviderRegistered();
        int keySize = validateRsaKeySize(req.keySize);
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(keySize, new SecureRandom());
        KeyPair pair = kpg.generateKeyPair();

        X500Name subject = buildSubjectName(req);
        Date notBefore = new Date();
        long durationMs = Math.max(1L, req.validityDays) * 24L * 3600L * 1000L;
        Date notAfter = new Date(notBefore.getTime() + durationMs);
        X509Certificate cert = buildSelfSignedX509Certificate(pair, subject, notBefore, notAfter);

        if (req.pk8File != null && req.pemFile != null) {
            writePk8AndPem(req.pk8File, req.pemFile, pair.getPrivate(), cert);
        }
        if (req.jksFile != null) {
            writeKeyStore(req.jksFile, "JKS", null, pair.getPrivate(), cert,
                    req.alias, req.storePass.toCharArray(), req.keyPass.toCharArray());
        }
        if (req.bksFile != null) {
            writeKeyStore(req.bksFile, "BKS", BC_PROVIDER, pair.getPrivate(), cert,
                    req.alias, req.storePass.toCharArray(), req.keyPass.toCharArray());
        }
        return cert;
    }

    @NonNull
    public static X509Certificate buildSelfSignedX509Certificate(@NonNull KeyPair pair,
                                                                 @NonNull X500Name subject,
                                                                 @NonNull Date notBefore,
                                                                 @NonNull Date notAfter) throws Exception {
        AlgorithmIdentifier sigAlgId = new AlgorithmIdentifier(
                PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE);
        SubjectPublicKeyInfo spki = SubjectPublicKeyInfo.getInstance(pair.getPublic().getEncoded());
        BigInteger serial = new BigInteger(63, new SecureRandom()).abs().add(BigInteger.ONE);

        V3TBSCertificateGenerator tbsGen = new V3TBSCertificateGenerator();
        tbsGen.setSerialNumber(new ASN1Integer(serial));
        tbsGen.setSignature(sigAlgId);
        tbsGen.setIssuer(subject);
        tbsGen.setStartDate(new Time(notBefore));
        tbsGen.setEndDate(new Time(notAfter));
        tbsGen.setSubject(subject);
        tbsGen.setSubjectPublicKeyInfo(spki);

        TBSCertificate tbsCert = tbsGen.generateTBSCertificate();
        byte[] tbsBytes = tbsCert.getEncoded();

        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(pair.getPrivate());
        signature.update(tbsBytes);
        byte[] sigBytes = signature.sign();

        ASN1EncodableVector certVec = new ASN1EncodableVector();
        certVec.add(tbsCert);
        certVec.add(sigAlgId);
        certVec.add(new DERBitString(sigBytes));

        byte[] derCert = new DERSequence(certVec).getEncoded();
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new ByteArrayInputStream(derCert));
    }

    public static void writePk8AndPem(@NonNull File pk8File,
                                      @NonNull File pemFile,
                                      @NonNull PrivateKey privateKey,
                                      @NonNull X509Certificate cert) throws Exception {
        ensureParent(pk8File);
        ensureParent(pemFile);
        try (OutputStream out = new FileOutputStream(pk8File)) {
            out.write(privateKey.getEncoded());
        }
        // java.util.Base64 requires API 26; the app supports Android 6 (API 23).
        String b64 = org.bouncycastle.util.encoders.Base64.toBase64String(cert.getEncoded());
        StringBuilder pem = new StringBuilder("-----BEGIN CERTIFICATE-----\n");
        for (int i = 0; i < b64.length(); i += 64) {
            pem.append(b64, i, Math.min(i + 64, b64.length())).append('\n');
        }
        pem.append("-----END CERTIFICATE-----\n");
        try (OutputStream out = new FileOutputStream(pemFile)) {
            out.write(pem.toString().getBytes(StandardCharsets.US_ASCII));
        }
    }

    public static void writeKeyStore(@NonNull File outFile,
                                     @NonNull String storeType,
                                     @Nullable Provider provider,
                                     @NonNull PrivateKey privateKey,
                                     @NonNull X509Certificate cert,
                                     @NonNull String alias,
                                     @NonNull char[] storePass,
                                     @NonNull char[] keyPass) throws Exception {
        ensureParent(outFile);
        KeyStore ks = provider != null
                ? KeyStore.getInstance(storeType, provider)
                : newKeyStore(storeType);
        if (outFile.exists() && outFile.length() > 0) {
            try (InputStream in = new FileInputStream(outFile)) {
                ks.load(in, storePass);
            }
        } else {
            ks.load(null, storePass);
        }
        ks.setKeyEntry(alias, privateKey, keyPass, new Certificate[]{cert});
        try (OutputStream out = new FileOutputStream(outFile)) {
            ks.store(out, storePass);
        }
    }

    public static boolean verifyKeystorePassword(@NonNull File keyFile, @NonNull String password) {
        return verifyKeystorePassword(keyFile, password, password);
    }

    public static boolean verifyKeystorePassword(@NonNull File keyFile,
                                                  @NonNull String storePassword,
                                                  @NonNull String keyPassword) {
        if (!keyFile.isFile()) return false;
        String[] types = {"PKCS12", "JKS", "BKS"};
        for (String type : types) {
            try (InputStream is = new FileInputStream(keyFile)) {
                KeyStore ks = newKeyStore(type);
                ks.load(is, storePassword.toCharArray());
                readPrivateKeyEntry(ks, keyPassword.toCharArray());
                return true;
            } catch (Exception ignored) {
            }
            try (InputStream is = new FileInputStream(keyFile)) {
                KeyStore ks = KeyStore.getInstance(type);
                ks.load(is, storePassword.toCharArray());
                readPrivateKeyEntry(ks, keyPassword.toCharArray());
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** A readable store or trusted certificate alone cannot be used to sign an APK. */
    @NonNull
    public static KeyStore.PrivateKeyEntry readPrivateKeyEntry(@NonNull KeyStore keyStore,
                                                               @NonNull char[] keyPassword) throws Exception {
        Exception lastError = null;
        Enumeration<String> aliases = keyStore.aliases();
        while (aliases.hasMoreElements()) {
            String alias = aliases.nextElement();
            if (!keyStore.isKeyEntry(alias)) continue;
            try {
                Key key = keyStore.getKey(alias, keyPassword);
                Certificate[] chain = keyStore.getCertificateChain(alias);
                if (key instanceof PrivateKey && chain != null && chain.length > 0
                        && chain[0] instanceof X509Certificate) {
                    return new KeyStore.PrivateKeyEntry((PrivateKey) key, chain);
                }
            } catch (Exception e) {
                lastError = e;
            }
        }
        throw new KeyStoreException("No private signing key could be unlocked", lastError);
    }

    /**
     * Reads one named private-key entry. An unknown alias is an error rather
     * than a silent fallback to another key, because signing with the wrong
     * key is worse than failing.
     */
    @NonNull
    public static KeyStore.PrivateKeyEntry readPrivateKeyEntry(@NonNull KeyStore keyStore,
                                                               @NonNull char[] keyPassword,
                                                               @Nullable String alias)
            throws Exception {
        if (alias == null || alias.trim().isEmpty()) {
            return readPrivateKeyEntry(keyStore, keyPassword);
        }
        if (!keyStore.containsAlias(alias) || !keyStore.isKeyEntry(alias)) {
            throw new KeyStoreException("No signing key entry for alias " + alias);
        }
        Key key = keyStore.getKey(alias, keyPassword);
        Certificate[] chain = keyStore.getCertificateChain(alias);
        if (!(key instanceof PrivateKey) || chain == null || chain.length == 0
                || !(chain[0] instanceof X509Certificate)) {
            throw new KeyStoreException("Alias " + alias + " has no private key and certificate");
        }
        return new KeyStore.PrivateKeyEntry((PrivateKey) key, chain);
    }

    @NonNull
    private static X500Name buildSubjectName(@NonNull GenerationRequest req) {
        StringBuilder sb = new StringBuilder();
        appendRdn(sb, "CN", req.commonName);
        appendRdn(sb, "OU", req.organizationUnit);
        appendRdn(sb, "O", req.organizationName);
        appendRdn(sb, "L", req.localityName);
        appendRdn(sb, "ST", req.stateName);
        appendRdn(sb, "C", req.country);
        return new X500Name(sb.toString());
    }

    private static void appendRdn(@NonNull StringBuilder sb, @NonNull String key, @Nullable String value) {
        if (value == null || value.trim().isEmpty()) return;
        if (sb.length() > 0) sb.append(", ");
        sb.append(key).append('=').append(escapeRdn(value.trim()));
    }

    @NonNull
    private static String escapeRdn(@NonNull String val) {
        return val.replace("\\", "\\\\").replace(",", "\\,").replace("+", "\\+").replace("=", "\\=");
    }

    private static void ensureParent(@NonNull File file) throws IOException {
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Unable to create parent directory: " + parent);
        }
    }
}
