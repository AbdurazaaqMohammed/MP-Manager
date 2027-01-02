package io.github.abdurazaaqmohammed.domain.editor.bytecode;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;
import org.objectweb.asm.Type;

import java.io.IOException;
import io.github.abdu.domain.editor.bytecode.AnnotationValueRules;
import io.github.abdu.domain.editor.bytecode.AnnotationValueRulesImpl;

/** Pure JVM tests for {@link AnnotationValueRules}. */
public class AnnotationValueRulesTest {
    private static final io.github.abdu.domain.editor.bytecode.AnnotationValueRules svc_annotationValueRules = new io.github.abdu.domain.editor.bytecode.AnnotationValueRulesImpl();


    @Test
    public void isScalarAcceptsOnlySupportedElementTypes() {
        Object[] scalars = {
                (byte) 1, true, 'a', (short) 2, 3, 4L, 1.5f, 2.5d, "text",
                Type.getType(String.class), Type.getType("I")
        };
        for (Object value : scalars) {
            assertTrue("expected scalar: " + value, svc_annotationValueRules.isScalar(value));
        }
        Object[] nonScalars = {
                null, new int[]{1}, new String[]{"a"}, new Object(),
                "enum-value-list".toCharArray(), new StringBuilder("x")
        };
        for (Object value : nonScalars) {
            assertFalse("expected non-scalar", svc_annotationValueRules.isScalar(value));
        }
    }

    @Test
    public void valueTextFormatsStringsCharsAndTypesExactly() {
        assertEquals("null", svc_annotationValueRules.valueText(null));
        assertEquals("42", svc_annotationValueRules.valueText(42));
        assertEquals("true", svc_annotationValueRules.valueText(Boolean.TRUE));
        assertEquals("\"\"", svc_annotationValueRules.valueText(""));
        assertEquals("\"a\\\"b\\\\c\\nd\\te\\r\\u0001\u007f\"",
                svc_annotationValueRules.valueText("a\"b\\c\nd\te\r\u0001\u007f"));

        assertEquals("' '", svc_annotationValueRules.valueText(' '));
        assertEquals("'~'", svc_annotationValueRules.valueText('~'));
        assertEquals("'A'", svc_annotationValueRules.valueText('A'));
        assertEquals("'\\u001f'", svc_annotationValueRules.valueText('\u001f'));
        assertEquals("'\\u007f'", svc_annotationValueRules.valueText('\u007f'));
        assertEquals("'\\u0027'", svc_annotationValueRules.valueText('\''));
        assertEquals("'\\u005c'", svc_annotationValueRules.valueText('\\'));
        assertEquals("'\\u000a'", svc_annotationValueRules.valueText('\n'));

        Type arrayType = Type.getType("[[Ljava/lang/String;");
        assertEquals("type([[Ljava/lang/String;)",
                svc_annotationValueRules.valueText(arrayType));
        assertEquals("type(I)", svc_annotationValueRules.typeText(Type.getType("I")));
    }

    @Test
    public void kindNameMatchesDialogTitleLabels() {
        assertEquals("value", svc_annotationValueRules.kindName(null));
        assertEquals("class", svc_annotationValueRules.kindName(Type.getType("I")));
        assertEquals("String", svc_annotationValueRules.kindName("abc"));
        assertEquals("integer", svc_annotationValueRules.kindName(1));
        assertEquals("byte", svc_annotationValueRules.kindName((byte) 1));
        assertEquals("character", svc_annotationValueRules.kindName('c'));
        assertEquals("boolean", svc_annotationValueRules.kindName(false));
        assertEquals("long", svc_annotationValueRules.kindName(9L));
        assertEquals("object", svc_annotationValueRules.kindName(new Object()));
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
            String text = svc_annotationValueRules.valueText(value);
            Object parsed = svc_annotationValueRules.parseValue(value, text);
            assertEquals(value, parsed);
            // Outer whitespace is tolerated by parseValue.
            assertEquals(value, svc_annotationValueRules.parseValue(value, "  " + text + "  "));
        }
        assertEquals("A", svc_annotationValueRules.parseValue("x", "\"\\u0041\""));
        assertEquals('J', svc_annotationValueRules.parseValue('x', "'\\u004a'"));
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
                    svc_annotationValueRules.isValidClassTypeDescriptor(desc));
        }
        String[] invalid = {
                null, "", "V[]", "[V", "[[V", "Q", "I;", "(I)V", "()V",
                "Ljava/lang/String", "L;", "L/a;", "La/;", "La//b;",
                "Ljava.lang.String;", "La;b;", "La(b;", "La)b;", "La[b;",
                "La b;", "[".repeat(256) + "I"
        };
        for (String desc : invalid) {
            assertFalse("expected invalid: " + desc,
                    svc_annotationValueRules.isValidClassTypeDescriptor(desc));
        }
    }

    @Test
    public void typeValuesAndNonEditableKindsFollowParseContract() throws Exception {
        assertEquals(Type.getType("Ljava/lang/Integer;"),
                svc_annotationValueRules.parseValue(Type.getType(String.class),
                        " type( Ljava/lang/Integer; ) "));
        assertEquals(Type.getType("V"),
                svc_annotationValueRules.parseValue(Type.getType("I"), "type(V)"));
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
            svc_annotationValueRules.parseValue(current, text);
            fail("Expected parse failure for value: " + text);
            return null;
        } catch (IOException expected) {
            return expected.getMessage();
        }
    }
}
