package mt.signature.generate;

import org.bouncycastle.asn1.ASN1EncodableVector;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.DEROctetString;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.nist.NISTObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.EncryptedPrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.EncryptionScheme;
import org.bouncycastle.asn1.pkcs.KeyDerivationFunc;
import org.bouncycastle.asn1.pkcs.PBES2Parameters;
import org.bouncycastle.asn1.pkcs.PBKDF2Params;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.util.encoders.Base64;
import org.bouncycastle.util.encoders.Hex;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class Pk8KeyLoaderTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private static KeyPair generateRsaPair() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048, new SecureRandom());
        return kpg.generateKeyPair();
    }

    private static byte[] wrapPem(String type, String headerLines, byte[] der) {
        String b64 = Base64.toBase64String(der);
        StringBuilder sb = new StringBuilder("-----BEGIN ").append(type).append("-----\n");
        if (headerLines != null) {
            sb.append(headerLines);
        }
        for (int i = 0; i < b64.length(); i += 64) {
            sb.append(b64, i, Math.min(i + 64, b64.length())).append('\n');
        }
        sb.append("-----END ").append(type).append("-----\n");
        return sb.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] encryptPbes2(byte[] pkcs8Der,
                                       char[] password,
                                       org.bouncycastle.asn1.ASN1ObjectIdentifier cipherOid,
                                       String prfAlg,
                                       org.bouncycastle.asn1.ASN1ObjectIdentifier prfOid,
                                       int keyBits) throws Exception {
        Provider bc = BouncyCastleKeystoreGenerator.bcProvider();
        byte[] salt = new byte[16];
        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(salt);
        new SecureRandom().nextBytes(iv);

        int iterations = 1024;
        byte[] derivedKey = SecretKeyFactory.getInstance(prfAlg, bc)
                .generateSecret(new PBEKeySpec(password, salt, iterations, keyBits))
                .getEncoded();
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding", bc);
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(derivedKey, "AES"), new IvParameterSpec(iv));
        byte[] encrypted = cipher.doFinal(pkcs8Der);

        AlgorithmIdentifier prfAlgId = prfOid != null ? new AlgorithmIdentifier(prfOid) : null;
        ASN1EncodableVector kdfVec = new ASN1EncodableVector();
        kdfVec.add(new DEROctetString(salt));
        kdfVec.add(new ASN1Integer(iterations));
        if (prfAlgId != null) {
            kdfVec.add(prfAlgId);
        }
        PBKDF2Params kdfParams = PBKDF2Params.getInstance(new DERSequence(kdfVec));
        KeyDerivationFunc kdfFunc = new KeyDerivationFunc(PKCSObjectIdentifiers.id_PBKDF2, kdfParams);
        EncryptionScheme encScheme = new EncryptionScheme(cipherOid, new DEROctetString(iv));
        PBES2Parameters pbes2 = new PBES2Parameters(kdfFunc, encScheme);
        EncryptedPrivateKeyInfo epki = new EncryptedPrivateKeyInfo(
                new AlgorithmIdentifier(PKCSObjectIdentifiers.id_PBES2, pbes2), encrypted);
        return epki.getEncoded();
    }

    private static void assertMatchesPair(PrivateKey loaded, KeyPair pair) throws Exception {
        byte[] payload = "mp-manager-pk8-test".getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(loaded);
        s.update(payload);
        byte[] sig = s.sign();

        Signature v = Signature.getInstance("SHA256withRSA");
        v.initVerify(pair.getPublic());
        v.update(payload);
        assertTrue(v.verify(sig));
        assertArrayEquals(pair.getPrivate().getEncoded(), loaded.getEncoded());
    }

    @Test
    public void loadsPlainPk8PemAndPkcs1RsaPem() throws Exception {
        KeyPair pair = generateRsaPair();
        byte[] pkcs8 = pair.getPrivate().getEncoded();
        assertFalse(Pk8KeyLoader.isEncrypted(pkcs8));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(pkcs8, null), pair);

        byte[] pemPkcs8 = wrapPem("PRIVATE KEY", null, pkcs8);
        assertFalse(Pk8KeyLoader.isEncrypted(pemPkcs8));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(pemPkcs8, null), pair);

        byte[] pkcs1Der = PrivateKeyInfo.getInstance(pkcs8).parsePrivateKey().toASN1Primitive().getEncoded();
        byte[] pemPkcs1 = wrapPem("RSA PRIVATE KEY", null, pkcs1Der);
        assertFalse(Pk8KeyLoader.isEncrypted(pemPkcs1));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(pemPkcs1, null), pair);
    }

    @Test
    public void loadsPbes2Aes256EncryptedDerAndPem() throws Exception {
        KeyPair pair = generateRsaPair();
        char[] pass = "s3cr3t-aes256!".toCharArray();
        byte[] encDer = encryptPbes2(
                pair.getPrivate().getEncoded(),
                pass,
                NISTObjectIdentifiers.id_aes256_CBC,
                "PBKDF2WithHmacSHA256",
                PKCSObjectIdentifiers.id_hmacWithSHA256,
                256);

        assertTrue(Pk8KeyLoader.isEncrypted(encDer));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(encDer, pass), pair);

        File file = new File(tempFolder.newFolder("enc"), "encrypted.pk8");
        Files.write(file.toPath(), encDer);
        assertTrue(Pk8KeyLoader.verifyPassword(file, "s3cr3t-aes256!"));
        assertFalse(Pk8KeyLoader.verifyPassword(file, "wrong-password"));
        assertFalse(Pk8KeyLoader.verifyPassword(file, ""));

        assertThrows(InvalidKeySpecException.class, () -> Pk8KeyLoader.loadPrivateKey(encDer, null));
        assertThrows(Exception.class, () -> Pk8KeyLoader.loadPrivateKey(encDer, "wrong".toCharArray()));

        byte[] encPem = wrapPem("ENCRYPTED PRIVATE KEY", null, encDer);
        assertTrue(Pk8KeyLoader.isEncrypted(encPem));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(encPem, pass), pair);
    }

    @Test
    public void loadsPbes2Aes128Sha1EncryptedDer() throws Exception {
        KeyPair pair = generateRsaPair();
        char[] pass = "aes128-pass".toCharArray();
        byte[] encDer = encryptPbes2(
                pair.getPrivate().getEncoded(),
                pass,
                NISTObjectIdentifiers.id_aes128_CBC,
                "PBKDF2WithHmacSHA1",
                null,
                128);

        assertTrue(Pk8KeyLoader.isEncrypted(encDer));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(encDer, pass), pair);
    }

    @Test
    public void loadsLegacyOpenSslAes256Pem() throws Exception {
        KeyPair pair = generateRsaPair();
        char[] pass = "legacy-openssl-pass".toCharArray();
        byte[] pkcs1Der = PrivateKeyInfo.getInstance(pair.getPrivate().getEncoded())
                .parsePrivateKey().toASN1Primitive().getEncoded();

        byte[] iv = new byte[16];
        new SecureRandom().nextBytes(iv);
        byte[] salt = Arrays.copyOf(iv, 8);

        MessageDigest md5 = MessageDigest.getInstance("MD5");
        byte[] passBytes = new String(pass).getBytes(StandardCharsets.UTF_8);
        md5.update(passBytes);
        md5.update(salt);
        byte[] d1 = md5.digest();
        md5.reset();
        md5.update(d1);
        md5.update(passBytes);
        md5.update(salt);
        byte[] d2 = md5.digest();
        byte[] key = new byte[32];
        System.arraycopy(d1, 0, key, 0, 16);
        System.arraycopy(d2, 0, key, 16, 16);

        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding", BouncyCastleKeystoreGenerator.bcProvider());
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        byte[] encrypted = cipher.doFinal(pkcs1Der);

        String headers = "Proc-Type: 4,ENCRYPTED\nDEK-Info: AES-256-CBC,"
                + Hex.toHexString(iv).toUpperCase(java.util.Locale.ROOT) + "\n\n";
        byte[] legacyPem = wrapPem("RSA PRIVATE KEY", headers, encrypted);

        assertTrue(Pk8KeyLoader.isEncrypted(legacyPem));
        assertTrue(Pk8KeyLoader.hasPrivateKey(legacyPem));
        assertMatchesPair(Pk8KeyLoader.loadPrivateKey(legacyPem, pass), pair);
        assertThrows(Exception.class, () -> Pk8KeyLoader.loadPrivateKey(legacyPem, "bad".toCharArray()));
    }
}
