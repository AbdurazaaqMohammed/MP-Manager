package io.github.abdurazaaqmohammed.domain.main;

/**
 * Privilege-fallback decision for directory listing.
 *
 * <p>Source: MainActivity.listPlainFolder elevated retry rule and
 * MainActivity.canWriteNormally. Read-only corners such as /storage/emulated
 * or /system report canWriteNormally false. An empty listing on such a folder
 * means the OS hid the entries. Retry with an elevated path such as Shizuku.
 * A non-empty listing is authoritative. An empty listing on a writable folder
 * is authoritative too. A null listing is never complete.</p>
 *
 * <p>Pass plain values. The activity maps File.canWrite() to canWriteNormally
 * and the listing length to listedCount. Pass a negative listedCount when the
 * listing call returned null. Keep the probe in the UI adapter; this class
 * only decides.</p>
 */
public final class ElevatedListingPolicy {

    /** Outcome of the listing decision. */
    public enum Decision {
        /** The listing is authoritative. Bind it. */
        PROCEED,
        /** The listing may be hidden by the OS. Retry via the elevated path. */
        RETRY_ELEVATED,
        /** The listing failed and no elevated retry remains. Report failure. */
        GIVE_UP
    }

    /** Shared instance for callers. */
    public static final ElevatedListingPolicy defaultInstance = new ElevatedListingPolicy();

    private ElevatedListingPolicy() {
    }

    /**
     * Decide the next step after an app-uid listing attempt.
     *
     * @param listedCount            entries in the app-uid listing; negative when the listing returned null
     * @param canWriteNormally       true when the app uid can write the folder
     * @param elevatedRetryAvailable true when an elevated backend is selected and not tried yet
     */
    public Decision decide(int listedCount, boolean canWriteNormally, boolean elevatedRetryAvailable) {
        if (isListingComplete(listedCount, canWriteNormally)) return Decision.PROCEED;
        return elevatedRetryAvailable ? Decision.RETRY_ELEVATED : Decision.GIVE_UP;
    }

    /**
     * True when the app-uid listing is authoritative: a non-empty listing,
     * or an empty listing on a folder the app uid can write.
     * A negative listedCount means a null listing and is never complete.
     */
    public boolean isListingComplete(int listedCount, boolean canWriteNormally) {
        return listedCount >= 0 && (listedCount > 0 || canWriteNormally);
    }
}