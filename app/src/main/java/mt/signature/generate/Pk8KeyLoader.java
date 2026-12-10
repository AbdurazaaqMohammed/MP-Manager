package mt.signature.generate;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1ObjectIdentifier;
import org.bouncycastle.asn1.ASN1OctetString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.EncryptedPrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.EncryptionScheme;
import org.bouncycastle.asn1.pkcs.KeyDerivationFunc;
import org.bouncycastle.asn1.pkcs.PBES2Parameters;
import org.bouncycastle.asn1.pkcs.PBKDF2Params;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.RSAPrivateKey;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.util.encoders.Base64;
import org.bouncycastle.util.encoders.Hex;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pure-Java loader for {@code .pk8} (PKCS#8 DER, plain or PBES2/PBES1 AES-encrypted)
 * and {@code .pem} ({@code PRIVATE KEY}, {@code ENCRYPTED PRIVATE KEY}, and PKCS#1
 * {@code RSA PRIVATE KEY} with or without legacy OpenSSL {@code DEK-Info} encryption).
 */
public final class Pk8KeyLoader {

    public static final int MAX_KEY_FILE_BYTES = 512 * 1024;

    public static final Pattern PRIVATE_KEY_PEM =
            Pattern.compile("-----BEGIN PRIVATE KEY-----([\\s\\S]*?)-----END PRIVATE KEY-----");
    public static final Pattern ENCRYPTED_PRIVATE_KEY_PEM =
            Pattern.compile("-----BEGIN ENCRYPTED PRIVATE KEY-----([\\s\\S]*?)-----END ENCRYPTED PRIVATE KEY-----");
    public static final Pattern RSA_PRIVATE_KEY_PEM =
            Pattern.compile("-----BEGIN RSA PRIVATE KEY-----([\\s\\S]*?)-----END RSA PRIVATE KEY-----");
    public static final Pattern CERTIFICATE_PEM =
            Pattern.compile("-----BEGIN CERTIFICATE-----([\\s\\S]*?)-----END CERTIFICATE-----");

    private static final Pattern DEK_INFO_PATTERN =
            Pattern.compile("DEK-Info:\\s*([A-Za-z0-9-]+)\\s*,\\s*([0-9A-Fa-f]+)", Pattern.CASE_INSENSITIVE);
    private static final String[] KEY_ALGORITHMS = {"RSA", "EC", "DSA"};

    private static final class CipherSpec {
        final String transformation;
        final String keyAlgorithm;
        final int defaultKeyBits;

        CipherSpec(String transformation, String keyAlgorithm, int defaultKeyBits) {
            this.transformation = transformation;
            this.keyAlgorithm = keyAlgorithm;
            this.defaultKeyBits = defaultKeyBits;
        }
    }

    private Pk8KeyLoader() {
    }

    public static boolean isPemEncoded(@Nullable byte[] bytes) {
        if (bytes == null || bytes.length == 0) return false;
        return new String(bytes, StandardCharsets.US_ASCII).contains("-----BEGIN");
    }

    @Nullable
    public static byte[] extractPemBlock(@Nullable byte[] bytes, @NonNull Pattern pattern) {
        if (bytes == null || bytes.length == 0) return null;
        Matcher matcher = pattern.matcher(new String(bytes, StandardCharsets.US_ASCII));
        if (!matcher.find()) return null;
        String clean = matcher.group(1).replaceAll("\\s", "");
        if (clean.isEmpty()) return null;
        return Base64.decode(clean);
    }

    public static boolean hasPrivateKey(@Nullable byte[] bytes) {
        if (bytes == null || bytes.length == 0) return false;
        if (isPemEncoded(bytes)) {
            String ascii = new String(bytes, StandardCharsets.US_ASCII);
            return PRIVATE_KEY_PEM.matcher(ascii).find()
                    || ENCRYPTED_PRIVATE_KEY_PEM.matcher(ascii).find()
                    || RSA_PRIVATE_KEY_PEM.matcher(ascii).find();
        }
        try {
            if (parseUnencryptedPkcs8(bytes) != null) return true;
        } catch (Exception ignored) {
        }
        try {
            EncryptedPrivateKeyInfo epki = EncryptedPrivateKeyInfo.getInstance(bytes);
            return epki != null && epki.getEncryptionAlgorithm() != null && epki.getEncryptedData() != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean hasCertificate(@Nullable byte[] bytes) {
        return extractPemBlock(bytes, CERTIFICATE_PEM) != null;
    }

    @Nullable
    public static byte[] extractCertificateDer(@Nullable byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        return isPemEncoded(bytes) ? extractPemBlock(bytes, CERTIFICATE_PEM) : bytes;
    }

    public static boolean isEncrypted(@Nullable byte[] bytes) {
        if (bytes == null || bytes.length == 0) return false;
        if (isPemEncoded(bytes)) {
            String ascii = new String(bytes, StandardCharsets.US_ASCII);
            if (ENCRYPTED_PRIVATE_KEY_PEM.matcher(ascii).find()) {
                return true;
            }
            Matcher rsa = RSA_PRIVATE_KEY_PEM.matcher(ascii);
            if (rsa.find()) {
                String body = rsa.group(1);
                String upper = body.toUpperCase(Locale.ROOT);
                return upper.contains("PROC-TYPE: 4,ENCRYPTED") || DEK_INFO_PATTERN.matcher(body).find();
            }
            return false;
        }
        try {
            if (parseUnencryptedPkcs8(bytes) != null) return false;
        } catch (Exception ignored) {
        }
        try {
            EncryptedPrivateKeyInfo epki = EncryptedPrivateKeyInfo.getInstance(bytes);
            byte[] data = epki != null ? epki.getEncryptedData() : null;
            return epki != null && epki.getEncryptionAlgorithm() != null && data != null && data.length > 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    @NonNull
    public static PrivateKey loadPrivateKey(@NonNull byte[] bytes, @Nullable char[] password) throws Exception {
        if (bytes.length == 0) {
            throw new InvalidKeySpecException("Empty private key");
        }
        if (isPemEncoded(bytes)) {
            byte[] encryptedPkcs8 = extractPemBlock(bytes, ENCRYPTED_PRIVATE_KEY_PEM);
            if (encryptedPkcs8 != null) {
                return parseUnencryptedPkcs8OrThrow(decryptPkcs8(encryptedPkcs8, password));
            }
            byte[] plainPkcs8 = extractPemBlock(bytes, PRIVATE_KEY_PEM);
            if (plainPkcs8 != null) {
                return parseUnencryptedPkcs8OrThrow(plainPkcs8);
            }
            Matcher rsa = RSA_PRIVATE_KEY_PEM.matcher(new String(bytes, StandardCharsets.US_ASCII));
            if (rsa.find()) {
                return loadPkcs1RsaPem(rsa.group(1), password);
            }
            throw new InvalidKeySpecException("No PRIVATE KEY found");
        }

        PrivateKey plain = parseUnencryptedPkcs8(bytes);
        if (plain != null) {
            return plain;
        }
        byte[] decrypted = decryptPkcs8(bytes, password);
        return parseUnencryptedPkcs8OrThrow(decrypted);
    }

    public static boolean verifyPassword(@Nullable File keyFile, @Nullable String password) {
        if (keyFile == null || !keyFile.isFile() || keyFile.length() <= 0 || keyFile.length() > MAX_KEY_FILE_BYTES) {
            return false;
        }
        try {
            byte[] bytes = readAllBytes(keyFile, MAX_KEY_FILE_BYTES);
            char[] pass = password == null ? new char[0] : password.toCharArray();
            loadPrivateKey(bytes, pass);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    @NonNull
    public static byte[] readAllBytes(@NonNull File file, int maxBytes) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > maxBytes) {
                    throw new IOException("Key file exceeds maximum supported size (" + maxBytes + " bytes): " + file.getName());
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
    }

    @NonNull
    private static PrivateKey loadPkcs1RsaPem(@NonNull String body, @Nullable char[] password) throws Exception {
        Matcher dekMatcher = DEK_INFO_PATTERN.matcher(body);
        byte[] pkcs1Der;
        if (dekMatcher.find()) {
            String cipherName = dekMatcher.group(1).toUpperCase(Locale.ROOT);
            byte[] iv = Hex.decode(dekMatcher.group(2));
            StringBuilder b64 = new StringBuilder();
            for (String line : body.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.contains(":")) continue;
                b64.append(trimmed);
            }
            byte[] encrypted = Base64.decode(b64.toString());
            pkcs1Der = decryptOpenSslLegacyPem(cipherName, iv, encrypted, password);
        } else {
            pkcs1Der = Base64.decode(body.replaceAll("\\s", ""));
        }
        return parsePkcs1RsaDer(pkcs1Der);
    }

    @NonNull
    private static PrivateKey parsePkcs1RsaDer(@NonNull byte[] pkcs1Der) throws Exception {
        PrivateKeyInfo info = new PrivateKeyInfo(
                new AlgorithmIdentifier(PKCSObjectIdentifiers.rsaEncryption, DERNull.INSTANCE),
                RSAPrivateKey.getInstance(pkcs1Der));
        return parseUnencryptedPkcs8OrThrow(info.getEncoded());
    }

    @NonNull
    private static byte[] decryptOpenSslLegacyPem(@NonNull String cipherName,
                                                  @NonNull byte[] iv,
                                                  @NonNull byte[] encrypted,
                                                  @Nullable char[] password) throws Exception {
        if (password == null || password.length == 0) {
            throw new InvalidKeySpecException("Password required for encrypted private key");
        }
        CipherSpec spec = mapLegacyOpenSslCipher(cipherName);
        if (iv.length < 8) {
            throw new GeneralSecurityException("Invalid DEK-Info IV length: " + iv.length);
        }
        byte[] salt = Arrays.copyOf(iv, 8);
        byte[] keyBytes = evpBytesToKey(password, salt, spec.defaultKeyBits / 8);
        Cipher cipher = Cipher.getInstance(spec.transformation, BouncyCastleKeystoreGenerator.bcProvider());
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyBytes, spec.keyAlgorithm), new IvParameterSpec(iv));
        return cipher.doFinal(encrypted);
    }

    /**
     * OpenSSL EVP_BytesToKey(MD5, salt = first 8 bytes of IV, count = 1) for legacy
     * {@code Proc-Type: 4,ENCRYPTED} PEM keys.
     */
    @NonNull
    private static byte[] evpBytesToKey(@NonNull char[] password,
                                        @NonNull byte[] salt,
                                        int keyLen) throws GeneralSecurityException {
        byte[] passBytes = new String(password).getBytes(StandardCharsets.UTF_8);
        MessageDigest md5 = MessageDigest.getInstance("MD5");
        byte[] key = new byte[keyLen];
        byte[] prevDigest = null;
        int offset = 0;
        while (offset < keyLen) {
            md5.reset();
            if (prevDigest != null) {
                md5.update(prevDigest);
            }
            md5.update(passBytes);
            md5.update(salt);
            prevDigest = md5.digest();
            int copyLen = Math.min(prevDigest.length, keyLen - offset);
            System.arraycopy(prevDigest, 0, key, offset, copyLen);
            offset += copyLen;
        }
        Arrays.fill(passBytes, (byte) 0);
        return key;
    }

    @NonNull
    private static byte[] decryptPkcs8(@NonNull byte[] der, @Nullable char[] password) throws Exception {
        if (password == null || password.length == 0) {
            throw new InvalidKeySpecException("Password required for encrypted private key");
        }
        EncryptedPrivateKeyInfo epki = EncryptedPrivateKeyInfo.getInstance(der);
        if (epki == null || epki.getEncryptionAlgorithm() == null) {
            throw new InvalidKeySpecException("Invalid EncryptedPrivateKeyInfo");
        }
        AlgorithmIdentifier algId = epki.getEncryptionAlgorithm();
        Provider bc = BouncyCastleKeystoreGenerator.bcProvider();

        if (PKCSObjectIdentifiers.id_PBES2.equals(algId.getAlgorithm())) {
            PBES2Parameters pbes2 = PBES2Parameters.getInstance(algId.getParameters());
            KeyDerivationFunc kdfFunc = pbes2.getKeyDerivationFunc();
            EncryptionScheme encScheme = pbes2.getEncryptionScheme();
            if (!PKCSObjectIdentifiers.id_PBKDF2.equals(kdfFunc.getAlgorithm())) {
                throw new GeneralSecurityException("Unsupported PBES2 KDF: " + kdfFunc.getAlgorithm());
            }
            PBKDF2Params kdf = PBKDF2Params.getInstance(kdfFunc.getParameters());
            CipherSpec spec = mapPbes2Cipher(encScheme.getAlgorithm());
            String prfName = mapPbkdf2Prf(kdf.getPrf());
            int iterations = kdf.getIterationCount().intValue();
            if (iterations <= 0) {
                throw new GeneralSecurityException("Invalid PBKDF2 iteration count: " + iterations);
            }
            int keyBits = kdf.getKeyLength() != null
                    ? kdf.getKeyLength().intValue() * 8
                    : spec.defaultKeyBits;
            byte[] derivedKey = SecretKeyFactory.getInstance(prfName, bc)
                    .generateSecret(new PBEKeySpec(password, kdf.getSalt(), iterations, keyBits))
                    .getEncoded();
            byte[] iv = ASN1OctetString.getInstance(encScheme.getParameters()).getOctets();
            Cipher cipher = Cipher.getInstance(spec.transformation, bc);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(derivedKey, spec.keyAlgorithm), new IvParameterSpec(iv));
            return cipher.doFinal(epki.getEncryptedData());
        }

        String algOid = algId.getAlgorithm().getId();
        AlgorithmParameters params = AlgorithmParameters.getInstance(algOid, bc);
        ASN1Encodable asn1Params = algId.getParameters();
        if (asn1Params != null) {
            params.init(asn1Params.toASN1Primitive().getEncoded());
        }
        SecretKey pbeKey = SecretKeyFactory.getInstance(algOid, bc).generateSecret(new PBEKeySpec(password));
        Cipher cipher = Cipher.getInstance(algOid, bc);
        cipher.init(Cipher.DECRYPT_MODE, pbeKey, params);
        return cipher.doFinal(epki.getEncryptedData());
    }

    @NonNull
    private static CipherSpec mapPbes2Cipher(@NonNull ASN1ObjectIdentifier oid) throws GeneralSecurityException {
        if (NISTObjectIdentifiers.id_aes128_CBC.equals(oid)) {
            return new CipherSpec("AES/CBC/PKCS5Padding", "AES", 128);
        }
        if (NISTObjectIdentifiers.id_aes192_CBC.equals(oid)) {
            return new CipherSpec("AES/CBC/PKCS5Padding", "AES", 192);
        }
        if (NISTObjectIdentifiers.id_aes256_CBC.equals(oid)) {
            return new CipherSpec("AES/CBC/PKCS5Padding", "AES", 256);
        }
        if (PKCSObjectIdentifiers.des_EDE3_CBC.equals(oid)) {
            return new CipherSpec("DESede/CBC/PKCS5Padding", "DESede", 192);
        }
        // OIW desCBC (1.3.14.3.2.7); avoids BC 1.8x relocated internal oiw package
        if ("1.3.14.3.2.7".equals(oid.getId())) {
            return new CipherSpec("DES/CBC/PKCS5Padding", "DES", 64);
        }
        throw new GeneralSecurityException("Unsupported PBES2 cipher OID: " + oid.getId());
    }

    @NonNull
    private static CipherSpec mapLegacyOpenSslCipher(@NonNull String name) throws GeneralSecurityException {
        switch (name) {
            case "AES-128-CBC":
                return new CipherSpec("AES/CBC/PKCS5Padding", "AES", 128);
            case "AES-192-CBC":
                return new CipherSpec("AES/CBC/PKCS5Padding", "AES", 192);
            case "AES-256-CBC":
                return new CipherSpec("AES/CBC/PKCS5Padding", "AES", 256);
            case "DES-EDE3-CBC":
                return new CipherSpec("DESede/CBC/PKCS5Padding", "DESede", 192);
            case "DES-CBC":
                return new CipherSpec("DES/CBC/PKCS5Padding", "DES", 64);
            default:
                throw new GeneralSecurityException("Unsupported PEM cipher: " + name);
        }
    }

    @NonNull
    private static String mapPbkdf2Prf(@Nullable AlgorithmIdentifier prf) throws GeneralSecurityException {
        if (prf == null || PKCSObjectIdentifiers.id_hmacWithSHA1.equals(prf.getAlgorithm())) {
            return "PBKDF2WithHmacSHA1";
        }
        ASN1ObjectIdentifier oid = prf.getAlgorithm();
        if (PKCSObjectIdentifiers.id_hmacWithSHA224.equals(oid)) return "PBKDF2WithHmacSHA224";
        if (PKCSObjectIdentifiers.id_hmacWithSHA256.equals(oid)) return "PBKDF2WithHmacSHA256";
        if (PKCSObjectIdentifiers.id_hmacWithSHA384.equals(oid)) return "PBKDF2WithHmacSHA384";
        if (PKCSObjectIdentifiers.id_hmacWithSHA512.equals(oid)) return "PBKDF2WithHmacSHA512";
        throw new GeneralSecurityException("Unsupported PBKDF2 PRF OID: " + oid.getId());
    }

    @Nullable
    private static PrivateKey parseUnencryptedPkcs8(@NonNull byte[] keyBytes) {
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(keyBytes);
        Provider bc = BouncyCastleKeystoreGenerator.bcProvider();
        for (String algorithm : KEY_ALGORITHMS) {
            try {
                return KeyFactory.getInstance(algorithm).generatePrivate(spec);
            } catch (Exception ignored) {
            }
            try {
                return KeyFactory.getInstance(algorithm, bc).generatePrivate(spec);
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    @NonNull
    private static PrivateKey parseUnencryptedPkcs8OrThrow(@NonNull byte[] keyBytes) throws InvalidKeySpecException {
        PrivateKey key = parseUnencryptedPkcs8(keyBytes);
        if (key == null) {
            throw new InvalidKeySpecException("Unsupported PKCS#8 private key format");
        }
        return key;
    }
}
