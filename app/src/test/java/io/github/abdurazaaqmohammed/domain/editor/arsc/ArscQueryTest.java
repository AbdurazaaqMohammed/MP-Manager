package io.github.abdurazaaqmohammed.domain.editor.arsc;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.editor.arsc.ArscQuery;
import io.github.abdu.domain.editor.arsc.ArscQueryParser;
import io.github.abdu.domain.editor.arsc.ArscQueryParserImpl;

public class ArscQueryTest {
    private static final io.github.abdu.domain.editor.arsc.ArscQueryParser svc_arscQueryParser = new io.github.abdu.domain.editor.arsc.ArscQueryParserImpl();


    @Test
    public void atReferenceHexIdParsesIdAndHex() {
        ArscQuery q = svc_arscQueryParser.parse("@0x7f010001");
        assertEquals(ArscQuery.Mode.REFERENCE_ID, q.mode);
        assertEquals(0x7f010001, q.id);
        assertEquals("7f010001", q.hex);
        assertEquals("0x7f010001", q.ref);

        q = svc_arscQueryParser.parse("@0XFFFFFFFF");
        assertEquals(ArscQuery.Mode.REFERENCE_ID, q.mode);
        assertEquals(-1, q.id);
        assertEquals("FFFFFFFF", q.hex);

        q = svc_arscQueryParser.parse("deadBeef");
        assertEquals(ArscQuery.Mode.NUMBER, q.mode);
        q = svc_arscQueryParser.parse("@deadBeef");
        assertEquals(ArscQuery.Mode.REFERENCE_ID, q.mode);
        assertEquals(0xdeadbeef, q.id);
        assertEquals("deadBeef", q.hex);
    }

    @Test
    public void referenceNameParsesNormalizedTypeAndName() {
        ArscQuery q = svc_arscQueryParser.parse("@string/app_name");
        assertEquals(ArscQuery.Mode.REFERENCE_NAME, q.mode);
        assertEquals("string", q.type);
        assertEquals("app_name", q.name);
        assertEquals("string/app_name", q.ref);

        q = svc_arscQueryParser.parse("?attr/foo");
        assertEquals(ArscQuery.Mode.REFERENCE_NAME, q.mode);
        assertEquals("attr", q.type);
        assertEquals("foo", q.name);

        q = svc_arscQueryParser.parse("?android:attr/foo");
        assertEquals(ArscQuery.Mode.REFERENCE_NAME, q.mode);
        assertEquals("attr", q.type);
        assertEquals("foo", q.name);

        q = svc_arscQueryParser.parse("@?layout/main");
        assertEquals(ArscQuery.Mode.REFERENCE_NAME, q.mode);
        assertEquals("layout", q.type);
        assertEquals("main", q.name);
    }

    @Test
    public void questionPrefixUsesHexBranchWhenBodyLooksHex() {
        ArscQuery q = svc_arscQueryParser.parse("?0x10");
        assertEquals(ArscQuery.Mode.REFERENCE_ID, q.mode);
        assertEquals(16, q.id);

        q = svc_arscQueryParser.parse("??attr/foo");
        assertEquals(ArscQuery.Mode.REFERENCE_NAME, q.mode);
        assertEquals("attr", q.type);
        assertEquals("foo", q.name);
    }

    @Test
    public void referenceErrorsMatchLegacyBranches() {
        ArscQuery q = svc_arscQueryParser.parse("@0xZZ");
        assertEquals(ArscQuery.Mode.BAD_ID, q.mode);
        assertEquals("0xZZ", q.ref);

        q = svc_arscQueryParser.parse("@0xffffffffffffffff");
        assertEquals(ArscQuery.Mode.BAD_ID, q.mode);
        assertEquals("0xffffffffffffffff", q.ref);

        q = svc_arscQueryParser.parse("@noslash");
        assertEquals(ArscQuery.Mode.USE_FORMAT, q.mode);

        q = svc_arscQueryParser.parse("@/name");
        assertEquals(ArscQuery.Mode.USE_FORMAT, q.mode);

        q = svc_arscQueryParser.parse("@123456789");
        assertEquals(ArscQuery.Mode.USE_FORMAT, q.mode);
    }

    @Test
    public void hashColorKeepsTrimmedTextForColorParser() {
        ArscQuery q = svc_arscQueryParser.parse("  #FF00FF00 \n");
        assertEquals(ArscQuery.Mode.COLOR, q.mode);
        assertEquals("#FF00FF00", q.text);

        q = svc_arscQueryParser.parse("#notacolor");
        assertEquals(ArscQuery.Mode.COLOR, q.mode);
        assertEquals("#notacolor", q.text);
    }

    @Test
    public void numberModesAndFormats() {
        assertNumber("42", "decimal", 42L);
        assertNumber("-42", "decimal", -42L);
        assertNumber("0b1010", "binary", 10L);
        assertNumber("0B11", "binary", 3L);
        assertNumber("0x1F", "hex", 31L);
        assertNumber("0Xff", "hex", 255L);
        assertNumber("0755", "octal", 493L);
        assertNumber("0", "decimal", 0L);
        assertNumber("09", "decimal", 9L);
        assertNumber("ff", "hex", 255L);
        assertNumber("1_000", "decimal", 1000L);
        assertNumber("1 000", "decimal", 1000L);
        assertNumber("- 1_0", "decimal", -10L);
    }

    @Test
    public void numberErrorsAndBoundaries() {
        assertEquals(ArscQuery.Mode.NOT_NUMBER, svc_arscQueryParser.parse("xyz").mode);
        assertEquals(ArscQuery.Mode.NOT_NUMBER, svc_arscQueryParser.parse("12g").mode);
        assertEquals(ArscQuery.Mode.NOT_NUMBER, svc_arscQueryParser.parse("-").mode);
        assertEquals(ArscQuery.Mode.NOT_NUMBER, svc_arscQueryParser.parse("--1").mode);
        assertEquals(ArscQuery.Mode.NOT_NUMBER, svc_arscQueryParser.parse("_").mode);

        assertEquals(ArscQuery.Mode.OUT_OF_RANGE, svc_arscQueryParser.parse("99999999999999999999999").mode);
        assertEquals(ArscQuery.Mode.OUT_OF_RANGE, svc_arscQueryParser.parse("0x").mode);
        assertEquals(ArscQuery.Mode.OUT_OF_RANGE, svc_arscQueryParser.parse("0b").mode);
        assertEquals(ArscQuery.Mode.OUT_OF_RANGE, svc_arscQueryParser.parse("-9223372036854775808").mode);

        assertEquals(ArscQuery.Mode.ONLY_DECIMAL_NEGATIVE, svc_arscQueryParser.parse("-0xff").mode);
        assertEquals(ArscQuery.Mode.ONLY_DECIMAL_NEGATIVE, svc_arscQueryParser.parse("-0b1").mode);
        assertEquals(ArscQuery.Mode.ONLY_DECIMAL_NEGATIVE, svc_arscQueryParser.parse("-010").mode);
    }

    @Test
    public void emptyNullAndWhitespaceInputs() {
        assertEquals(ArscQuery.Mode.EMPTY, svc_arscQueryParser.parse(null).mode);
        assertEquals(ArscQuery.Mode.EMPTY, svc_arscQueryParser.parse("").mode);
        assertEquals(ArscQuery.Mode.EMPTY, svc_arscQueryParser.parse("   ").mode);
        assertEquals(ArscQuery.Mode.EMPTY, svc_arscQueryParser.parse("\t\n").mode);

        ArscQuery q = svc_arscQueryParser.parse("  ?string/app_name  ");
        assertEquals(ArscQuery.Mode.REFERENCE_NAME, q.mode);
        assertEquals("string", q.type);
        assertEquals("app_name", q.name);

        q = svc_arscQueryParser.parse(" 123 ");
        assertEquals(ArscQuery.Mode.NUMBER, q.mode);
        assertEquals("decimal", q.format);
        assertEquals(123L, q.value);
    }

    private static void assertNumber(String input, String format, long value) {
        ArscQuery q = svc_arscQueryParser.parse(input);
        assertEquals(ArscQuery.Mode.NUMBER, q.mode);
        assertEquals(format, q.format);
        assertEquals(value, q.value);
    }
}
