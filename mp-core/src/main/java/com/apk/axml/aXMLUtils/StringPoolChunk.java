package com.apk.axml.aXMLUtils;

import android.annotation.SuppressLint;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.RequiresApi;

import com.apk.axml.aXMLEncoder;
import com.apk.axml.serializableItems.ResEntry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;

public class StringPoolChunk extends Chunk<StringPoolChunk.H> {

    ArrayList<RawString> rawStrings;
    int[] stylesOffset;
    public enum Encoding {
        UNICODE,
        UTF8
    }
    private int[] stringsOffset;

    Encoding encoding = aXMLEncoder.Config.encoding;

    public void setEncoding(Encoding encoding) {
        if (encoding != null) this.encoding = encoding;
    }

    private AttributeIdIndex attributeIds = new AttributeIdIndex(null);

    /**
     * Attribute ids of the APK being edited. Preferences are read when the
     * string is added, so this has to be set before the document is parsed.
     */
    public void setResourceEntries(List<ResEntry> entries) {
        attributeIds = new AttributeIdIndex(entries);
    }

    public StringPoolChunk(Chunk parent) {
        super(parent);
    }

    public class H extends Chunk.Header {
        public int stringCount;
        public int styleCount;
        public int flags;
        public int stringPoolOffset;
        public int stylePoolOffset;

        public H() {
            super(ChunkType.StringPool);
        }

        @Override
        public void writeEx(IntWriter w) throws IOException {
            w.write(stringCount);
            w.write(styleCount);
            w.write(flags);
            w.write(stringPoolOffset);
            w.write(stylePoolOffset);
        }
    }

    public static class RawString {

        StringItem origin;
        char[] cdata;
        byte[] bdata;

        int length() {
            if (cdata != null) return cdata.length;
            return origin.string.length();
        }

        int padding() {
            if (cdata != null) {
                return (cdata.length*2+4)&2;
            }else{
                return 0;
            }
        }

        // ResStringPool length words are one byte below 128, two bytes
        // (high bit set first) at or above it.
        private static int lengthHeaderSize(int len) {
            return len < 128 ? 1 : 2;
        }

        private void writeLength(IntWriter w, int len) throws IOException {
            if (len < 128) {
                w.write((byte)len);
            } else {
                w.write((byte)(0x80 | (len >> 8)));
                w.write((byte)(len & 0xFF));
            }
        }

        int size() {
            if (cdata != null) {
                return cdata.length*2+4+padding();
            }else{
                return lengthHeaderSize(length()) + lengthHeaderSize(bdata.length) + bdata.length + 1 + padding();
            }
        }

        void write(IntWriter w) throws IOException {
            int pos = w.getPos();
            if (cdata != null) {
                w.write((short)length());
                for (char c:cdata) w.write(c);
                w.write((short)0);
                if (padding() == 2)w.write((short)0);
            } else {
                writeLength(w, length());
                writeLength(w, bdata.length);
                for (byte c:bdata) w.write(c);
                w.write((byte)0);
                int p = padding();
                for (int i=0; i<p; ++i) w.write((byte)0);
            }
            assert size() == w.getPos()-pos:size()+","+(w.getPos()-pos);
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.KITKAT)
    @Override
    public void preWrite() {
        rawStrings = new ArrayList<>();
        LinkedList<Integer> offsets= new LinkedList<>();
        int off=0;
        int i=0;
        if (encoding == Encoding.UNICODE) {
            for (LinkedList<StringItem> ss: map.values()) {
                for (StringItem s:ss) {
                    RawString r = new RawString();
                    r.cdata = s.string.toCharArray();
                    r.origin = s;
                    rawStrings.add(r);
                }
            }
        } else {
            for (LinkedList<StringItem> ss: map.values()) {
                for (StringItem s:ss) {
                    RawString r = new RawString();
                    r.bdata = s.string.getBytes(StandardCharsets.UTF_8);
                    r.origin = s;
                    rawStrings.add(r);
                }
            }

        }
        Collections.sort(rawStrings, (lhs, rhs) -> {
            int l = lhs.origin.id;
            int r = rhs.origin.id;
            if (l == -1) l = Integer.MAX_VALUE;
            if (r == -1) r = Integer.MAX_VALUE;
            return l - r;
        });
        for (RawString r:rawStrings) {
            offsets.add(off);
            off += r.size();
        }
        header.stringCount = rawStrings.size();
        header.styleCount = 0;
        int unpaddedSize = off + header.headerSize + header.stringCount * 4 + header.styleCount * 4;
        int rem = unpaddedSize % 4;
        int pad = rem == 0 ? 0 : 4 - rem;
        header.size = unpaddedSize + pad;
        header.stringPoolOffset = offsets.size() * 4 + header.headerSize;
        header.stylePoolOffset = 0;
        stringsOffset = new int[offsets.size()];
        if (encoding == Encoding.UTF8) header.flags |= 0x100;
        for (int x:offsets) stringsOffset[i++] = x;
        stylesOffset = new int[0];
    }

    @Override
    public void writeEx(IntWriter w) throws IOException {
        for (int i:stringsOffset) w.write(i);
        for (int i:stylesOffset) w.write(i);
        for (RawString r:rawStrings) r.write(w);
        int rem = header.size - (header.headerSize + header.stringCount * 4 + header.styleCount * 4 + (rawStrings.isEmpty() ? 0 : stringsOffset[stringsOffset.length - 1] + rawStrings.get(rawStrings.size() - 1).size()));
        for (int i = 0; i < rem; i++) w.write((byte) 0);
    }

    public class StringItem {
        public String namespace;
        public final String string;
        public int id =- 1;

        public StringItem(String s) {
            string = s;
            namespace = null;
        }

        public StringItem(String namespace,String s) {
            string = s;
            this.namespace=namespace;
            genId();
        }

        public void setNamespace(String namespace) {
            this.namespace = namespace;
            genId();
        }

        @SuppressLint("DiscouragedApi")
        public void genId() {
            if (namespace == null) return;
            boolean host = StringPoolChunk.this.hasContext();
            String pkg="http://schemas.android.com/apk/res-auto".equals(namespace)?(host?getContext().getPackageName():null):
                    namespace.startsWith("http://schemas.android.com/apk/res/")?namespace.substring("http://schemas.android.com/apk/res/".length()):null;
            int resolved = -1;
            if (host && "android".equals(pkg)) {
                resolved = getContext().getResources().getIdentifier(string,"attr","android");
            }
            if (resolved <= 0 && "android".equals(pkg)) {
                // No context (or the host package has no framework table):
                // restore the framework id from the static table the decoder
                // uses for ResourceMap-only names, so android attrs keep
                // their ids in the written ResourceMap.
                resolved = com.apk.axml.aXMLDecoder.frameworkAttrId(string);
            }
            if (resolved <= 0 && pkg != null) {
                // The manifest being edited need not belong to this process, so
                // the resource table of the opened APK is the authoritative
                // name to id source for its own attributes. Only res/*
                // namespaces have a package to look up; custom namespaces
                // must not inherit an id by bare name match.
                resolved = attributeIds.find(string);
                if (resolved <= 0 && host) {
                    resolved = getContext().getResources().getIdentifier(string,"attr",pkg);
                }
            }
            id = resolved > 0 ? resolved : -1;
        }
    }

    private final HashMap<String,LinkedList<StringItem>> map = new HashMap<>();
    private String preHandleString(String s) {
        return s;
    }
    public void addString(String s) {
        s = preHandleString(s);
        LinkedList<StringItem> list = map.get(s);
        if (list == null) map.put(s, list= new LinkedList<>());
        if (!list.isEmpty()) return;
        StringItem item = new StringItem(s);
        list.add(item);
    }

    public void addString(String namespace, String s) {
        namespace = preHandleString(namespace);
        s = preHandleString(s);
        LinkedList<StringItem> list = map.get(s);
        if (list == null) map.put(s, list = new LinkedList<>());
        for (StringItem e:list) if (e.namespace == null||e.namespace.equals(namespace)) {
            e.setNamespace(namespace);
            return;
        }
        StringItem item = new StringItem(namespace,s);
        list.add(item);
    }

    @Override
    public int stringIndex(String namespace, String s) {
        namespace = preHandleString(namespace);
        s = preHandleString(s);
        if (s == null) return -1;
        int l=rawStrings.size();
        for (int i=0; i<l; ++i) {
            StringItem item = rawStrings.get(i).origin;
            if (s.equals(item.string)&&(TextUtils.isEmpty(namespace)||namespace.equals(item.namespace))) return i;
        }
        if (TextUtils.isEmpty(s)) return -1;
        throw new RuntimeException("String: '"+s+"' not found");
    }

}
