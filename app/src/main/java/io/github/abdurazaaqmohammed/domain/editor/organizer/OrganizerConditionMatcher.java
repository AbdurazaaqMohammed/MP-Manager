package io.github.abdurazaaqmohammed.domain.editor.organizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public interface OrganizerConditionMatcher {
    String DEFAULT_CATEGORY = "ALL";
    List<String> tokens(String raw);
    boolean isValidPattern(String pattern);
    boolean matchesKeywords(String keyword, String fileName);
    boolean matchesExcludeKeywords(String excludeKeyword, String fileName);
    boolean matchesPattern(String pattern, String fileName);
    boolean matchesGlob(String glob, String fileName);
    boolean globMatch(String pattern, String value);
    String categoryForPattern(String pattern, String[] categoryNames, String[] categoryPatterns, String defaultCategory);
}
