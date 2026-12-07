package mt.signature.generate;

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
import java.security.PrivateKey;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Security;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Date;

/**
 * Pure-Java BouncyCastle RSA (2048/4096-bit) keystore and X.509 v3 certificate generator
 * supporting {@code .jks}, {@code .bks}, and {@code .pk8} + {@code .x509.pem} outputs.
 */
public final class BouncyCastleKeystoreGenerator {

    private static final Provider BC_PROVIDER = new BouncyCastleProvider();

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
        String b64 = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(cert.getEncoded());
        String pem = "-----BEGIN CERTIFICATE-----\n" + b64 + "\n-----END CERTIFICATE-----\n";
        try (OutputStream out = new FileOutputStream(pemFile)) {
            out.write(pem.getBytes(StandardCharsets.US_ASCII));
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
                : KeyStore.getInstance(storeType);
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
        ensureProviderRegistered();
        char[] chars = password.toCharArray();
        String[] types = {"PKCS12", "JKS", "BKS"};
        for (String type : types) {
            try (InputStream is = new FileInputStream(keyFile)) {
                KeyStore ks = "BKS".equals(type)
                        ? KeyStore.getInstance(type, BC_PROVIDER)
                        : KeyStore.getInstance(type);
                ks.load(is, chars);
                if (ks.aliases().hasMoreElements()) {
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        return false;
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
