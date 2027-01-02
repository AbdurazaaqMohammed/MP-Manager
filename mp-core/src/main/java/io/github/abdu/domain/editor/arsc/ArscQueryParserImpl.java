package io.github.abdu.domain.editor.arsc;

public final class ArscQueryParserImpl implements ArscQueryParser {

    @Override
    public ArscQuery parse(String raw) {
        return ArscQuery.parse(raw);
    }
}
