package io.github.abdurazaaqmohammed.privilege.adb;

import static org.junit.Assert.assertArrayEquals;

import org.junit.Test;

import java.security.cert.X509Certificate;

public class AdbIdentityTest {

    @Test
    public void certificateIsSelfSignedAndSurvivesStorage() throws Exception {
        AdbIdentity created = AdbIdentity.create("MP Manager");
        X509Certificate certificate = (X509Certificate) created.certificate;
        certificate.verify(certificate.getPublicKey());
        certificate.checkValidity();

        AdbIdentity loaded = AdbIdentity.decode(
                created.key.getEncoded(), created.certificate.getEncoded());
        assertArrayEquals(created.key.getEncoded(), loaded.key.getEncoded());
        assertArrayEquals(created.certificate.getEncoded(), loaded.certificate.getEncoded());
    }
}
