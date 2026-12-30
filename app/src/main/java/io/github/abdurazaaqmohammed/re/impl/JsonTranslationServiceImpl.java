package io.github.abdurazaaqmohammed.re.impl;

import io.github.abdurazaaqmohammed.re.api.JsonTranslationService;
import io.github.abdurazaaqmohammed.re.api.TextTranslationDocument;
import io.github.abdurazaaqmohammed.re.translation.JsonTranslationEngine;

/**
 * Default {@link JsonTranslationService} backed by the re.translation engine.
 *
 * <p>The engine document type implements {@link TextTranslationDocument}
 * directly. The parse call returns it without any wrapper.
 */
public final class JsonTranslationServiceImpl implements JsonTranslationService {

    @Override
    public TextTranslationDocument parse(String rawJson) {
        return JsonTranslationEngine.parse(rawJson);
    }
}
