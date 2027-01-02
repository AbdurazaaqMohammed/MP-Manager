package io.github.abdu.util.security;

import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import org.bouncycastle.util.encoders.Base64;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.X509Certificate;

import mt.signature.generate.BouncyCastleKeystoreGenerator;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.security.SigningMaterialIO;

/** Shared per-method isolated fixtures for signing-material JUnit tests. */
abstract class SigningMaterialTestBase {
    protected static final char[] STORE_PASS = "storepass".toCharArray();
    protected static final char[] EXPORT_PASS = "exportpass".toCharArray();

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    static {
        BouncyCastleKeystoreGenerator.ensureProviderRegistered();
        if (java.security.Security.getProvider(org.bouncycastle.jce.provider.BouncyCastleProvider.PROVIDER_NAME) == null) {
            java.security.Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider());
        }
    }

    protected File generate(String type, String alias, String commonName) throws Exception {
        File file = new File(folder.getRoot(), commonName.replace(' ', '_') + "." + type.toLowerCase());
        BouncyCastleKeystoreGenerator.GenerationRequest request =
                new BouncyCastleKeystoreGenerator.GenerationRequest();
        request.alias = alias;
        request.storePass = new String(STORE_PASS);
        request.keyPass = new String(STORE_PASS);
        request.commonName = commonName;
        if ("JKS".equals(type)) request.jksFile = file;
        else request.bksFile = file;
        BouncyCastleKeystoreGenerator.generate(request);
        return file;
    }

    protected KeyStore openPkcs12(File file, char[] pass) throws Exception {
        KeyStore store = BouncyCastleKeystoreGenerator.newKeyStore("PKCS12");
        try (InputStream in = new FileInputStream(file)) {
            store.load(in, pass);
        }
        return store;
    }

    protected static void writePemFixture(File file, String label, byte[] der) throws Exception {
        Files.writeString(file.toPath(), "-----BEGIN " + label + "-----\n"
                + Base64.toBase64String(der) + "\n-----END " + label + "-----\n",
                StandardCharsets.US_ASCII);
    }

    protected void assertSigningIdentity(KeyStore.PrivateKeyEntry original,
                                         SigningMaterialIO.Imported imported) throws Exception {
        KeyStore store = openPkcs12(imported.keystore(), EXPORT_PASS);
        PrivateKey key = (PrivateKey) store.getKey(imported.alias(), EXPORT_PASS);
        X509Certificate cert = (X509Certificate) store.getCertificate(imported.alias());
        assertNotNull(key);
        assertArrayEquals(original.getPrivateKey().getEncoded(), key.getEncoded());
        assertArrayEquals(original.getCertificate().getEncoded(), cert.getEncoded());

        byte[] data = "signing-material".getBytes(StandardCharsets.UTF_8);
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key);
        signer.update(data);
        byte[] signature = signer.sign();
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(original.getCertificate().getPublicKey());
        verifier.update(data);
        assertTrue(verifier.verify(signature));
    }
}
