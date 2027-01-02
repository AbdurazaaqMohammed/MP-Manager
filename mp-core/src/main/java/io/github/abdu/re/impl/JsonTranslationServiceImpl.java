package io.github.abdu.re.impl;

import io.github.abdu.re.api.JsonTranslationService;
import io.github.abdu.re.api.TextTranslationDocument;
import io.github.abdu.re.translation.JsonTranslationEngine;

/**
 * Default {@link JsonTranslationService} backed by the re.translation engine.
 *
 * <p>The engine document type implements {@link TextTranslationDocument}
 * directly. The parse call returns it without any wrapper.
 */
final class JsonTranslationServiceImpl implements JsonTranslationService {

    @Override
    public TextTranslationDocument parse(String rawJson) {
        return JsonTranslationEngine.parse(rawJson);
    }
}
