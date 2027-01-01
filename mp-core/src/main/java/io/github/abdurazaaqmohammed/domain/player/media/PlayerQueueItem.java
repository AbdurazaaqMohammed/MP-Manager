package io.github.abdurazaaqmohammed.domain.player.media;

/** Immutable metadata for one audio or video item in the playback queue. */
public final class PlayerQueueItem {
    /** String form of the content or file URI, or null when only a path is known. */
    public final String uriString;
    /** Absolute filesystem path when available, or null. */
    public final String path;
    public final String title;
    public final String artist;
    public final String album;
    public final long duration;
    public final boolean isVideo;

    public PlayerQueueItem(String uriString, String path, String title, String artist,
                           String album, long duration, boolean isVideo) {
        this.uriString = uriString;
        this.path = path;
        this.title = title;
        this.artist = artist;
        this.album = album;
        this.duration = duration;
        this.isVideo = isVideo;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PlayerQueueItem)) return false;
        PlayerQueueItem other = (PlayerQueueItem) o;
        return duration == other.duration
                && isVideo == other.isVideo
                && equalsNullable(uriString, other.uriString)
                && equalsNullable(path, other.path)
                && equalsNullable(title, other.title)
                && equalsNullable(artist, other.artist)
                && equalsNullable(album, other.album);
    }

    @Override
    public int hashCode() {
        int result = hashNullable(uriString);
        result = 31 * result + hashNullable(path);
        result = 31 * result + hashNullable(title);
        result = 31 * result + hashNullable(artist);
        result = 31 * result + hashNullable(album);
        result = 31 * result + (int) (duration ^ (duration >>> 32));
        result = 31 * result + (isVideo ? 1 : 0);
        return result;
    }

    private static boolean equalsNullable(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    private static int hashNullable(Object value) {
        return value == null ? 0 : value.hashCode();
    }

    @Override
    public String toString() {
        return "PlayerQueueItem{path='" + path + "', title='" + title + "', isVideo=" + isVideo + "}";
    }
}
