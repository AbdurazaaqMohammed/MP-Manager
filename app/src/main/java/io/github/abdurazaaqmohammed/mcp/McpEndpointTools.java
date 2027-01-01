package io.github.abdurazaaqmohammed.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointEntry;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.ApkEndpointReport;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointCategory;
import io.github.abdurazaaqmohammed.domain.apk.endpoints.EndpointEvidence;

/**
 * MCP endpoint extraction. Reads URL and API path string literals from every
 * dex file, the resources.arsc global string pool, and Flutter Dart libraries.
 */
public final class McpEndpointTools {

    private final McpApkTools apkTools;

    public McpEndpointTools(McpApkTools apkTools) {
        this.apkTools = apkTools;
    }

    public JsonObject extractEndpoints(JsonObject args) throws McpJson.McpToolException {
        String path = McpJson.str(args, "path", null);
        McpApkSessions.Session session = null;
        File apk;
        if (path != null && !path.isEmpty()) {
            apk = apkTools.resolvePath(path, false);
        } else {
            session = apkTools.session(args);
            apk = session.workApk;
        }
        if (!apk.isFile()) {
            throw new McpJson.McpToolException("APK not found: " + apk.getPath());
        }
        String filter = McpJson.str(args, "filter", null);
        EndpointCategory category;
        try {
            category = EndpointCategory.fromApiName(McpJson.str(args, "category", "all"));
        } catch (IllegalArgumentException e) {
            throw new McpJson.McpToolException(e.getMessage());
        }
        int maxResults = Math.max(1, Math.min(5000, McpJson.intVal(args, "max_results", 500)));
        ApkEndpointReport report;
        try {
            report = ServiceLocator.get().apkToolsEndpoints().extract(apk);
        } catch (Exception e) {
            throw new McpJson.McpToolException("Endpoint extraction failed: " + e.getMessage());
        }
        List<ApkEndpointEntry> matched = ServiceLocator.get().apkToolsEndpoints()
                .filter(report, filter, category);
        JsonArray results = new JsonArray();
        int returned = Math.min(matched.size(), maxResults);
        for (int i = 0; i < returned; i++) {
            ApkEndpointEntry entry = matched.get(i);
            JsonObject item = new JsonObject();
            item.addProperty("endpoint", entry.endpoint());
            item.addProperty("category", entry.category().apiName());
            JsonArray evidence = new JsonArray();
            for (EndpointEvidence found : entry.evidence()) {
                JsonObject source = new JsonObject();
                source.addProperty("source", found.source());
                if (!found.className().isEmpty()) source.addProperty("class", found.className());
                if (!found.methodName().isEmpty()) source.addProperty("method", found.methodName());
                source.addProperty("display", found.display());
                evidence.add(source);
            }
            item.add("evidence", evidence);
            results.add(item);
        }
        JsonObject result = new JsonObject();
        if (session != null) {
            result.addProperty("session", session.id);
        } else {
            result.addProperty("path", apk.getPath());
        }
        result.addProperty("dex_files", report.dexFilesScanned());
        result.addProperty("dex_strings", report.dexStringsScanned());
        result.addProperty("arsc_strings", report.arscStringsScanned());
        result.addProperty("resources_arsc", report.resourcesArscPresent());
        result.addProperty("dart_files", report.dartFilesScanned());
        result.addProperty("dart_strings", report.dartStringsScanned());
        result.addProperty("urls", report.urlCount());
        result.addProperty("endpoints", report.endpointCount());
        result.addProperty("total", matched.size());
        result.addProperty("returned", returned);
        result.addProperty("truncated", matched.size() > returned);
        result.add("results", results);
        return result;
    }
}
