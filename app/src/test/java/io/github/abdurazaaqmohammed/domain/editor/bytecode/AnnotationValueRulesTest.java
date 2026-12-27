package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.objectweb.asm.Type;

import java.io.IOException;

/** Pure JVM tests for {@link AnnotationValueRules}. */
public class AnnotationValueRulesTest {

    @Test
    public void isScalarAcceptsOnlySupportedElementTypes() {
        Object[] scalars = {
                (byte) 1, true, 'a', (short) 2, 3, 4L, 1.5f, 2.5d, "text",
                Type.getType(String.class), Type.getType("I")
        };
        for (Object value : scalars) {
            assertTrue("expected scalar: " + value, AnnotationValueRules.isScalar(value));
        }
        Object[] nonScalars = {
                null, new int[]{1}, new String[]{"a"}, new Object(),
                "enum-value-list".toCharArray(), new StringBuilder("x")
        };
        for (Object value : nonScalars) {
            assertFalse("expected non-scalar", AnnotationValueRules.isScalar(value));
        }
    }

    @Test
    public void valueTextFormatsStringsCharsAndTypesExactly() {
        assertEquals("null", AnnotationValueRules.valueText(null));
        assertEquals("42", AnnotationValueRules.valueText(42));
        assertEquals("true", AnnotationValueRules.valueText(Boolean.TRUE));
        assertEquals("\"\"", AnnotationValueRules.valueText(""));
        assertEquals("\"a\\\"b\\\\c\\nd\\te\\r\\u0001\u007f\"",
                AnnotationValueRules.valueText("a\"b\\c\nd\te\r\u0001\u007f"));

        assertEquals("' '", AnnotationValueRules.valueText(' '));
        assertEquals("'~'", AnnotationValueRules.valueText('~'));
        assertEquals("'A'", AnnotationValueRules.valueText('A'));
        assertEquals("'\\u001f'", AnnotationValueRules.valueText('\u001f'));
        assertEquals("'\\u007f'", AnnotationValueRules.valueText('\u007f'));
        assertEquals("'\\u0027'", AnnotationValueRules.valueText('\''));
        assertEquals("'\\u005c'", AnnotationValueRules.valueText('\\'));
        assertEquals("'\\u000a'", AnnotationValueRules.valueText('\n'));

        Type arrayType = Type.getType("[[Ljava/lang/String;");
        assertEquals("type([[Ljava/lang/String;)",
                AnnotationValueRules.valueText(arrayType));
        assertEquals("type(I)", AnnotationValueRules.typeText(Type.getType("I")));
    }

    @Test
    public void kindNameMatchesDialogTitleLabels() {
        assertEquals("value", AnnotationValueRules.kindName(null));
        assertEquals("class", AnnotationValueRules.kindName(Type.getType("I")));
        assertEquals("String", AnnotationValueRules.kindName("abc"));
        assertEquals("integer", AnnotationValueRules.kindName(1));
        assertEquals("byte", AnnotationValueRules.kindName((byte) 1));
        assertEquals("character", AnnotationValueRules.kindName('c'));
        assertEquals("boolean", AnnotationValueRules.kindName(false));
        assertEquals("long", AnnotationValueRules.kindName(9L));
        assertEquals("object", AnnotationValueRules.kindName(new Object()));
    }

    @Test
    public void scalarValuesRoundTripThroughFormatAndParse() throws Exception {
        Object[] values = {
                (byte) -128, (byte) 127, Boolean.TRUE, Boolean.FALSE,
                'A', '\'', '\\', '\n', '\u0000', 'é', '\u007f',
                (short) -32768, Integer.MIN_VALUE, Integer.MAX_VALUE,
                Long.MAX_VALUE, 1.5f, -2.25d, "",
                "quote \" slash \\ tab \t nl \n u \u0001 café",
                Type.getType("V"), Type.getType("[I"),
                Type.getType("Ljava/lang/String;")
        };
        for (Object value : values) {
            String text = AnnotationValueRules.valueText(value);
            Object parsed = AnnotationValueRules.parseValue(value, text);
            assertEquals(value, parsed);
            // Outer whitespace is tolerated by parseValue.
            assertEquals(value, AnnotationValueRules.parseValue(value, "  " + text + "  "));
        }
        assertEquals("A", AnnotationValueRules.parseValue("x", "\"\\u0041\""));
        assertEquals('J', AnnotationValueRules.parseValue('x', "'\\u004a'"));
    }

    @Test
    public void parseValueRejectsMalformedScalarInputsWithOriginalMessages()
            throws Exception {
        assertParseFails(123, "abc", "Bad Integer value:");
        assertParseFails((byte) 1, "200", "Bad Byte value:");
        assertParseFails(1L, "999999999999999999999", "Bad Long value:");
        assertParseFails(1.5f, "not-a-float", "Bad Float value:");
        assertParseFails(1.5d, "not-a-double", "Bad Double value:");
        assertParseFails(true, "TRUE",
                "Bad Boolean value: boolean must be true or false");
        assertParseFails(false, "yes",
                "Bad Boolean value: boolean must be true or false");
        assertParseFails('x', "x",
                "Bad Character value: char must be 'x' or '\\uxxxx'");
        assertParseFails('x', "''",
                "Bad Character value: char must be 'x' or '\\uxxxx'");
        assertParseFails("x", "unquoted", "Bad String value: string must be quoted");
        assertParseFails("x", "\"unterminated",
                "Bad String value: string must be quoted");
        assertParseFails("x", "\"", "Bad String value: string must be quoted");
        assertParseFails("x", "\"\\\"", "Bad String value: unterminated escape sequence");
        assertParseFails("x", "\"\\u12\"", "Bad String value: incomplete unicode escape");
        assertParseFails("x", "\"\\q\"", "Bad String value: unknown escape: \\q");
    }

    @Test
    public void isValidClassTypeDescriptorBoundariesAndRejections() {
        String[] valid = {
                "V", "Z", "B", "C", "S", "I", "J", "F", "D",
                "Ljava/lang/String;", "Lcom/example/Outer$Inner;", "La/b;",
                "[I", "[[Ljava/lang/String;", "[".repeat(255) + "I"
        };
        for (String desc : valid) {
            assertTrue("expected valid: " + desc,
                    AnnotationValueRules.isValidClassTypeDescriptor(desc));
        }
        String[] invalid = {
                null, "", "V[]", "[V", "[[V", "Q", "I;", "(I)V", "()V",
                "Ljava/lang/String", "L;", "L/a;", "La/;", "La//b;",
                "Ljava.lang.String;", "La;b;", "La(b;", "La)b;", "La[b;",
                "La b;", "[".repeat(256) + "I"
        };
        for (String desc : invalid) {
            assertFalse("expected invalid: " + desc,
                    AnnotationValueRules.isValidClassTypeDescriptor(desc));
        }
    }

    @Test
    public void typeValuesAndNonEditableKindsFollowParseContract() throws Exception {
        assertEquals(Type.getType("Ljava/lang/Integer;"),
                AnnotationValueRules.parseValue(Type.getType(String.class),
                        " type( Ljava/lang/Integer; ) "));
        assertEquals(Type.getType("V"),
                AnnotationValueRules.parseValue(Type.getType("I"), "type(V)"));
        assertParseFails(Type.getType("I"), "type([V)",
                "Bad Type value: invalid type descriptor: [V");
        assertParseFails(Type.getType("I"), "type()",
                "Bad Type value: invalid type descriptor: ");
        assertParseFails(Type.getType("I"), "Ljava/lang/String;",
                "Bad Type value: type must be type(descriptor)");

        assertEquals("This element kind is not editable here.",
                parseFailureMessage(null, "1"));
        assertEquals("This element kind is not editable here.",
                parseFailureMessage(new int[]{1}, "1"));
        assertTrue(parseFailureMessage(Integer.valueOf(1), null)
                .startsWith("Bad Integer value: "));
    }

    private static void assertParseFails(Object current, String text, String expected) {
        String message = parseFailureMessage(current, text);
        if (expected.endsWith(":")) {
            assertTrue("expected prefix <" + expected + "> but was <" + message + ">",
                    message.startsWith(expected));
        } else {
            assertEquals(expected, message);
        }
    }

    private static String parseFailureMessage(Object current, String text) {
        try {
            AnnotationValueRules.parseValue(current, text);
            fail("Expected parse failure for value: " + text);
            return null;
        } catch (IOException expected) {
            return expected.getMessage();
        }
    }
}
