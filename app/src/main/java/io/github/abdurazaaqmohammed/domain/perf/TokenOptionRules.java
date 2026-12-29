package io.github.abdurazaaqmohammed.domain.perf;

public final class TokenOptionRules {

    public static final TokenOptionRules defaultInstance = new TokenOptionRules();

    private TokenOptionRules() {
    }

    public boolean hasCommaToken(String opts, String token) {
        for (String part : opts.split(",")) if (token.equals(part.trim())) return true;
        return false;
    }
}
