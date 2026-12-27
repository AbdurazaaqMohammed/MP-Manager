package io.github.abdurazaaqmohammed.domain.editor.arsc;

/**
 * Parses one ARSC query string into a mode and its fields.
 * Use only the fields that belong to the result mode.
 */
public final class ArscQuery {

    public enum Mode {
        EMPTY,
        REFERENCE_ID,
        REFERENCE_NAME,
        COLOR,
        NUMBER,
        BAD_ID,
        USE_FORMAT,
        NOT_NUMBER,
        OUT_OF_RANGE,
        ONLY_DECIMAL_NEGATIVE
    }

    public final Mode mode;
    public final String text;
    public final String ref;
    public final String hex;
    public final int id;
    public final String type;
    public final String name;
    public final String format;
    public final long value;

    private ArscQuery(Mode mode, String text, String ref, String hex, int id,
                      String type, String name, String format, long value) {
        this.mode = mode;
        this.text = text;
        this.ref = ref;
        this.hex = hex;
        this.id = id;
        this.type = type;
        this.name = name;
        this.format = format;
        this.value = value;
    }

    public static ArscQuery parse(String raw) {
        String t = raw == null ? "" : raw.trim();
        if (t.isEmpty()) return modeOnly(Mode.EMPTY);
        if (t.startsWith("@") || t.startsWith("?")) return parseReference(t);
        if (t.startsWith("#")) {
            return new ArscQuery(Mode.COLOR, t, null, null, 0, null, null, null, 0);
        }
        return parseNumber(t);
    }

    private static ArscQuery parseReference(String t) {
        String ref = t.substring(1);
        if (ref.startsWith("0x") || ref.startsWith("0X") || ref.matches("(?i)[0-9a-f]{1,8}")) {
            String hex = ref.startsWith("0x") || ref.startsWith("0X") ? ref.substring(2) : ref;
            try {
                int id = (int) (Long.parseLong(hex, 16) & 0xFFFFFFFFL);
                return new ArscQuery(Mode.REFERENCE_ID, null, ref, hex, id, null, null, null, 0);
            } catch (Exception e) {
                return new ArscQuery(Mode.BAD_ID, null, ref, null, 0, null, null, null, 0);
            }
        }
        int slash = ref.indexOf('/');
        if (slash <= 0) return modeOnly(Mode.USE_FORMAT);
        String type = ref.substring(0, slash);
        String name = ref.substring(slash + 1);
        if (type.startsWith("?")) type = type.substring(1);
        if (type.contains(":")) type = type.substring(type.indexOf(':') + 1);
        return new ArscQuery(Mode.REFERENCE_NAME, null, ref, null, 0, type, name, null, 0);
    }

    private static ArscQuery parseNumber(String t) {
        String clean = t.replace("_", "").replace(" ", "");
        boolean negative = clean.startsWith("-");
        String body = negative ? clean.substring(1) : clean;
        String format;
        long value;
        try {
            if (body.startsWith("0b") || body.startsWith("0B")) {
                format = "binary";
                value = Long.parseLong(body.substring(2), 2);
            } else if (body.startsWith("0x") || body.startsWith("0X")) {
                format = "hex";
                value = Long.parseLong(body.substring(2), 16);
            } else if (body.length() > 1 && body.startsWith("0") && body.matches("[0-7]+")) {
                format = "octal";
                value = Long.parseLong(body, 8);
            } else if (body.matches("[0-9]+")) {
                format = "decimal";
                value = Long.parseLong(body, 10);
            } else if (body.matches("(?i)[0-9a-f]+")) {
                format = "hex";
                value = Long.parseLong(body, 16);
            } else {
                return modeOnly(Mode.NOT_NUMBER);
            }
        } catch (Exception e) {
            return modeOnly(Mode.OUT_OF_RANGE);
        }
        if (negative) {
            if (!format.equals("decimal")) return modeOnly(Mode.ONLY_DECIMAL_NEGATIVE);
            value = -value;
        }
        return new ArscQuery(Mode.NUMBER, null, null, null, 0, null, null, format, value);
    }

    private static ArscQuery modeOnly(Mode mode) {
        return new ArscQuery(mode, null, null, null, 0, null, null, null, 0);
    }
}
