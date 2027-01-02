package io.github.abdu.mcp;

// Extracted from McpFileTools. Name and content search operations for the MCP file tools.

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

final class McpFileSearchOps {

    private McpFileSearchOps() {
    }

    /** Builds the invalid regex message with the error index when present. */
    static String invalidRegexMessage(Exception e) {
        String message = "Invalid regex: " + e.getMessage();
        if (e instanceof PatternSyntaxException) {
            int index = ((PatternSyntaxException) e).getIndex();
            if (index >= 0) message += " (at index " + index + ")";
        }
        return message;
    }

    public static JsonObject search(McpFileTools tools, JsonObject args) throws McpJson.McpToolException {
        File root = tools.resolveChecked(McpJson.reqStr(args, "path"), false);
        String query = McpJson.reqStr(args, "query");
        boolean searchContent = McpJson.bool(args, "search_content", false);
        boolean regex = McpJson.bool(args, "regex", false);
        boolean caseSensitive = McpJson.bool(args, "case_sensitive", false);
        boolean includeHidden = McpJson.bool(args, "include_hidden", false);
        int maxResults = Math.max(1, Math.min(2000, McpJson.intVal(args, "max_results", 100)));
        long minSize = McpJson.longVal(args, "min_size", -1);
        long maxSize = McpJson.longVal(args, "max_size", -1);
        if (minSize < 0) minSize = 0;
        if (maxSize < 0) maxSize = Long.MAX_VALUE;

        Pattern namePattern = null;
        String needle = caseSensitive ? query : query.toLowerCase();
        if (regex) {
            try {
                namePattern = Pattern.compile(query, caseSensitive ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (Exception e) {
                throw new McpJson.McpToolException(invalidRegexMessage(e));
            }
        }
        JsonArray matches = new JsonArray();
        int[] truncated = {0};
        searchRecursive(root, needle, namePattern, searchContent, caseSensitive, includeHidden,
                minSize, maxSize, maxResults, matches, truncated, 0);
        JsonObject result = new JsonObject();
        result.addProperty("path", root.getPath());
        result.addProperty("query", query);
        result.addProperty("count", matches.size());
        result.addProperty("truncated", truncated[0] > 0);
        result.add("matches", matches);
        return result;
    }

    private static void searchRecursive(File dir, String needle, Pattern namePattern, boolean searchContent,
                                 boolean caseSensitive, boolean includeHidden, long minSize, long maxSize,
                                 int maxResults, JsonArray matches, int[] truncated, int depth) {
        if (matches.size() >= maxResults) {
            truncated[0]++;
            return;
        }
        if (depth > 40) return;
        File[] children = dir.listFiles();
        if (children == null) return;
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            if (matches.size() >= maxResults) {
                truncated[0]++;
                break;
            }
            if (!includeHidden && child.isHidden()) continue;
            if (child.isDirectory()) {
                searchRecursive(child, needle, namePattern, searchContent, caseSensitive, includeHidden,
                        minSize, maxSize, maxResults, matches, truncated, depth + 1);
                continue;
            }
            long size = child.length();
            if (size < minSize || size > maxSize) continue;
            boolean nameMatch;
            if (namePattern != null) {
                nameMatch = namePattern.matcher(child.getName()).find();
            } else {
                String name = caseSensitive ? child.getName() : child.getName().toLowerCase();
                nameMatch = name.contains(needle);
            }
            boolean contentMatch = false;
            if (searchContent && size <= McpFileTools.MAX_TEXT_BYTES) {
                contentMatch = fileContains(child, needle, caseSensitive);
            }
            if (nameMatch || contentMatch) {
                JsonObject match = McpFileTools.fileJson(child);
                match.addProperty("name_matched", nameMatch);
                match.addProperty("content_matched", contentMatch);
                matches.add(match);
            }
        }
    }

    private static boolean fileContains(File file, String needle, boolean caseSensitive) {
        try {
            byte[] bytes = McpFileTools.readAll(file);
            String text = new String(bytes, StandardCharsets.UTF_8);
            if (caseSensitive) return text.contains(needle);
            return text.toLowerCase().contains(needle);
        } catch (Exception e) {
            return false;
        }
    }
}
