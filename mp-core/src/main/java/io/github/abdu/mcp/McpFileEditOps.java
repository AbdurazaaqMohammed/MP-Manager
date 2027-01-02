package io.github.abdu.mcp;

// Extracted from McpFileTools. Text replace, byte patch, and truncate edit operations.

import com.google.gson.JsonObject;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdu.util.hash.HashUtil;

final class McpFileEditOps {

    private McpFileEditOps() {
    }

    /** Replace all occurrences (literal or regex) of a substring in a text file. */
    public static JsonObject replaceText(McpFileTools tools, JsonObject args) throws McpJson.McpToolException {
        File file = tools.resolveChecked(McpJson.reqStr(args, "path"), true);
        if (!file.isFile()) {
            throw new McpJson.McpToolException("Not a file: " + file.getPath());
        }
        String oldText = McpJson.reqStr(args, "old");
        String newText = McpJson.str(args, "new", "");
        boolean regex = McpJson.bool(args, "regex", false);
        byte[] bytes = McpFileTools.readAll(file);
        if (bytes.length > McpFileTools.MAX_TEXT_BYTES) {
            throw new McpJson.McpToolException("File too large for text replace (" + bytes.length + " bytes)");
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        int count;
        if (regex) {
            Pattern pattern;
            try {
                pattern = Pattern.compile(oldText);
            } catch (Exception e) {
                throw new McpJson.McpToolException(McpFileSearchOps.invalidRegexMessage(e));
            }
            Matcher matcher = pattern.matcher(text);
            // StringBuffer overload: the StringBuilder variant is API 26+.
            StringBuffer sb = new StringBuffer();
            count = 0;
            while (matcher.find()) {
                matcher.appendReplacement(sb, Matcher.quoteReplacement(newText));
                count++;
            }
            matcher.appendTail(sb);
            text = sb.toString();
        } else {
            count = 0;
            int idx = 0;
            StringBuilder sb = new StringBuilder();
            while (true) {
                int found = text.indexOf(oldText, idx);
                if (found < 0) {
                    sb.append(text, idx, text.length());
                    break;
                }
                sb.append(text, idx, found).append(newText);
                idx = found + oldText.length();
                count++;
            }
        }
        McpFileTools.writeBytes(file, text.getBytes(StandardCharsets.UTF_8), false);
        JsonObject result = new JsonObject();
        result.addProperty("path", file.getPath());
        result.addProperty("replaced", count);
        result.addProperty("size", file.length());
        return result;
    }

    /** Patch raw bytes by hex, either at an offset or by searching for old_hex. */
    public static JsonObject patchBytes(McpFileTools tools, JsonObject args) throws McpJson.McpToolException {
        File file = tools.resolveChecked(McpJson.reqStr(args, "path"), true);
        if (!file.isFile()) {
            throw new McpJson.McpToolException("Not a file: " + file.getPath());
        }
        String hex = McpJson.reqStr(args, "hex").replaceAll("[^0-9a-fA-F]", "");
        if (hex.isEmpty() || hex.length() % 2 != 0) {
            throw new McpJson.McpToolException("hex must be a valid even-length hex string");
        }
        byte[] patch = new byte[hex.length() / 2];
        for (int i = 0; i < patch.length; i++) {
            patch[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        }
        String oldHex = McpJson.str(args, "old_hex", null);
        byte[] data = McpFileTools.readAll(file);
        long position;
        if (oldHex != null && !oldHex.isEmpty()) {
            String clean = oldHex.replaceAll("[^0-9a-fA-F]", "");
            byte[] search = new byte[clean.length() / 2];
            for (int i = 0; i < search.length; i++) {
                search[i] = (byte) Integer.parseInt(clean.substring(i * 2, i * 2 + 2), 16);
            }
            int found = -1;
            for (int i = 0; i + search.length <= data.length; i++) {
                boolean eq = true;
                for (int j = 0; j < search.length; j++) {
                    if (data[i + j] != search[j]) {
                        eq = false;
                        break;
                    }
                }
                if (eq) {
                    found = i;
                    break;
                }
            }
            if (found < 0) {
                throw new McpJson.McpToolException("old_hex not found in file");
            }
            position = found;
        } else {
            position = McpJson.longVal(args, "offset", 0);
        }
        if (position < 0 || position + patch.length > data.length) {
            throw new McpJson.McpToolException("Patch range out of bounds (file size " + data.length + ")");
        }
        byte[] oldBytes = Arrays.copyOfRange(data, (int) position, (int) position + patch.length);
        System.arraycopy(patch, 0, data, (int) position, patch.length);
        McpFileTools.writeBytes(file, data, false);
        JsonObject result = new JsonObject();
        result.addProperty("path", file.getPath());
        result.addProperty("offset", position);
        result.addProperty("old_hex", HashUtil.toHex(oldBytes));
        result.addProperty("new_hex", HashUtil.toHex(patch));
        return result;
    }

    /** Truncate or extend a file to an exact size. */
    public static JsonObject truncateBytes(McpFileTools tools, JsonObject args) throws McpJson.McpToolException {
        File file = tools.resolveChecked(McpJson.reqStr(args, "path"), true);
        if (!file.isFile()) {
            throw new McpJson.McpToolException("Not a file: " + file.getPath());
        }
        long size = McpJson.longVal(args, "size", -1);
        if (size < 0) throw new McpJson.McpToolException("size must be >= 0");
        try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
            raf.setLength(size);
        } catch (IOException e) {
            throw new McpJson.McpToolException("Truncate failed: " + e.getMessage());
        }
        JsonObject result = new JsonObject();
        result.addProperty("path", file.getPath());
        result.addProperty("size", file.length());
        return result;
    }
}
