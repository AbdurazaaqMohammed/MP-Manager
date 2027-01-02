package io.github.abdurazaaqmohammed.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import io.github.abdu.i18n.LanguagePack;
import io.github.abdu.i18n.LanguagePacks;

/** Checks that the committed language pack files parse and stay complete. */
public class LanguagePackFilesTest {

    private static final Set<String> PACKS = new HashSet<>(Arrays.asList(
            "ar", "de", "es", "fa", "fr", "hi", "in", "it", "ja", "ko", "pt",
            "ru", "th", "tr", "uk", "vi", "zh-rCN"));

    private static Path repoRoot() {
        Path dir = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (p.resolve("settings.gradle").toFile().isFile()) return p;
        }
        throw new IllegalStateException("repo root not found from " + dir);
    }

    @Test
    public void chinesePackContainsReadableChinese() throws IOException {
        Path file = repoRoot().resolve("language-packs").resolve("zh-rCN.json");
        String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        LanguagePack pack = LanguagePack.parse(json);
        int withChinese = 0;
        for (String value : pack.strings().values()) {
            boolean hasChinese = false;
            for (int i = 0; i < value.length(); i++) {
                char c = value.charAt(i);
                if (c >= '\u4e00' && c <= '\u9fff') {
                    hasChinese = true;
                    break;
                }
                assertTrue("zh-rCN pack contains garbled text: " + value,
                        c < '\u0600' || c > '\u06ff');
            }
            if (hasChinese) withChinese++;
        }
        assertTrue("zh-rCN pack has too little Chinese text", withChinese > 1000);
    }

    @Test
    public void arabicPackIsNotMojibake() throws IOException {
        Path file = repoRoot().resolve("language-packs").resolve("ar.json");
        String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        LanguagePack pack = LanguagePack.parse(json);
        String mojibake = "\u0637\u00a7\u0638\u201e";
        for (String value : pack.strings().values()) {
            assertTrue("ar pack contains mojibake: " + value, !value.contains(mojibake));
        }
    }

    @Test
    public void packsParseAndMatchTheirLocale() throws IOException {
        Path dir = repoRoot().resolve("language-packs");
        assertTrue("language-packs directory is missing", Files.isDirectory(dir));
        assertEquals(PACKS, new HashSet<>(LanguagePacks.availablePackNames()));
        for (String name : PACKS) {
            assertEquals(name, LanguagePacks.packNameForTag(LanguagePacks.tagForPackName(name)));
            Path file = dir.resolve(name + ".json");
            assertTrue("missing language pack " + name, Files.isRegularFile(file));
            assertTrue("pack exceeds download limit: " + name, Files.size(file) <= 2L * 1024 * 1024);
            String json = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            LanguagePack pack = LanguagePack.parse(json);
            assertEquals(name, pack.locale());
            assertTrue("pack " + name + " is too small", pack.entryCount() > 1000);
            assertNotNull("pack " + name + " misses download message",
                    pack.string("language_pack_downloading"));
            assertNotNull("pack " + name + " misses download failure message",
                    pack.string("language_pack_download_failed"));
        }
    }
}
