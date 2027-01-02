package io.github.abdurazaaqmohammed.feature.files.network;

import io.github.abdu.domain.network.common.RemoteClient;
import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.feature.files.network.NetworkProfile;
import io.github.abdu.feature.files.network.NetworkProtocol;
import io.github.abdu.feature.files.network.NetworkProtocolRegistry;

public class NetworkProtocolRegistryTest {

    @Test
    public void builtInsKeepTheirOrder() {
        List<String> ids = NetworkProtocolRegistry.ids();
        assertTrue(ids.size() >= 4);
        assertEquals(List.of("webdav", "smb", "sftp", "s3"), ids.subList(0, 4));
    }

    /**
     * Plain JUnit has no Android context. Res ids cannot be resolved here.
     * The test checks the entry names instead. Each name must exist as a
     * default mp-ui string.
     */
    @Test
    public void builtInsExposeLabelsHintsAndHelp() throws IOException {
        Set<String> defined = definedStringNames();
        assertFalse("string scan found nothing; scanner broken", defined.isEmpty());
        for (String id : List.of("webdav", "smb", "sftp", "s3")) {
            NetworkProtocol protocol = NetworkProtocolRegistry.require(id);
            assertEquals(id, protocol.id());
            assertDefined(defined, id + " label", protocol.labelResName());
            assertDefined(defined, id + " address hint", protocol.addressHintResName());
            assertDefined(defined, id + " help", protocol.helpResName());
        }
    }

    @Test
    public void onlySftpSupportsHostKeyPins() {
        assertFalse(NetworkProtocolRegistry.require("webdav").supportsHostKeyPin());
        assertFalse(NetworkProtocolRegistry.require("smb").supportsHostKeyPin());
        assertFalse(NetworkProtocolRegistry.require("s3").supportsHostKeyPin());
        assertTrue(NetworkProtocolRegistry.require("sftp").supportsHostKeyPin());
    }

    @Test
    public void unknownProtocolFailsWithUserMessage() {
        assertNull(NetworkProtocolRegistry.get("unknown-storage"));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> NetworkProtocolRegistry.require("unknown-storage"));
        assertEquals("Unknown network protocol", error.getMessage());
    }

    @Test
    public void webDavValidationRejectsEmbeddedCredentials() {
        NetworkProfile profile = profile("webdav", "https://user:pw@example.com/dav/");
        assertThrows(IllegalArgumentException.class, profile::validate);
    }

    @Test
    public void s3ProfileKeepsRegionInExistingDomainField() throws IOException {
        NetworkProfile profile = profile("s3", "https://s3.eu-west-2.amazonaws.com/bucket/prefix");
        profile.username = "access";
        profile.password = "secret";
        profile.domain = "eu-west-2";
        profile.validate();
        assertEquals("https://s3.eu-west-2.amazonaws.com/bucket/prefix", profile.canonicalAddress());
        assertTrue(profile.storageIdentity().endsWith("\u0000eu-west-2"));
    }

    @Test
    public void webDavCanonicalAddressAddsTrailingSlash() {
        NetworkProfile profile = profile("webdav", "https://example.com/dav");
        assertEquals("https://example.com/dav/", profile.canonicalAddress());
    }

    @Test
    public void smbValidationRequiresShare() {
        NetworkProfile profile = profile("smb", "smb://server");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                profile::validate);
        assertTrue(error.getMessage().contains("share"));
    }

    @Test
    public void smbCanonicalAddressDropsDefaultPort() {
        NetworkProfile profile = profile("smb", "smb://Server:445/Share/");
        assertEquals("smb://server/Share/", profile.canonicalAddress());
    }

    @Test
    public void sftpValidationRequiresUsernameAndPassword() {
        NetworkProfile noUser = profile("sftp", "sftp://server");
        IllegalArgumentException userError = assertThrows(IllegalArgumentException.class,
                noUser::validate);
        assertTrue(userError.getMessage().contains("username"));

        NetworkProfile noPassword = profile("sftp", "sftp://server");
        noPassword.username = "alice";
        IllegalArgumentException passwordError = assertThrows(IllegalArgumentException.class,
                noPassword::validate);
        assertTrue(passwordError.getMessage().contains("password"));
    }

    @Test
    public void sftpPrivateKeySatisfiesAuthentication() {
        NetworkProfile profile = profile("sftp", "sftp://server");
        profile.username = "alice";
        profile.authentication = "private_key";
        profile.privateKey = "-----BEGIN OPENSSH PRIVATE KEY-----\nabc\n-----END OPENSSH PRIVATE KEY-----";
        profile.validate();
        assertTrue(profile.usesPrivateKey());
    }

    @Test
    public void sftpDoesNotAcceptAnonymousOrEmbeddedUser() {
        NetworkProfile anonymous = profile("sftp", "sftp://server");
        anonymous.username = "   ";
        anonymous.password = "pw";
        assertThrows(IllegalArgumentException.class, anonymous::validate);

        NetworkProfile embedded = profile("sftp", "sftp://alice:pw@server");
        embedded.username = "alice";
        embedded.password = "pw";
        assertThrows(IllegalArgumentException.class, embedded::validate);
    }

    @Test
    public void sftpCanonicalAddressLowercasesHostAndDropsDefaultPort() {
        NetworkProfile profile = profile("sftp", "sftp://MyServer:22");
        profile.username = "alice";
        profile.password = "pw";
        assertEquals("sftp://myserver/", profile.canonicalAddress());
    }

    @Test
    public void customProtocolRegistrationDrivesProfileDispatch() throws IOException {
        String id = "unit-proto";
        NetworkProtocol custom = new NetworkProtocol() {
            @Override public String id() { return id; }
            @Override public int labelRes() { return 1; }
            @Override public String labelResName() { return "unit_label"; }
            @Override public int addressHintRes() { return 2; }
            @Override public String addressHintResName() { return "unit_address"; }
            @Override public void validate(NetworkProfile profile) {
                if (!profile.address.startsWith("unit://")) throw new IllegalArgumentException("bad address");
            }
            @Override public RemoteClient connect(NetworkProfile profile) { return null; }
            @Override public String canonicalAddress(NetworkProfile profile) {
                return profile.address.toLowerCase(java.util.Locale.ROOT) + "|canonical";
            }
        };
        if (NetworkProtocolRegistry.get(id) == null) NetworkProtocolRegistry.register(custom);

        NetworkProfile profile = profile(id, "unit://Server");
        profile.validate();
        assertEquals("unit://server|canonical", profile.canonicalAddress());
        assertNull(profile.connect());
        assertSame(custom, NetworkProtocolRegistry.get(id));
    }

    @Test
    public void duplicateRegistrationIsRejected() {
        String id = "duplicate-proto";
        NetworkProtocol first = stub(id);
        if (NetworkProtocolRegistry.get(id) == null) NetworkProtocolRegistry.register(first);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> NetworkProtocolRegistry.register(stub(id)));
        assertTrue(error.getMessage().contains("already registered"));
    }

    @Test
    public void registeringNullOrBlankIdIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> NetworkProtocolRegistry.register(null));
        assertThrows(IllegalArgumentException.class,
                () -> NetworkProtocolRegistry.register(stub(" ")));
    }

    @Test
    public void unregisteredProtocolStillFailsLikeBefore() {
        NetworkProfile profile = profile("nope", "nope://server");
        IllegalArgumentException validate = assertThrows(IllegalArgumentException.class,
                profile::validate);
        assertEquals("Unknown network protocol", validate.getMessage());
    }

    /** Fails unless a default string resource carries the given name. */
    private static void assertDefined(Set<String> defined, String what, String name) {
        assertTrue(what + " has no resource name", name != null && !name.isEmpty());
        assertTrue(what + " resource " + name + " is missing from mp-ui default strings",
                defined.contains(name));
    }

    /** Collects {@code <string>} names from mp-ui/src/main/res/values. */
    private static Set<String> definedStringNames() throws IOException {
        Path values = repoRoot().resolve("mp-ui/src/main/res/values");
        Pattern def = Pattern.compile("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", Pattern.DOTALL);
        Set<String> names = new HashSet<>();
        try (Stream<Path> files = Files.list(values)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".xml")).toArray(Path[]::new)) {
                Matcher m = def.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
                while (m.find()) names.add(m.group(1));
            }
        }
        return names;
    }

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) return p;
        }
        throw new IllegalStateException("repo root not found from " + dir);
    }

    private static NetworkProfile profile(String protocol, String address) {
        NetworkProfile profile = new NetworkProfile();
        profile.protocol = protocol;
        profile.address = address;
        return profile;
    }

    private static NetworkProtocol stub(String id) {
        return new NetworkProtocol() {
            @Override public String id() { return id; }
            @Override public int labelRes() { return 0; }
            @Override public String labelResName() { return null; }
            @Override public int addressHintRes() { return 0; }
            @Override public String addressHintResName() { return null; }
            @Override public void validate(NetworkProfile profile) { }
            @Override public RemoteClient connect(NetworkProfile profile) { return null; }
            @Override public String canonicalAddress(NetworkProfile profile) { return ""; }
        };
    }
}
