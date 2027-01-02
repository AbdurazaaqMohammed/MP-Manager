package io.github.abdurazaaqmohammed.i18n;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.Arrays;
import io.github.abdu.i18n.LanguagePack;

public class LanguagePackTest {

    @Test
    public void parsesStringsPluralsAndArrays() {
        String json = "{"
                + "\"format\":1,\"locale\":\"de\",\"version\":2,\"appVersionCode\":14,"
                + "\"strings\":{\"save\":\"Speichern\",\"saving\":\"Speichere %1$s\"},"
                + "\"plurals\":{\"files\":{\"one\":\"%1$d Datei\",\"other\":\"%1$d Dateien\"}},"
                + "\"arrays\":{\"font_styles\":[\"Normal\",\"Nichtproportional\"]}"
                + "}";
        LanguagePack pack = LanguagePack.parse(json);
        assertEquals("de", pack.locale());
        assertEquals(2, pack.version());
        assertEquals(14, pack.appVersionCode());
        assertEquals("Speichern", pack.string("save"));
        assertEquals("Speichere %1$s", pack.string("saving"));
        assertNull(pack.string("missing"));
        assertEquals("%1$d Datei", pack.pluralForms("files").get("one"));
        assertEquals("%1$d Dateien", pack.pluralForms("files").get("other"));
        assertEquals(Arrays.asList("Normal", "Nichtproportional"), pack.array("font_styles"));
        assertNull(pack.array("missing"));
    }

    @Test
    public void acceptsMissingOptionalSections() {
        LanguagePack pack = LanguagePack.parse("{\"format\":1,\"locale\":\"ar\"}");
        assertEquals("ar", pack.locale());
        assertTrue(pack.strings().isEmpty());
        assertNull(pack.pluralForms("x"));
        assertNull(pack.array("x"));
        assertEquals(0, pack.entryCount());
    }

    @Test
    public void rejectsUnknownFormat() {
        try {
            LanguagePack.parse("{\"format\":2,\"locale\":\"de\"}");
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("format"));
        }
    }

    @Test
    public void rejectsMissingLocale() {
        try {
            LanguagePack.parse("{\"format\":1}");
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("locale"));
        }
    }

    @Test
    public void ignoresMalformedEntries() {
        String json = "{"
                + "\"format\":1,\"locale\":\"de\","
                + "\"strings\":{\"ok\":\"Ja\",\"bad\":{\"nested\":1}},"
                + "\"plurals\":{\"files\":{\"one\":\"%d Datei\"},\"broken\":[]},"
                + "\"arrays\":{\"items\":[\"A\",1]}"
                + "}";
        LanguagePack pack = LanguagePack.parse(json);
        assertEquals("Ja", pack.string("ok"));
        assertNull(pack.string("bad"));
        assertEquals("%d Datei", pack.pluralForms("files").get("one"));
        assertNull(pack.pluralForms("broken"));
        assertNull(pack.array("items"));
    }
}
