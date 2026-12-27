package io.github.abdurazaaqmohammed.domain.editor.organizer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class OrganizerConditionMatcherImpl implements OrganizerConditionMatcher {

    public OrganizerConditionMatcherImpl() {}

    @Override
        public List<String> tokens(String raw) {
            List<String> out = new ArrayList<>();
            if (raw == null) return out;
            for (String token : raw.split("[,\\s]+")) {
                String t = token.trim().toLowerCase(Locale.ROOT);
                if (!t.isEmpty()) out.add(t);
            }
            return out;
        }

    @Override
        public boolean isValidPattern(String pattern) {
            if (pattern == null) return true;
            for (String token : pattern.split("[,\\s]+")) {
                if (token.isEmpty()) continue;
                if (token.indexOf('/') >= 0 || token.indexOf('\\') >= 0) return false;
                if (token.equals(".") || token.equals("*.")) return false;
                for (int i = 0; i < token.length(); i++) {
                    if (Character.isISOControl(token.charAt(i))) return false;
                }
            }
            return true;
        }

    @Override
        public boolean matchesKeywords(String keyword, String fileName) {
            List<String> words = tokens(keyword);
            if (words.isEmpty()) return true;
            if (fileName == null) return false;
            String lower = fileName.toLowerCase(Locale.ROOT);
            for (String word : words) {
                if (!lower.contains(word)) return false;
            }
            return true;
        }

    @Override
        public boolean matchesExcludeKeywords(String excludeKeyword, String fileName) {
            List<String> words = tokens(excludeKeyword);
            if (words.isEmpty() || fileName == null) return false;
            String lower = fileName.toLowerCase(Locale.ROOT);
            for (String word : words) {
                if (lower.contains(word)) return true;
            }
            return false;
        }

    @Override
        public boolean matchesPattern(String pattern, String fileName) {
            List<String> list = tokens(pattern);
            if (list.isEmpty()) return true;
            if (fileName == null) return false;
            String lower = fileName.toLowerCase(Locale.ROOT);
            for (String token : list) {
                if (matchesToken(token, lower)) return true;
            }
            return false;
        }

    @Override
        public boolean matchesGlob(String glob, String fileName) {
            if (glob == null || fileName == null) return false;
            return globMatch(glob.toLowerCase(Locale.ROOT), fileName.toLowerCase(Locale.ROOT));
        }

    @Override
        public boolean globMatch(String pattern, String value) {
            if (pattern == null || value == null) return false;
            int p = 0, v = 0, star = -1, mark = 0;
            while (v < value.length()) {
                if (p < pattern.length()
                        && (pattern.charAt(p) == '?' || pattern.charAt(p) == value.charAt(v))) {
                    p++;
                    v++;
                } else if (p < pattern.length() && pattern.charAt(p) == '*') {
                    star = p++;
                    mark = v;
                } else if (star >= 0) {
                    p = star + 1;
                    v = ++mark;
                } else {
                    return false;
                }
            }
            while (p < pattern.length() && pattern.charAt(p) == '*') p++;
            return p == pattern.length();
        }

    @Override
        public String categoryForPattern(String pattern, String[] categoryNames, String[] categoryPatterns, String defaultCategory) {
            if (!new OrganizerRuleValidatorImpl().hasText(pattern) || categoryNames == null
                    || categoryPatterns == null) {
                return defaultCategory;
            }
            int n = Math.min(categoryNames.length, categoryPatterns.length);
            for (int i = 0; i < n; i++) {
                String name = categoryNames[i];
                if (name == null || name.equals(defaultCategory)) continue;
                if (pattern.equals(categoryPatterns[i])) return name;
            }
            return defaultCategory;
        }

    private boolean matchesToken(String token, String lowerFileName) {
                String extToken = token;
                if (extToken.startsWith("*.")) extToken = extToken.substring(2);
                else if (extToken.startsWith(".")) extToken = extToken.substring(1);
                boolean looksLikeExt = extToken.indexOf('*') < 0 && extToken.indexOf('?') < 0
                        && extToken.indexOf('/') < 0;
                if (looksLikeExt) {
                    int dot = lowerFileName.lastIndexOf('.');
                    return dot >= 0 && dot < lowerFileName.length() - 1
                            && lowerFileName.substring(dot + 1).equals(extToken);
                }
                return globMatch(token, lowerFileName);
            }

}
