package com.luoye.dpt.util;

import com.luoye.dpt.config.Const;
import com.luoye.dpt.model.Instruction;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Serializes the protected method metadata (method_id -> code_off) as the
 * protobuf wire format defined by code_items.proto.
 *
 * <p>Only varint and length-delimited fields exist in the schema, so this
 * class encodes them directly and avoids a protobuf runtime dependency.</p>
 *
 * @author luoyesiqiu
 */
public class MultiDexCodeUtils {

    private MultiDexCodeUtils() {
    }

    public static byte[] encodeMultiDexCode(Map<Integer, List<Instruction>> multiDexInsns) {
        ByteArrayOutputStream store = new ByteArrayOutputStream();
        writeVarintField(store, 1, Const.MULTI_DEX_CODE_VERSION);
        // Keep the output deterministic regardless of worker thread completion order.
        Map<Integer, List<Instruction>> sorted = new TreeMap<>(multiDexInsns);
        for (Map.Entry<Integer, List<Instruction>> entry : sorted.entrySet()) {
            List<Instruction> insns = entry.getValue();
            if (insns == null) {
                continue;
            }
            ByteArrayOutputStream dexCode = new ByteArrayOutputStream();
            writeVarintField(dexCode, 1, entry.getKey());
            for (Instruction ins : insns) {
                ByteArrayOutputStream methodCode = new ByteArrayOutputStream();
                writeVarintField(methodCode, 1, ins.getMethodIndex());
                writeVarintField(methodCode, 2, ins.getCodeOff());
                writeMessageField(dexCode, 2, methodCode.toByteArray());
            }
            writeMessageField(store, 2, dexCode.toByteArray());
        }
        return store.toByteArray();
    }

    public static Map<Integer, List<Instruction>> parseMultiDexCode(byte[] data) throws IOException {
        Map<Integer, List<Instruction>> result = new TreeMap<>();
        ProtoReader store = new ProtoReader(data);
        while (!store.atEnd()) {
            int[] tag = store.readTag();
            int field = tag[0];
            int wire = tag[1];
            if (field == 1 && wire == 0) {
                store.readVarint();
            } else if (field == 2 && wire == 2) {
                ProtoReader dexCode = new ProtoReader(store.readBytes());
                int dexNo = 0;
                List<Instruction> methods = new ArrayList<>();
                while (!dexCode.atEnd()) {
                    int[] dt = dexCode.readTag();
                    if (dt[0] == 1 && dt[1] == 0) {
                        dexNo = (int) dexCode.readVarint();
                    } else if (dt[0] == 2 && dt[1] == 2) {
                        ProtoReader method = new ProtoReader(dexCode.readBytes());
                        int methodId = 0;
                        int codeOff = 0;
                        while (!method.atEnd()) {
                            int[] mt = method.readTag();
                            if (mt[0] == 1 && mt[1] == 0) {
                                methodId = (int) method.readVarint();
                            } else if (mt[0] == 2 && mt[1] == 0) {
                                codeOff = (int) method.readVarint();
                            } else {
                                method.skip(mt[1]);
                            }
                        }
                        Instruction ins = new Instruction();
                        ins.setMethodIndex(methodId);
                        ins.setCodeOff(codeOff);
                        methods.add(ins);
                    } else {
                        dexCode.skip(dt[1]);
                    }
                }
                result.put(dexNo, methods);
            } else {
                store.skip(wire);
            }
        }
        return result;
    }

    /**
     * Write MultiDexCode payload to file.
     */
    public static void writeMultiDexCode(String out, Map<Integer, List<Instruction>> multiDexInsns) {
        byte[] data = encodeMultiDexCode(multiDexInsns);
        if (data.length == 0) {
            return;
        }
        try (FileOutputStream outputStream = new FileOutputStream(out)) {
            outputStream.write(data);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void writeVarintField(ByteArrayOutputStream out, int field, int value) {
        if (value == 0) {
            return;
        }
        writeVarint(out, (field << 3) | 0);
        writeVarint(out, value & 0xffffffffL);
    }

    private static void writeMessageField(ByteArrayOutputStream out, int field, byte[] data) {
        writeVarint(out, (field << 3) | 2);
        writeVarint(out, data.length);
        out.write(data, 0, data.length);
    }

    private static void writeVarint(ByteArrayOutputStream out, long value) {
        while ((value & ~0x7fL) != 0) {
            out.write((int) ((value & 0x7f) | 0x80));
            value >>>= 7;
        }
        out.write((int) value);
    }

    private static final class ProtoReader {
        private final byte[] data;
        private int pos;

        ProtoReader(byte[] data) {
            this.data = data;
        }

        boolean atEnd() {
            return pos >= data.length;
        }

        long readVarint() throws IOException {
            long result = 0;
            int shift = 0;
            while (shift < 64) {
                if (pos >= data.length) {
                    throw new IOException("truncated varint");
                }
                int b = data[pos++] & 0xff;
                result |= (long) (b & 0x7f) << shift;
                if ((b & 0x80) == 0) {
                    return result;
                }
                shift += 7;
            }
            throw new IOException("invalid varint");
        }

        int[] readTag() throws IOException {
            long tag = readVarint();
            return new int[]{(int) (tag >>> 3), (int) (tag & 7)};
        }

        byte[] readBytes() throws IOException {
            int length = (int) readVarint();
            if (length < 0 || pos + length > data.length) {
                throw new IOException("truncated field");
            }
            byte[] out = new byte[length];
            System.arraycopy(data, pos, out, 0, length);
            pos += length;
            return out;
        }

        void skip(int wireType) throws IOException {
            switch (wireType) {
                case 0:
                    readVarint();
                    break;
                case 1:
                    pos += 8;
                    break;
                case 2:
                    int length = (int) readVarint();
                    pos += length;
                    break;
                case 5:
                    pos += 4;
                    break;
                default:
                    throw new IOException("unsupported wire type " + wireType);
            }
            if (pos > data.length) {
                throw new IOException("truncated field");
            }
        }
    }
}
