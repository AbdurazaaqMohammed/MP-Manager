package com.apk.axml.aXMLUtils;

import android.graphics.Color;
import android.os.Build;

import androidx.annotation.RequiresApi;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ValueChunk extends Chunk<Chunk.EmptyHeader> {

    private final AttrChunk attrChunk;
    private String realString;
    final short size = 8;
    final byte res0 = 0;
    byte type = -1;
    int data = -1;
    private static final String ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android";
    private static final Set<String> STRING_MANIFEST_ATTRS = new HashSet<>(Arrays.asList(
            "versionName",
            "compileSdkVersionCodename",
            "platformBuildVersionName",
            "package",
            "sharedUserId",
            "label",
            "description",
            "name",
            "authorities",
            "process",
            "taskAffinity",
            "permission",
            "readPermission",
            "writePermission",
            "targetActivity",
            "targetPackage",
            "parentActivityName",
            "permissionGroup",
            "host",
            "scheme",
            "port",
            "path",
            "pathPrefix",
            "pathPattern",
            "pathSuffix",
            "pathAdvancedPattern",
            "mimeType",
            "split",
            "configForSplit",
            "requiredSplitTypes",
            "splitTypes"
    ));

    static boolean isStringTypedManifestAttr(String namespace, String attrName, String rawValue) {
        if (attrName == null || rawValue == null || rawValue.isEmpty()) return false;
        char c0 = rawValue.charAt(0);
        if (c0 == '@' || c0 == '?') return false;
        if (namespace != null && !namespace.isEmpty() && !ANDROID_NAMESPACE.equals(namespace)) return false;
        return STRING_MANIFEST_ATTRS.contains(attrName);
    }

    static class ValPair {
        final int pos;
        final String val;

        public ValPair(Matcher m) {
            int c = m.groupCount();
            for (int i = 1; i <= c; ++i) {
                String s = m.group(i);
                if (s == null || s.isEmpty()) continue;
                pos = i;
                val = s;
                return;
            }
            pos = -1;
            val = m.group();
        }
    }

    final Pattern explicitType = Pattern.compile("^!(?:(string|str|null|)!)?(.*)");
    // Resource names may contain '$' (AGP intermediate resources) and '.' (style
    // names like Theme.App); restricting to \w degrades such references into
    // raw strings on re-encode, bloating the string pool and breaking them.
    final Pattern types = Pattern.compile(("^(?:" +
            "(@null)" +
            "|(@\\+?(?:[\\w.]+:)?\\w+/[\\w.$]+|@(?:[\\w.]+:)?[0-9a-zA-Z]+)" +
            "|(\\?\\+?(?:[\\w.]+:)?\\w+/[\\w.$]+|\\?(?:[\\w.]+:)?[0-9a-zA-Z]+)" +
            "|(true|false)" +
            "|([-+]?\\d+)" +
            "|(0x[0-9a-zA-Z]+)" +
            "|([-+]?\\d+(?:\\.\\d+)?)" +
            "|([-+]?\\d+(?:\\.\\d+)?(?:dp|dip|in|px|sp|pt|mm))" +
            "|([-+]?\\d+(?:\\.\\d+)?(?:%p?))" +
            "|(\\#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8}))" +
            "|(match_parent|wrap_content|fill_parent)" +
            ")$").replaceAll("\\s+", ""));

    public ValueChunk(AttrChunk parent) {
        super(parent);
        header.size = 8;
        this.attrChunk = parent;
    }

    @Override
    public void preWrite() {
        evaluate();
    }

    @Override
    public void writeEx(IntWriter w) throws IOException {
        w.write(size);
        w.write(res0);
        if (type == 0x03){
            data = stringIndex(null,realString);
        }
        w.write(type);
        w.write(data);
    }

    public int evalcomplex(String val) {
        int unit;
        int radix;
        int base;
        String num;

        if (val.endsWith("%p")) {
            num = getNumber(val,2);
            unit = 1;
        } else if (val.endsWith("%")) {
            num = getNumber(val,1);
            unit = 0;
        } else if (val.endsWith("dp")) {
            unit = 1;
            num = getNumber(val,2);
        } else if (val.endsWith("dip")) {
            unit = 1;
            num = getNumber(val,3);
        } else if (val.endsWith("sp")) {
            unit = 2;
            num = getNumber(val,2);
        } else if (val.endsWith("px")) {
            unit = 0;
            num = getNumber(val,2);
        } else if (val.endsWith("pt")) {
            unit = 3;
            num = getNumber(val,2);
        } else if (val.endsWith("in")) {
            unit = 4;
            num = getNumber(val,2);
        } else if (val.endsWith("mm")) {
            unit = 5;
            num = getNumber(val,2);
        } else {
            throw new RuntimeException("invalid unit");
        }
        double f = Double.parseDouble(num);
        if (f == Math.floor(f) && f >= -0x800000 && f <= 0x7FFFFF) {
            base = (int) f;
            radix = 0;
        } else if (f < 1 && f > -1) {
            // Round the mantissa like aapt2 does; truncating drifted values
            // across decode/encode cycles (373.5078dp -> 373.5dp).
            base = (int) Math.round(f * (1 << 23));
            radix = 3;
        } else if (f < 0x100 && f > -0x100) {
            base = (int) Math.round(f * (1 << 15));
            radix = 2;
        } else if (f < 0x10000 && f > -0x10000) {
            base = (int) Math.round(f * (1 << 7));
            radix = 1;
        } else {
            base = (int) f;
            radix = 0;
        }
        return (base << 8) | (radix << 4) | unit;
    }

    private static String getNumber(String val, int number) {
        return val.substring(0, val.length() - number);
    }

    /** Numeric value for a known framework attribute, or null when unknown. */
    private Integer symbolicValue() {
        String attrName = attrChunk == null ? null : attrChunk.name;
        if (attrName == null || attrChunk.rawValue == null) return null;
        String namespace = attrChunk.namespace;
        if (namespace != null && !namespace.isEmpty() && !ANDROID_NAMESPACE.equals(namespace)) return null;
        return AttrValueResolver.parse(attrName, attrChunk.rawValue);
    }

    @RequiresApi(api = Build.VERSION_CODES.GINGERBREAD)
    public void evaluate() {
        Matcher m = explicitType.matcher(attrChunk.rawValue);
        if (m.find()) {
            String t = m.group(1);
            String v = m.group(2);
            if (t == null || t.isEmpty() || t.equals("string") || t.equals("str")) {
                type = 0x03;
                realString=v;
                stringPool().addString(realString);
            } else {
                throw new RuntimeException();
            }
        } else {
            if (attrChunk != null && isStringTypedManifestAttr(
                    attrChunk.namespace, attrChunk.name, attrChunk.rawValue)) {
                type = 0x03;
                realString = attrChunk.rawValue;
                stringPool().addString(realString);
                return;
            }
            // Framework attributes with a symbolic value set (layout_gravity,
            // layout_width, screenOrientation, ...) must not degrade into a raw
            // string: the platform reads them as integers.
            Integer symbolic = symbolicValue();
            if (symbolic != null) {
                type = 0x10;
                data = symbolic;
                return;
            }
            m = types.matcher(attrChunk.rawValue);
            if (m.find()) {
                ValPair vp = new ValPair(m);
                switch (vp.pos) {
                    case 1:
                        type = 0x00;
                        data = 0;
                        break;
                    case 2:
                        type = 0x01;
                        data = getReferenceResolver().resolve(this, vp.val);
                        break;
                    case 3:
                        type = 0x02;
                        data = getReferenceResolver().resolve(this, vp.val);
                        break;
                    case 4:
                        type = 0x12;
                        data = "true".equalsIgnoreCase(vp.val) ? 1 : 0;
                        break;
                    case 5:
                        type = 0x10;
                        try {
                            data = Integer.parseInt(vp.val);
                        } catch (NumberFormatException e) {
                            type = 0x03;
                            realString = vp.val;
                            stringPool().addString(realString);
                        }
                        break;
                    case 6:
                        type = 0x11;
                        try {
                            long parsed = Long.parseLong(vp.val.substring(2), 16);
                            if (parsed < 0L || parsed > 0xFFFFFFFFL) {
                                throw new NumberFormatException("Hex out of 32-bit range");
                            }
                            data = (int) parsed;
                        } catch (NumberFormatException e) {
                            type = 0x03;
                            realString = vp.val;
                            stringPool().addString(realString);
                        }
                        break;
                    case 7:
                        type = 0x04;
                        data = Float.floatToIntBits(Float.parseFloat(vp.val));
                        break;
                    case 8:
                        type = 0x05;
                        data = evalcomplex(vp.val);
                        break;
                    case 9:
                        type = 0x06;
                        data = evalcomplex(vp.val);
                        break;
                    case 10:
                        data = Color.parseColor(vp.val);
                        // Match the original color type by string length, as
                        // the decoder prints each type differently: #AARRGGBB,
                        // #RRGGBB, #ARGB, #RGB. Always writing ARGB8 would
                        // churn values across decode/encode cycles.
                        type = switch (vp.val.length()) {
                            case 4 -> 0x1f; // RGB4
                            case 5 -> 0x1e; // ARGB4
                            case 7 -> 0x1d; // RGB8
                            default -> 0x1c; // ARGB8
                        };
                        break;
                    case 11:
                        type = 0x10;
                        data = "wrap_content".equalsIgnoreCase(vp.val) ? -2 : -1;
                        break;
                    default:
                        type = 0x03;
                        realString=vp.val;
                        stringPool().addString(realString);
                        break;
                }
            } else {
                type = 0x03;
                realString=attrChunk.rawValue;
                stringPool().addString(realString);
            }
        }
    }

}
