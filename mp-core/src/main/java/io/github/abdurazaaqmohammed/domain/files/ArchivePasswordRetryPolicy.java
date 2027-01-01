package io.github.abdurazaaqmohammed.domain.files;

/**
 * Pure decision rules for the archive-extract password retry flow.
 *
 * <p>The extract loop tries the archive with the current password. A
 * password failure triggers a re-prompt. The policy decides when to
 * re-prompt, when to retry, when to abort, and when to cache the verified
 * password. The caller keeps all dialog UI, extraction IO, progress resets,
 * and partial-tree cleanup.</p>
 *
 * <p>The real flow has no attempt limit. It retries until the extraction
 * succeeds or the user cancels the prompt. Do not add a limit here without
 * changing the UI contract.</p>
 */
public final class ArchivePasswordRetryPolicy {

    /** Decision after a failed extract attempt. */
    public enum FailureDecision {
        /** Not a password problem. Propagate the error to the caller. */
        PROPAGATE,
        /** A password problem. Prompt the user and retry. */
        RE_PROMPT
    }

    /** Decision after the password re-prompt. */
    public enum PromptDecision {
        /** The user entered a password. Retry the extraction. */
        RETRY,
        /** The user cancelled. Abort and clean up the partial tree. */
        ABORT
    }

    private ArchivePasswordRetryPolicy() {
    }

    /**
     * Decide the path after a failed extract attempt.
     * Only a password error justifies a re-prompt.
     * Any other error propagates to the caller.
     *
     * @param passwordError true when the failure is a missing or wrong password
     */
    public static FailureDecision decideFailure(boolean passwordError) {
        return passwordError ? FailureDecision.RE_PROMPT : FailureDecision.PROPAGATE;
    }

    /**
     * Decide the path after the password re-prompt.
     * A null answer means the user cancelled.
     *
     * @param enteredPassword the password the user entered, or null on cancel
     */
    public static PromptDecision decidePrompt(char[] enteredPassword) {
        return enteredPassword == null ? PromptDecision.ABORT : PromptDecision.RETRY;
    }

    /**
     * Decide whether to cache the password after a successful extract.
     * Cache only a password that is present and not empty.
     *
     * @param password the password used for the successful attempt
     */
    public static boolean cacheOnSuccess(char[] password) {
        return password != null && password.length > 0;
    }

    /**
     * Decide whether the first prompt is needed before the first attempt.
     * Prompt when the archive is encrypted and no usable cached password
     * exists. A cached password counts as usable only when it is present
     * and not empty.
     *
     * @param encrypted      true when the archive needs a password
     * @param cachedPassword the cached password for the archive, or null
     */
    public static boolean needsInitialPrompt(boolean encrypted, char[] cachedPassword) {
        return encrypted && !cacheOnSuccess(cachedPassword);
    }

    /**
     * Decide the retry flag for the password prompt.
     * Pass true when the previous attempt already had a password.
     * Then the prompt says the previous password was wrong.
     *
     * @param lastAttemptPassword the password used for the failed attempt
     */
    public static boolean wrongPasswordRetry(char[] lastAttemptPassword) {
        return lastAttemptPassword != null;
    }
}