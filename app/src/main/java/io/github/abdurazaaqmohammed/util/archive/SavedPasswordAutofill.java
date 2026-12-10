package io.github.abdurazaaqmohammed.util.archive;

import java.util.List;

/**
 * Tries saved passwords against an archive operation before asking the user.
 *
 * <p>Each candidate is passed to the caller's operation. A password error
 * means "this candidate is not it" and the next one is tried; any other
 * failure is rethrown untouched so the real problem is not hidden behind a
 * password retry. The winning password is returned so the caller can cache
 * it for the session.
 *
 * <p>Attempts are capped: a long saved list must not multiply the cost of
 * opening a large archive by its length.
 */
public final class SavedPasswordAutofill {

    /** Candidates tried before falling back to the prompt. */
    public static final int DEFAULT_LIMIT = 8;

    @FunctionalInterface
    public interface Attempt {
        void run(char[] password) throws Exception;
    }

    private SavedPasswordAutofill() {
    }

    /**
     * Runs {@code attempt} with each candidate in order until one stops
     * raising a password error.
     *
     * @return the password that worked, or {@code null} when none did or
     *         {@code candidates} is empty
     * @throws Exception the first non-password failure from {@code attempt}
     */
    public static char[] trySaved(List<String> candidates, Attempt attempt) throws Exception {
        return trySaved(candidates, DEFAULT_LIMIT, attempt);
    }

    /**
     * Same as {@link #trySaved(List, Attempt)} with an explicit attempt cap.
     *
     * @throws IllegalArgumentException when {@code limit} is negative
     */
    public static char[] trySaved(List<String> candidates, int limit, Attempt attempt)
            throws Exception {
        if (limit < 0) throw new IllegalArgumentException("Negative attempt limit");
        if (candidates == null || attempt == null) return null;
        int tried = 0;
        for (String candidate : candidates) {
            if (tried >= limit) break;
            if (candidate == null || candidate.isEmpty()) continue;
            tried++;
            char[] password = candidate.toCharArray();
            try {
                attempt.run(password);
                return password;
            } catch (Exception e) {
                if (!ArchiveUtil.isPasswordError(e)) throw e;
            }
        }
        return null;
    }
}
