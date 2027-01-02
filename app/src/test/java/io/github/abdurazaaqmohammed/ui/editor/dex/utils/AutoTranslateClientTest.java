package io.github.abdurazaaqmohammed.ui.editor.dex.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.github.abdu.plugins.api.TranslationEnginePlugin;
import io.github.abdu.plugins.api.TranslationPluginRegistry;
import io.github.abdu.ui.editor.dex.utils.AutoTranslateClient;

public class AutoTranslateClientTest {

    @Test
    public void providersIncludeYandexBaiduAndCustomPlugin() {
        assertEquals(10, AutoTranslateClient.PROVIDER_COUNT);
        assertEquals("Yandex Cloud Translate",
                AutoTranslateClient.PROVIDER_NAMES[AutoTranslateClient.PROVIDER_YANDEX]);
        assertEquals("Baidu Translate",
                AutoTranslateClient.PROVIDER_NAMES[AutoTranslateClient.PROVIDER_BAIDU]);
        assertEquals("Custom Plugin Engine",
                AutoTranslateClient.PROVIDER_NAMES[AutoTranslateClient.PROVIDER_PLUGIN]);
        assertTrue(AutoTranslateClient.defaultEndpoint(AutoTranslateClient.PROVIDER_YANDEX)
                .contains("translate.api.cloud.yandex.net"));
        assertTrue(AutoTranslateClient.defaultEndpoint(AutoTranslateClient.PROVIDER_BAIDU)
                .contains("fanyi-api.baidu.com"));
    }

    @Test
    public void googleWebIsTheDefaultProviderAndNeedsNoKey() {
        assertEquals(AutoTranslateClient.PROVIDER_GOOGLE_WEB,
                AutoTranslateClient.DEFAULT_PROVIDER);
        assertEquals("Google Translate (web)",
                AutoTranslateClient.PROVIDER_NAMES[AutoTranslateClient.PROVIDER_GOOGLE_WEB]);
        assertEquals("https://translate.google.com/_/TranslateWebserverUi/data/batchexecute",
                AutoTranslateClient.defaultEndpoint(AutoTranslateClient.PROVIDER_GOOGLE_WEB));
        assertEquals(1, AutoTranslateClient.batchSize(AutoTranslateClient.PROVIDER_GOOGLE_WEB));
    }

    @Test
    public void googleWebLanguageNormalization() {
        assertEquals("zh-CN", AutoTranslateClient.toGoogleWebLang("zh"));
        assertEquals("zh-CN", AutoTranslateClient.toGoogleWebLang("zh-Hans"));
        assertEquals("zh-TW", AutoTranslateClient.toGoogleWebLang("zh-Hant"));
        assertEquals("zh-TW", AutoTranslateClient.toGoogleWebLang("zh_HK"));
        assertEquals("en", AutoTranslateClient.toGoogleWebLang("en-US"));
        assertEquals("pt", AutoTranslateClient.toGoogleWebLang("pt-BR"));
        assertEquals("en", AutoTranslateClient.toGoogleWebLang(""));
    }

    @Test
    public void baiduSignMatchesOfficialMd5Vector() throws Exception {
        // Official Baidu Translate API example: appid=2015063000000001, q=apple, salt=1435660288, key=12345678
        String sign = AutoTranslateClient.baiduSign(
                "2015063000000001", "apple", "1435660288", "12345678");
        assertEquals("f89f9594663708c1605f3d736d01d2d4", sign);
    }

    @Test
    public void baiduLanguageNormalizationHandlesSpecialCodes() {
        assertEquals("zh", AutoTranslateClient.toBaiduLang("zh-CN"));
        assertEquals("cht", AutoTranslateClient.toBaiduLang("zh-TW"));
        assertEquals("jp", AutoTranslateClient.toBaiduLang("ja"));
        assertEquals("kor", AutoTranslateClient.toBaiduLang("ko"));
        assertEquals("fra", AutoTranslateClient.toBaiduLang("fr"));
        assertEquals("spa", AutoTranslateClient.toBaiduLang("es"));
        assertEquals("ara", AutoTranslateClient.toBaiduLang("ar"));
    }

    @Test
    public void yandexLanguageUsesPrimarySubtag() {
        assertEquals("zh", AutoTranslateClient.toYandexLang("zh-CN"));
        assertEquals("pt", AutoTranslateClient.toYandexLang("pt-BR"));
        assertEquals("en", AutoTranslateClient.toYandexLang("en-US"));
        assertEquals("bn", AutoTranslateClient.toYandexLang("bn"));
    }

    @Test
    public void pluginResolveRequiresExactIdAndNeverFallsBack() {
        String pluginId = "test_resolve_engine";
        TranslationEnginePlugin plugin = new TranslationEnginePlugin() {
            @NonNull @Override public String id() { return pluginId; }
            @NonNull @Override public String displayName() { return "Test Resolve"; }
            @NonNull @Override
            public List<String> translate(@NonNull String targetLanguage,
                                          @NonNull List<String> texts,
                                          @Nullable String endpoint,
                                          @Nullable String apiKey,
                                          @Nullable String model) {
                return texts;
            }
        };
        TranslationPluginRegistry.register(plugin);
        try {
            assertSame(plugin, TranslationPluginRegistry.resolve(pluginId));
            assertNull(TranslationPluginRegistry.resolve("no_such_engine"));
            assertNull(TranslationPluginRegistry.resolve(null));
            assertNull(TranslationPluginRegistry.resolve(""));
        } finally {
            TranslationPluginRegistry.unregister(pluginId);
        }
    }

    @Test
    public void pluginProviderDelegatesToRegisteredTranslationEnginePlugin() throws Exception {
        String pluginId = "test_upper_engine";
        TranslationPluginRegistry.register(new TranslationEnginePlugin() {
            @NonNull @Override public String id() { return pluginId; }
            @NonNull @Override public String displayName() { return "Test Upper"; }
            @NonNull @Override
            public List<String> translate(@NonNull String targetLanguage,
                                          @NonNull List<String> texts,
                                          @Nullable String endpoint,
                                          @Nullable String apiKey,
                                          @Nullable String model) {
                List<String> out = new ArrayList<>(texts.size());
                for (String t : texts) out.add(targetLanguage + ":" + t.toUpperCase());
                return out;
            }
        });
        try {
            List<String> res = AutoTranslateClient.translate(
                    AutoTranslateClient.PROVIDER_PLUGIN, "", "", pluginId, "bn",
                    Arrays.asList("hello", "world"));
            assertEquals(Arrays.asList("bn:HELLO", "bn:WORLD"), res);
        } finally {
            TranslationPluginRegistry.unregister(pluginId);
        }
    }
}
