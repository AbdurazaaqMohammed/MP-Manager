package io.github.abdurazaaqmohammed.domain.network.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;
import io.github.abdu.domain.network.common.SftpHostKeys;

public class SftpHostKeysTest {

    @Test
    public void canonical_sha256_and_empty_inputs() {
        String body = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
        assertEquals("SHA256:" + body, SftpHostKeys.fingerprintOf("SHA256:" + body));
        assertEquals("SHA256:" + body, SftpHostKeys.fingerprintOf("SHA256:" + body + "="));
        assertEquals("", SftpHostKeys.fingerprintOf(null));
        assertEquals("", SftpHostKeys.fingerprintOf("   "));
    }

    @Test
    public void md5_lowercase_and_rejects() {
        assertEquals("MD5:aa:bb:cc:dd:ee:ff:00:11:22:33:44:55:66:77:88:99",
                SftpHostKeys.fingerprintOf("MD5:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"));
        for (String bad : new String[]{"SHA256:short", "MD5:zz:00", "plain", "SHA1:aa"}) {
            try {
                SftpHostKeys.fingerprintOf(bad);
                fail("expected reject: " + bad);
            } catch (IllegalArgumentException expected) {
                // target contract
            }
        }
    }
}