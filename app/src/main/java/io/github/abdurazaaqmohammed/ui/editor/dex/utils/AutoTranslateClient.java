package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.plugins.api.TranslationEnginePlugin;
import io.github.abdurazaaqmohammed.plugins.api.TranslationPluginRegistry;
import okhttp3.Call;
import okhttp3.FormBody;
import okhttp3.Headers;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/**
 * Translation API client for the MT-style translation mode. Supports several
 * providers the user can pick from (each with its own API key / endpoint):
 *
 * - LibreTranslate (self-hostable; some instances need a key)
 * - DeepL API (free + pro endpoints)
 * - Google Cloud Translation v2
 * - Google Translate web interface (no API key needed; the default)
 * - Any OpenAI-compatible chat completions endpoint (OpenAI, local LLM
 *   servers, aggregators)
 *
 * All requests are synchronous; callers run them on background threads.
 * Batching: DeepL/Google/LibreTranslate take arrays natively, OpenAI gets a
 * small JSON-array prompt.
 */
public final class AutoTranslateClient {

    public static final int PROVIDER_LIBRE = 0;
    public static final int PROVIDER_DEEPL_FREE = 1;
    public static final int PROVIDER_DEEPL_PRO = 2;
    public static final int PROVIDER_GOOGLE = 3;
    public static final int PROVIDER_OPENAI = 4;
    public static final int PROVIDER_DICTIONARY = 5;
    public static final int PROVIDER_YANDEX = 6;
    public static final int PROVIDER_BAIDU = 7;
    public static final int PROVIDER_PLUGIN = 8;
    /** Google Translate web interface. It needs no API key. */
    public static final int PROVIDER_GOOGLE_WEB = 9;
    public static final int PROVIDER_COUNT = 10;
    /** Provider selected when the user has not saved a choice yet. */
    public static final int DEFAULT_PROVIDER = PROVIDER_GOOGLE_WEB;

    public static final String[] PROVIDER_NAMES = {
            "LibreTranslate",
            "DeepL API (free)",
            "DeepL API (pro)",
            "Google Cloud Translate",
            "OpenAI-compatible",
            "Saved dictionary",
            "Yandex Cloud Translate",
            "Baidu Translate",
            "Custom Plugin Engine",
            "Google Translate (web)",
    };

    public static final String[] PROVIDER_DEFAULT_ENDPOINTS = {
            "https://libretranslate.com/translate",
            "https://api-free.deepl.com/v2/translate",
            "https://api.deepl.com/v2/translate",
            "https://translation.googleapis.com/language/translate/v2",
            "https://api.openai.com/v1/chat/completions",
            "",
            "https://translate.api.cloud.yandex.net/translate/v2/translate",
            "https://fanyi-api.baidu.com/api/trans/vip/translate",
            "",
            "https://translate.google.com/_/TranslateWebserverUi/data/batchexecute",
    };

    // The web endpoint translates one text per request.
    public static final int[] PROVIDER_BATCH_SIZES = {25, 50, 50, 100, 10, 500, 25, 10, 25, 1};

    private AutoTranslateClient() {
    }

    public static String defaultEndpoint(int provider) {
        if (provider < 0 || provider >= PROVIDER_DEFAULT_ENDPOINTS.length) return "";
        return PROVIDER_DEFAULT_ENDPOINTS[provider];
    }

    public static int batchSize(int provider) {
        if (provider < 0 || provider >= PROVIDER_BATCH_SIZES.length) return 20;
        return PROVIDER_BATCH_SIZES[provider];
    }

    private static volatile OkHttpClient sharedClient;

    private static OkHttpClient client() {
        OkHttpClient c = sharedClient;
        if (c == null) {
            synchronized (AutoTranslateClient.class) {
                c = sharedClient;
                if (c == null) {
                    c = new OkHttpClient.Builder()
                            .connectTimeout(20, TimeUnit.SECONDS)
                            .readTimeout(120, TimeUnit.SECONDS)
                            .writeTimeout(60, TimeUnit.SECONDS)
                            .build();
                    sharedClient = c;
                }
            }
        }
        return c;
    }

    /**
     * Translates {@code texts} in order. {@code target} is a language code
     * (e.g. "en", "ru"); source is always auto-detect.
     *
     * @return the translations in the same order
     * @throws Exception on network/HTTP/parsing failure with a readable message
     */
    public static List<String> translate(int provider, String endpoint, String apiKey,
                                         String model, String target, List<String> texts)
            throws Exception {
        return translate(provider, endpoint, apiKey, model, target, texts, null);
    }

    public static List<String> translate(int provider, String endpoint, String apiKey,
                                         String model, String target, List<String> texts,
                                         TransferControl control)
            throws Exception {
        List<String> out = new ArrayList<>(texts.size());
        int chunk = batchSize(provider);
        for (int start = 0; start < texts.size(); start += chunk) {
            if (control != null) control.checkpoint();
            List<String> part = texts.subList(start, Math.min(start + chunk, texts.size()));
            out.addAll(translateChunk(provider, endpoint, apiKey, model, target, part, control));
        }
        return out;
    }

    private static List<String> translateChunk(int provider, String endpoint, String apiKey,
                                               String model, String target, List<String> texts,
                                               TransferControl control)
            throws Exception {
        JSONObject body = new JSONObject();
        switch (provider) {
            case PROVIDER_LIBRE: {
                JSONArray q = new JSONArray();
                for (String t : texts) q.put(t);
                body.put("q", q);
                body.put("source", "auto");
                body.put("target", target);
                body.put("format", "text");
                if (apiKey != null && !apiKey.isEmpty()) body.put("api_key", apiKey);
                JSONArray out = postJson(endpoint, body, null, control);
                List<String> result = new ArrayList<>();
                for (int i = 0; i < out.length(); i++) {
                    result.add(out.getJSONObject(i).optString("translatedText", texts.get(i)));
                }
                return result;
            }
            case PROVIDER_DEEPL_FREE:
            case PROVIDER_DEEPL_PRO: {
                JSONArray q = new JSONArray();
                for (String t : texts) q.put(t);
                body.put("text", q);
                body.put("target_lang", target.toUpperCase(Locale.ROOT));
                Headers headers = Headers.of("Authorization", "DeepL-Auth-Key " + apiKey);
                JSONObject response = new JSONObject(postJsonRaw(endpoint, body, headers, null, control));
                JSONArray translations = response.getJSONArray("translations");
                List<String> result = new ArrayList<>();
                for (int i = 0; i < translations.length(); i++) {
                    result.add(translations.getJSONObject(i).optString("text", texts.get(i)));
                }
                return result;
            }
            case PROVIDER_GOOGLE: {
                JSONArray q = new JSONArray();
                for (String t : texts) q.put(t);
                body.put("q", q);
                body.put("target", target);
                body.put("format", "text");
                String url = endpoint + (endpoint.contains("?") ? "&" : "?") + "key=" + apiKey;
                JSONObject response = new JSONObject(postJsonRaw(url, body, null, null, control));
                JSONArray translations = response.getJSONObject("data").getJSONArray("translations");
                List<String> result = new ArrayList<>();
                for (int i = 0; i < translations.length(); i++) {
                    result.add(translations.getJSONObject(i).optString("translatedText", texts.get(i)));
                }
                return result;
            }
            case PROVIDER_OPENAI: {
                JSONArray stringsJson = new JSONArray();
                for (String t : texts) stringsJson.put(t);
                body.put("model", model == null || model.isEmpty() ? "gpt-4o-mini" : model);
                body.put("temperature", 0);
                body.put("response_format", new JSONObject("{\"type\":\"json_object\"}"));
                JSONArray messages = new JSONArray();
                messages.put(new JSONObject().put("role", "system").put("content",
                        "You are a translation engine. Translate every string in the user's JSON array "
                                + "to the language with code '" + target + "'. Respond with JSON: "
                                + "{\"translations\": [\"...\"]} keeping the same order and count. "
                                + "Do not add commentary. Preserve formatting and placeholders."));
                messages.put(new JSONObject().put("role", "user").put("content", stringsJson.toString()));
                body.put("messages", messages);
                Headers headers = Headers.of("Authorization", "Bearer " + apiKey);
                JSONObject response = new JSONObject(postJsonRaw(endpoint, body, headers, null, control));
                String content = response.getJSONArray("choices").getJSONObject(0)
                        .getJSONObject("message").optString("content", "");
                String trimmed = content.trim();
                if (trimmed.startsWith("```")) {
                    trimmed = trimmed.replaceFirst("^```(json)?", "").replaceFirst("```$", "").trim();
                }
                JSONObject parsed = new JSONObject(trimmed);
                JSONArray translations = parsed.optJSONArray("translations");
                if (translations == null) {
                    throw new Exception("Translation service returned unexpected JSON");
                }
                List<String> result = new ArrayList<>();
                for (int i = 0; i < translations.length() && i < texts.size(); i++) {
                    result.add(translations.optString(i, texts.get(i)));
                }
                while (result.size() < texts.size()) result.add(texts.get(result.size()));
                return result;
            }
            case PROVIDER_YANDEX: {
                String authValue = apiKey == null ? "" : apiKey.trim();
                if (authValue.isEmpty()) {
                    throw new Exception("Yandex Translate requires an API key");
                }
                JSONArray q = new JSONArray();
                for (String t : texts) q.put(t);
                body.put("texts", q);
                body.put("targetLanguageCode", toYandexLang(target));
                if (model != null && !model.isEmpty() && !"gpt-4o-mini".equals(model)) {
                    body.put("folderId", model.trim());
                }
                if (!authValue.startsWith("Bearer ") && !authValue.startsWith("Api-Key ")) {
                    authValue = authValue.startsWith("t1.") ? "Bearer " + authValue : "Api-Key " + authValue;
                }
                Headers headers = Headers.of("Authorization", authValue);
                JSONObject response = new JSONObject(postJsonRaw(endpoint, body, headers, null, control));
                JSONArray translations = response.getJSONArray("translations");
                List<String> result = new ArrayList<>();
                for (int i = 0; i < translations.length() && i < texts.size(); i++) {
                    result.add(translations.getJSONObject(i).optString("text", texts.get(i)));
                }
                while (result.size() < texts.size()) result.add(texts.get(result.size()));
                return result;
            }
            case PROVIDER_BAIDU: {
                String appId = (model != null && !model.isEmpty() && !"gpt-4o-mini".equals(model))
                        ? model.trim() : "";
                String secretKey = apiKey == null ? "" : apiKey.trim();
                if (appId.isEmpty() && secretKey.contains(":")) {
                    int idx = secretKey.indexOf(':');
                    appId = secretKey.substring(0, idx).trim();
                    secretKey = secretKey.substring(idx + 1).trim();
                }
                if (appId.isEmpty() || secretKey.isEmpty()) {
                    throw new Exception("Baidu Translate requires App ID (in Model/App ID) and Secret Key (or appId:secretKey in API key)");
                }
                StringBuilder joined = new StringBuilder();
                for (int i = 0; i < texts.size(); i++) {
                    if (i > 0) joined.append('\n');
                    joined.append(texts.get(i).replace('\n', ' '));
                }
                String query = joined.toString();
                String salt = String.valueOf(System.currentTimeMillis());
                String sign = baiduSign(appId, query, salt, secretKey);
                FormBody form = new FormBody.Builder(StandardCharsets.UTF_8)
                        .add("q", query)
                        .add("from", "auto")
                        .add("to", toBaiduLang(target))
                        .add("appid", appId)
                        .add("salt", salt)
                        .add("sign", sign)
                        .build();
                JSONObject response = new JSONObject(postFormRaw(endpoint, form));
                if (response.has("error_code")) {
                    throw new Exception("Baidu error " + response.optString("error_code")
                            + ": " + response.optString("error_msg"));
                }
                JSONArray transResult = response.getJSONArray("trans_result");
                if (transResult.length() != texts.size()) {
                    // Baidu joins all texts into one newline-separated query.
                    // A short, long, blank-dropped, or multiline-split result
                    // cannot be mapped back by index. Fail instead of
                    // applying translations to the wrong strings.
                    throw new Exception("Baidu returned " + transResult.length()
                            + " translations for " + texts.size() + " texts");
                }
                List<String> result = new ArrayList<>(texts.size());
                for (int i = 0; i < texts.size(); i++) {
                    if (i < transResult.length()) {
                        result.add(transResult.getJSONObject(i).optString("dst", texts.get(i)));
                    } else {
                        result.add(texts.get(i));
                    }
                }
                return result;
            }
            case PROVIDER_GOOGLE_WEB: {
                String url = endpoint == null || endpoint.trim().isEmpty()
                        ? PROVIDER_DEFAULT_ENDPOINTS[PROVIDER_GOOGLE_WEB] : endpoint.trim();
                String targetLang = toGoogleWebLang(target);
                List<String> result = new ArrayList<>(texts.size());
                for (String text : texts) {
                    result.add(googleWebTranslate(url, text, targetLang, control));
                }
                return result;
            }
            case PROVIDER_PLUGIN: {
                TranslationEnginePlugin plugin = TranslationPluginRegistry.resolve(model);
                if (plugin != null) {
                    return plugin.translate(target, texts, endpoint, apiKey, model);
                }
                if (endpoint == null || endpoint.trim().isEmpty()) {
                    throw new Exception("No translation plugin registered and no custom endpoint configured");
                }
                JSONArray q = new JSONArray();
                for (String t : texts) q.put(t);
                body.put("target", target);
                body.put("texts", q);
                Headers headers = (apiKey != null && !apiKey.trim().isEmpty())
                        ? Headers.of("Authorization", "Bearer " + apiKey.trim())
                        : null;
                JSONObject response = new JSONObject(postJsonRaw(endpoint.trim(), body, headers, null, control));
                JSONArray translations = response.optJSONArray("translations");
                if (translations == null && response.has("data")) {
                    translations = response.getJSONObject("data").optJSONArray("translations");
                }
                if (translations == null) {
                    throw new Exception("Plugin endpoint did not return a 'translations' array");
                }
                List<String> result = new ArrayList<>(texts.size());
                for (int i = 0; i < texts.size(); i++) {
                    result.add(i < translations.length()
                            ? translations.optString(i, texts.get(i)) : texts.get(i));
                }
                return result;
            }
            default:
                throw new Exception("Unknown translation provider");
        }
    }

    private static JSONArray postJson(String url, JSONObject body,
                                      Headers headers, TransferControl control) throws Exception {
        return new JSONArray(postJsonRaw(url, body, headers, null, control));
    }

    private static String postJsonRaw(String url, JSONObject body,
                                      Headers headers, Integer timeoutOverride,
                                      TransferControl control) throws Exception {
        if (control != null) control.checkpoint();
        OkHttpClient base = client();
        OkHttpClient httpClient = (timeoutOverride != null && timeoutOverride > 0)
                ? base.newBuilder().readTimeout(timeoutOverride, TimeUnit.SECONDS).build()
                : base;
        Request.Builder request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(body.toString(), MediaType.parse("application/json")));
        if (headers != null) request.headers(headers);
        return executeRequest(httpClient, request.build(), control);
    }

    private static String executeRequest(OkHttpClient httpClient, Request request,
                                         TransferControl control) throws Exception {
        final Call call = httpClient.newCall(request);
        TransferControl.Listener cancelListener = new TransferControl.Listener() {
            @Override
            public void onCancel() {
                call.cancel();
            }
        };
        if (control != null) control.addListener(cancelListener);
        try (Response response = call.execute()) {
            if (control != null) control.checkpoint();
            String text = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                String detail = text;
                try {
                    JSONObject json = new JSONObject(text);
                    if (json.has("error") && json.getJSONObject("error").has("message")) {
                        detail = json.getJSONObject("error").optString("message");
                    } else if (json.has("error")) {
                        detail = String.valueOf(json.get("error"));
                    } else if (json.has("message")) {
                        detail = json.optString("message");
                    }
                } catch (Exception ignored) {
                }
                throw new Exception("HTTP " + response.code() + (detail.isEmpty() ? "" : ": " + detail));
            }
            return text;
        } catch (Exception e) {
            if (control != null && control.isCancelled()) {
                throw new TransferCancelledException("Translation cancelled");
            }
            throw e;
        } finally {
            if (control != null) control.removeListener(cancelListener);
        }
    }

    private static String postFormRaw(String url, FormBody form) throws Exception {
        Request request = new Request.Builder().url(url).post(form).build();
        return executeRequest(client(), request, null);
    }

    /** Builds the {@code f.req} value that the Google Translate web endpoint expects. */
    static String googleWebRequest(String text, String sourceLanguage, String targetLanguage) {
        String source = sourceLanguage == null || sourceLanguage.trim().isEmpty()
                ? "auto" : sourceLanguage.trim();
        JSONArray triple = new JSONArray().put(text).put(source).put(targetLanguage);
        JSONArray argument = new JSONArray().put(triple);
        JSONArray call = new JSONArray().put("MkEWBc").put(argument.toString());
        return new JSONArray().put(new JSONArray().put(call)).toString();
    }

    /**
     * Reads the translated text from a Google Translate web response.
     *
     * @throws Exception when the response has no translation payload
     */
    static String parseGoogleWebResponse(String raw) throws Exception {
        if (raw == null || raw.trim().isEmpty()) {
            throw new Exception("Empty response from Google Translate");
        }
        String body = raw;
        if (body.startsWith(")]}'")) {
            int newline = body.indexOf('\n');
            body = newline >= 0 ? body.substring(newline + 1) : "";
        }
        for (String line : body.split("\n")) {
            String candidate = line.trim();
            if (!candidate.startsWith("[")) continue;
            JSONArray outer;
            try {
                outer = new JSONArray(candidate);
            } catch (Exception e) {
                continue;
            }
            for (int i = 0; i < outer.length(); i++) {
                JSONArray entry = outer.optJSONArray(i);
                if (entry == null || entry.length() < 3) continue;
                if (!"MkEWBc".equals(entry.optString(1))) continue;
                String payload = entry.optString(2, "");
                if (payload.isEmpty()) continue;
                String translated = extractGoogleWebText(new JSONArray(payload));
                if (translated != null) return translated;
            }
        }
        throw new Exception("Could not parse the Google Translate response");
    }

    private static String extractGoogleWebText(JSONArray payload) {
        try {
            JSONArray segments = payload.getJSONArray(1).getJSONArray(0)
                    .getJSONArray(0).getJSONArray(5);
            StringBuilder translated = new StringBuilder();
            for (int i = 0; i < segments.length(); i++) {
                JSONArray segment = segments.optJSONArray(i);
                if (segment != null) translated.append(segment.optString(0, ""));
            }
            return translated.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static String googleWebTranslate(String url, String text, String targetLanguage,
                                             TransferControl control) throws Exception {
        FormBody form = new FormBody.Builder(StandardCharsets.UTF_8)
                .add("f.req", googleWebRequest(text, "auto", targetLanguage))
                .build();
        Request request = new Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 10; Mobile)")
                .post(form)
                .build();
        String translated = parseGoogleWebResponse(executeRequest(client(), request, control));
        return translated.isEmpty() ? text : translated;
    }

    public static String baiduSign(String appId, String query, String salt, String secretKey)
            throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest((appId + query + salt + secretKey).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            hex.append(Character.forDigit((b >> 4) & 0xF, 16));
            hex.append(Character.forDigit(b & 0xF, 16));
        }
        return hex.toString();
    }

    public static String toYandexLang(String target) {
        if (target == null || target.trim().isEmpty()) return "en";
        String norm = target.trim().toLowerCase(Locale.ROOT);
        int sep = norm.indexOf('-');
        if (sep < 0) sep = norm.indexOf('_');
        // Yandex rejects regional subtags such as zh-CN or pt-BR.
        return sep > 0 ? norm.substring(0, sep) : norm;
    }

    public static String toGoogleWebLang(String target) {
        if (target == null || target.trim().isEmpty()) return "en";
        String norm = target.trim().replace('_', '-');
        String lower = norm.toLowerCase(Locale.ROOT);
        if (lower.startsWith("zh")) {
            if (lower.contains("tw") || lower.contains("hk") || lower.contains("hant")) {
                return "zh-TW";
            }
            return "zh-CN";
        }
        int sep = norm.indexOf('-');
        return sep > 0 ? norm.substring(0, sep) : norm;
    }

    public static String toBaiduLang(String target) {
        if (target == null || target.trim().isEmpty()) return "en";
        String norm = target.trim().toLowerCase(Locale.ROOT);
        switch (norm) {
            case "zh":
            case "zh-cn":
            case "zh-hans":
                return "zh";
            case "zh-tw":
            case "zh-hk":
            case "zh-hant":
                return "cht";
            case "ja":
                return "jp";
            case "ko":
                return "kor";
            case "fr":
                return "fra";
            case "es":
                return "spa";
            case "ar":
                return "ara";
            case "vi":
                return "vie";
            default:
                return norm;
        }
    }
}
