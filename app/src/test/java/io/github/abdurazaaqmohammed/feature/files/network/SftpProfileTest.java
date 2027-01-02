package io.github.abdurazaaqmohammed.feature.files.network;

import com.google.gson.Gson;

import io.github.abdu.data.network.sftp.SftpClient;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.files.network.NetworkProfile;

/** Profile-level SFTP rules; no server is contacted, so this runs in plain JVM tests. */
public class SftpProfileTest {
    private static final String VALID_PIN = "SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    private static NetworkProfile profile(String address, String username) {
        NetworkProfile profile = new NetworkProfile();
        profile.protocol = "sftp";
        profile.address = address;
        profile.username = username;
        profile.password = "secret";
        return profile;
    }

    @Test public void acceptsHostOnlyAndExplicitPort() {
        profile("sftp://files.example.com", "alice").validate();
        profile("sftp://files.example.com:2222", "alice").validate();
        profile("sftp://files.example.com/", "alice").validate();
    }

    @Test public void rejectsEmbeddedCredentialsAndPaths() {
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://alice@host", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://alice:secret@host", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host/incoming", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host?x=1", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host#frag", "alice").validate());
    }

    @Test public void rejectsBadSchemesHostsAndPorts() {
        assertThrows(IllegalArgumentException.class, () -> profile("https://host", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host:0", "alice").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host:70000", "alice").validate());
    }

    @Test public void requiresARealUsername() {
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host", "").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host", "   ").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host", null).validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host", "bad:name").validate());
        assertThrows(IllegalArgumentException.class, () -> profile("sftp://host", "bad/name").validate());
    }

    @Test public void requiresPasswordBeforeSaving() {
        NetworkProfile profile = profile("sftp://host", "alice");
        profile.password = "";
        assertThrows(IllegalArgumentException.class, profile::validate);
        profile.password = null;
        assertThrows(IllegalArgumentException.class, profile::validate);
    }

    @Test public void canonicalAddressLowercasesHostAndDropsDefaultPort() {
        assertEquals("sftp://files.example.com/", profile("sftp://FILES.Example.COM", "alice").canonicalAddress());
        assertEquals("sftp://files.example.com/", profile("sftp://files.example.com:22", "alice").canonicalAddress());
        assertEquals("sftp://files.example.com:2222/",
                profile("sftp://files.example.com:2222", "alice").canonicalAddress());
    }

    @Test public void canonicalAddressKeepsIpv6LiteralsBracketed() {
        String canonical = profile("sftp://[::1]:2222", "alice").canonicalAddress();
        assertEquals("sftp://[::1]:2222/", canonical);
        assertEquals("sftp://[::1]/", profile("sftp://[::1]", "alice").canonicalAddress());
    }

    @Test public void sftpClientRejectsInvalidConstructorArguments() {
        // Proves the same guards connect() relies on fire before any network I/O happens.
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 0, "alice", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 70000, "alice", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("", 22, "alice", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host/path", 22, "alice", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 22, "", "secret"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 22, "alice", ""));
    }

    @Test public void malformedPinnedFingerprintsAreRejectedBeforeConnecting() {
        // A corrupt stored pin must fail fast, never silently re-pin the server.
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 22, "alice", "secret", "nonsense"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 22, "alice", "secret", "SHA256:"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 22, "alice", "secret", "SHA256:a b"));
        assertThrows(IllegalArgumentException.class, () -> new SftpClient("host", 22, "alice", "secret", "MD5:zz"));
        assertThrows(IllegalArgumentException.class, () -> NetworkProfile.fingerprintOf("SHA256:abc"));
        assertThrows(IllegalArgumentException.class, () -> NetworkProfile.fingerprintOf(VALID_PIN + "=="));
        assertThrows(IllegalArgumentException.class, () -> NetworkProfile.fingerprintOf("SHA256:=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));
        assertThrows(IllegalArgumentException.class, () -> NetworkProfile.fingerprintOf("SHA256:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAB"));
    }

    @Test public void fingerprintAcceptsOpensshAndLegacyForms() {
        String sha = VALID_PIN;
        assertEquals(sha, NetworkProfile.fingerprintOf(sha));
        // OpenSSH prints SHA-256 host-key fingerprints without base64 padding.
        assertEquals(sha, NetworkProfile.fingerprintOf(sha + "="));
        assertEquals("", NetworkProfile.fingerprintOf(""));
        assertEquals("", NetworkProfile.fingerprintOf(null));
        assertEquals("MD5:aa:bb:cc:dd:ee:ff:00:11:22:33:44:55:66:77:88:99",
                NetworkProfile.fingerprintOf("MD5:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"));
    }

    @Test public void pinnedFingerprintIsEmptyUntilSetAndValidatedWhenSet() {
        NetworkProfile profile = profile("sftp://host", "alice");
        assertEquals("", profile.pinnedFingerprint());
        profile.hostKeyFingerprint = "  " + VALID_PIN + "  ";
        assertEquals(VALID_PIN, profile.pinnedFingerprint());
        profile.hostKeyFingerprint = "garbage";
        assertThrows(IllegalArgumentException.class, profile::validate);
    }

    @Test public void hostKeyPinSurvivesGsonRoundTrip() {
        NetworkProfile profile = profile("sftp://host:2222", "alice");
        profile.name = "nas";
        profile.hostKeyFingerprint = VALID_PIN;
        String json = new com.google.gson.Gson().toJson(profile);
        NetworkProfile restored = new com.google.gson.Gson().fromJson(json, NetworkProfile.class);
        assertEquals(VALID_PIN, restored.hostKeyFingerprint);
        assertEquals(profile.pinId(), restored.pinId());
        assertEquals(profile.canonicalAddress(), restored.canonicalAddress());
        // A profile saved before pinning existed must still load, with no key.
        NetworkProfile legacy = new com.google.gson.Gson().fromJson("{\"protocol\":\"sftp\",\"address\":\"sftp://host\",\"username\":\"alice\",\"password\":\"secret\"}", NetworkProfile.class);
        assertEquals("", legacy.pinnedFingerprint());
        legacy.validate();
    }

    @Test public void sameEndpointIgnoresNameAndPasswordOnly() {
        NetworkProfile first = profile("sftp://HOST", "alice");
        first.name = "one";
        NetworkProfile renamed = profile("sftp://host:22", "alice");
        renamed.name = "two";
        renamed.password = "different";
        assertTrue(first.sameEndpoint(renamed));
        NetworkProfile otherUser = profile("sftp://host", "bob");
        assertFalse(first.sameEndpoint(otherUser));
        NetworkProfile otherHost = profile("sftp://elsewhere", "alice");
        assertFalse(first.sameEndpoint(otherHost));
        assertFalse(first.sameEndpoint(null));
    }

    // --- private-key authentication ------------------------------------------------------

    private static final String SAMPLE_KEY =
            "-----BEGIN RSA PRIVATE KEY-----\nAAAA\n-----END RSA PRIVATE KEY-----\n";

    @Test public void passwordIsTheLegacyDefault() {
        NetworkProfile profile = profile("sftp://host", "alice");
        assertEquals("password", profile.authentication);
        assertFalse(profile.usesPrivateKey());
        profile.validate();
        // A profile written before authentication existed still means password auth.
        profile.password = "";
        assertThrows(IllegalArgumentException.class, profile::validate);
    }

    @Test public void keyAuthRequiresKeyContentsInsteadOfPassword() {
        NetworkProfile profile = profile("sftp://host", "alice");
        profile.authentication = "private_key";
        profile.password = "";
        profile.privateKey = SAMPLE_KEY;
        assertTrue(profile.usesPrivateKey());
        profile.validate();

        profile.privateKey = "";
        assertThrows(IllegalArgumentException.class, profile::validate);
        profile.privateKey = null;
        assertThrows(IllegalArgumentException.class, profile::validate);
        profile.privateKey = "   ";
        assertThrows(IllegalArgumentException.class, profile::validate);
    }

    @Test public void unknownAuthenticationValueBehavesLikePassword() {
        NetworkProfile profile = profile("sftp://host", "alice");
        profile.authentication = "something-else";
        assertFalse(profile.usesPrivateKey());
        profile.validate();
    }

    @Test public void sftpClientRejectsEmptyPrivateKeyBeforeConnecting() {
        assertThrows(IllegalArgumentException.class,
                () -> new SftpClient("host", 22, "alice", new byte[0], null, "key", ""));
    }

    @Test public void privateKeyProfileSurvivesGsonRoundTripWithPin() {
        NetworkProfile profile = profile("sftp://host:2222", "alice");
        profile.name = "nas";
        profile.authentication = "private_key";
        profile.privateKey = SAMPLE_KEY;
        profile.privateKeyPassphrase = "p@ssphrase";
        profile.privateKeyName = "laptop key";
        profile.hostKeyFingerprint = VALID_PIN;
        Gson gson = new Gson();
        NetworkProfile restored = gson.fromJson(gson.toJson(profile), NetworkProfile.class);
        assertEquals("private_key", restored.authentication);
        assertTrue(restored.usesPrivateKey());
        assertEquals(SAMPLE_KEY, restored.privateKey);
        assertEquals("p@ssphrase", restored.privateKeyPassphrase);
        assertEquals("laptop key", restored.privateKeyName);
        assertEquals(VALID_PIN, restored.hostKeyFingerprint);
        assertEquals(profile.pinId(), restored.pinId());
        assertEquals(profile.canonicalAddress(), restored.canonicalAddress());
        restored.validate();
    }

    @Test public void legacyJsonDefaultsToPasswordAuthWithoutKeyFields() {
        String json = "{\"protocol\":\"sftp\",\"address\":\"sftp://host\",\"username\":\"alice\","
                + "\"password\":\"secret\",\"hostKeyFingerprint\":\"" + VALID_PIN + "\"}";
        NetworkProfile legacy = new Gson().fromJson(json, NetworkProfile.class);
        assertEquals("password", legacy.authentication);
        assertFalse(legacy.usesPrivateKey());
        assertEquals("", legacy.privateKey);
        assertEquals("", legacy.privateKeyPassphrase);
        assertEquals("", legacy.privateKeyName);
        assertEquals(VALID_PIN, legacy.pinnedFingerprint());
        // The pin from a legacy profile is unchanged by the new key fields.
        legacy.validate();
    }
}
