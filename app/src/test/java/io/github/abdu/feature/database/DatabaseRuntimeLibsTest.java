package io.github.abdu.feature.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.abdu.domain.database.RuntimeLibCatalog;
import io.github.abdu.util.hash.HashUtil;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import io.github.abdu.feature.database.DatabaseRuntimeLibs;

/** Pure helpers behind the runtime database-library provisioning. */
public class DatabaseRuntimeLibsTest {

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void sha256MatchesKnownVector() throws Exception {
        File file = temp.newFile("abc.bin");
        Files.write(file.toPath(), "abc".getBytes(StandardCharsets.US_ASCII));
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                RuntimeLibCatalog.sha256(file));
    }

    @Test
    public void looksLikeElfDistinguishesMagic() throws Exception {
        File elf = temp.newFile("libx.so");
        Files.write(elf.toPath(), new byte[]{0x7F, 'E', 'L', 'F', 2, 1, 1, 0});
        File text = temp.newFile("x.bin");
        Files.write(text.toPath(), "not a library".getBytes(StandardCharsets.US_ASCII));
        assertTrue(DatabaseRuntimeLibs.looksLikeElf(elf));
        assertFalse(DatabaseRuntimeLibs.looksLikeElf(text));
        assertFalse(DatabaseRuntimeLibs.looksLikeElf(new File(temp.getRoot(), "missing")));
    }

    @Test
    public void pickAbiFindsFirstSupportedAbi() {
        assertEquals("arm64-v8a", DatabaseRuntimeLibs.pickAbi(
                new String[]{"arm64-v8a", "armeabi-v7a"}));
        assertEquals("x86_64", DatabaseRuntimeLibs.pickAbi(
                new String[]{"mips64", "x86_64"}));
        assertNull(DatabaseRuntimeLibs.pickAbi(new String[]{"mips"}));
        assertNull(DatabaseRuntimeLibs.pickAbi(null));
    }

    @Test
    public void rocksJniFileNameMatchesLoaderHook() {
        assertEquals("librocksdbjni-linux-aarch64.so",
                DatabaseRuntimeLibs.rocksJniFileName("AARCH64"));
        assertEquals("librocksdbjni-linux-x86_64.so",
                DatabaseRuntimeLibs.rocksJniFileName("x86_64"));
    }

    @Test
    public void hexIsLowercase() {
        assertEquals("00ff0a", HashUtil.toHex(new byte[]{0, (byte) 0xFF, 0x0A}));
    }
}
