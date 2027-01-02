package io.github.abdurazaaqmohammed.domain.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import io.github.abdu.domain.files.DirSizeStore;
import io.github.abdu.domain.files.ElevatedDirSizer;
import io.github.abdu.domain.files.FileSorting;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import io.github.abdu.domain.player.media.MediaQueueBuilder;
import io.github.abdu.domain.player.media.PlayerPlaybackState;
import io.github.abdu.domain.player.media.PlayerQueueItem;
import io.github.abdu.domain.player.media.PlayerRepeatMode;
import io.github.abdu.domain.player.media.PlayerSessionListener;
import io.github.abdu.domain.player.media.PlayerSessionPort;
import io.github.abdu.domain.player.media.PlayerStateSnapshot;
import io.github.abdu.domain.player.media.PlayerSubtitleTrack;

/**
 * Business-workflow tests for {@link MediaQueueBuilder} using explicit in-memory
 * fakes for the session, folder-size cache, and privileged size-measurement ports.
 */
public class MediaQueueBuilderFakePortWorkflowTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void happyPathDelegatesItemsInPlayOrderAndFullMetadataOnlyForMatch() throws Exception {
        File a = media("a.mp3");
        File b = media("b.mp4");
        File c = media("c.mp3");
        media("notes.txt");
        media("cover.png");
        new File(folder.getRoot(), "folder.mp3").mkdir();
        File[] siblings = {c, null, b, new File(folder.getRoot(), "folder.mp3"), a, media("d.txt")};
        FakeSession session = new FakeSession();
        FakeDirSizeStore store = new FakeDirSizeStore();
        FakeSizer sizer = new FakeSizer();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                b, siblings, FileSorting.SORT_NAME, false, store, sizer, session);

        assertFalse(result.isEmpty());
        assertEquals(3, result.items.size());
        assertEquals(1, result.startIndex);
        assertEquals(Arrays.asList(a.getAbsolutePath(), b.getAbsolutePath(), c.getAbsolutePath()),
                Arrays.asList(result.items.get(0).path, result.items.get(1).path, result.items.get(2).path));
        assertEquals(Arrays.asList(b.getAbsolutePath()), session.fullPaths);
        assertEquals(Arrays.asList(a.getAbsolutePath(), c.getAbsolutePath()), session.fastPaths);
        assertEquals(Arrays.asList("fast:" + a.getAbsolutePath(), "full:" + b.getAbsolutePath(),
                "fast:" + c.getAbsolutePath()), session.events);
        assertEquals("full", result.items.get(1).title);
        assertEquals("fast", result.items.get(0).title);
        assertEquals(0, session.transportCalls);
        assertEquals(0, store.calls);
        assertEquals(0, sizer.calls);
    }

    @Test
    public void nullSiblingsShortCircuitBeforeSessionOrStorePorts() {
        FakeSession session = new FakeSession();
        FakeDirSizeStore store = new FakeDirSizeStore();
        FakeSizer sizer = new FakeSizer();
        File current = new File(folder.getRoot(), "missing.mp3");

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                current, null, FileSorting.SORT_NAME, false, store, sizer, session);

        assertTrue(result.isEmpty());
        assertEquals(0, result.startIndex);
        assertEquals(0, result.items.size());
        assertTrue(session.events.isEmpty());
        assertEquals(0, session.transportCalls);
        assertEquals(0, store.calls);
        assertEquals(0, sizer.calls);
    }

    @Test
    public void nonMediaEntriesAndNullElementsProduceEmptyResultWithoutPortCalls() throws Exception {
        File directoryNamedMp4 = new File(folder.getRoot(), "video.mp4");
        assertTrue(directoryNamedMp4.mkdir());
        File[] siblings = {media("readme.txt"), media("archive.zip"), null, directoryNamedMp4};
        FakeSession session = new FakeSession();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                new File(folder.getRoot(), "video.mp4"), siblings, FileSorting.SORT_NAME, false,
                new FakeDirSizeStore(), new FakeSizer(), session);

        assertTrue(result.isEmpty());
        assertEquals(0, result.startIndex);
        assertTrue(session.fullPaths.isEmpty());
        assertTrue(session.fastPaths.isEmpty());
    }

    @Test
    public void callerSiblingArrayIsNotReorderedAndNullSlotsStayIntact() throws Exception {
        File c = media("c.mp3");
        File a = media("a.mp3");
        File b = media("b.mp3");
        File[] siblings = {c, null, b, a};

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                b, siblings, FileSorting.SORT_NAME, false,
                new FakeDirSizeStore(), new FakeSizer(), new FakeSession());

        assertEquals(3, result.items.size());
        assertEquals(a.getAbsolutePath(), result.items.get(0).path);
        assertSame(c, siblings[0]);
        assertNull(siblings[1]);
        assertSame(b, siblings[2]);
        assertSame(a, siblings[3]);
    }

    @Test
    public void multipleCaseInsensitiveNameMatchesUseLastMatchAndBuildFullForBoth() throws Exception {
        File upper = new File(folder.newFolder("upper"), "Track.mp3");
        File lower = new File(folder.newFolder("lower"), "track.mp3");
        assertTrue(upper.createNewFile());
        assertTrue(lower.createNewFile());
        // Current path itself is not an exact sibling path, so both names match case-insensitively.
        File current = new File(folder.getRoot(), "TRACK.mp3");
        FakeSession session = new FakeSession();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                current, new File[]{upper, lower}, FileSorting.SORT_NAME, false,
                new FakeDirSizeStore(), new FakeSizer(), session);

        assertEquals(2, result.items.size());
        assertEquals(1, result.startIndex);
        assertEquals(2, session.fullPaths.size());
        assertTrue(session.fastPaths.isEmpty());
        assertEquals(result.items.get(0).path, session.fullPaths.get(0));
        assertEquals(result.items.get(1).path, session.fullPaths.get(1));
        assertEquals(lower.getAbsolutePath(), result.items.get(result.startIndex).path);
    }

    @Test
    public void currentOutsideQueueKeepsStartZeroAndBuildsOnlyFastItems() throws Exception {
        File a = media("a.mp3");
        File b = media("b.mp3");
        File absentCurrent = new File(folder.getRoot(), "not-in-folder.mp3");
        FakeSession session = new FakeSession();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                absentCurrent, new File[]{b, a}, FileSorting.SORT_NAME, false,
                new FakeDirSizeStore(), new FakeSizer(), session);

        assertEquals(2, result.items.size());
        assertEquals(0, result.startIndex);
        assertTrue(session.fullPaths.isEmpty());
        assertEquals(Arrays.asList(a.getAbsolutePath(), b.getAbsolutePath()), session.fastPaths);
    }

    @Test
    public void caseOnlyPathDifferencePassesOnDiskSiblingPathToBuildItem() throws Exception {
        File sibling = media("Track One.MP3");
        File requested = new File(folder.getRoot(), "track one.mp3");
        FakeSession session = new FakeSession();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                requested, new File[]{sibling}, FileSorting.SORT_NAME, false,
                new FakeDirSizeStore(), new FakeSizer(), session);

        assertEquals(0, result.startIndex);
        assertEquals(Arrays.asList(sibling.getAbsolutePath()), session.fullPaths);
        assertTrue(session.fastPaths.isEmpty());
        assertEquals(sibling.getAbsolutePath(), result.items.get(0).path);
    }

    @Test
    public void uppercaseMediaExtensionsMatchWhileCompoundNonMediaIsRejected() throws Exception {
        File mp3 = media("A.MP3");
        File mp4 = media("B.MP4");
        File flac = media("C.flac");
        media("clip.mp3.txt");
        media("LICENSE");

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                flac, new File[]{media("LICENSE.txt"), mp4, flac, media("other.mp3.bak"), mp3},
                FileSorting.SORT_NAME, false,
                new FakeDirSizeStore(), new FakeSizer(), new FakeSession());

        assertEquals(3, result.items.size());
        assertEquals(2, result.startIndex);
        assertEquals(mp3.getAbsolutePath(), result.items.get(0).path);
        assertEquals(mp4.getAbsolutePath(), result.items.get(1).path);
        assertEquals(flac.getAbsolutePath(), result.items.get(2).path);
    }

    @Test
    public void reverseNameSortKeepsPortCallSequenceAlignedWithQueueOrder() throws Exception {
        File a = media("a.mp3");
        File b = media("b.mp3");
        File c = media("c.mp3");
        FakeSession session = new FakeSession();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                b, new File[]{a, b, c}, FileSorting.SORT_NAME, true,
                new FakeDirSizeStore(), new FakeSizer(), session);

        assertEquals(3, result.items.size());
        assertEquals(1, result.startIndex);
        assertEquals(c.getAbsolutePath(), result.items.get(0).path);
        assertEquals(b.getAbsolutePath(), result.items.get(1).path);
        assertEquals(a.getAbsolutePath(), result.items.get(2).path);
        assertEquals(Arrays.asList("fast:" + c.getAbsolutePath(), "full:" + b.getAbsolutePath(),
                "fast:" + a.getAbsolutePath()), session.events);
    }

    @Test
    public void sizeSortUsesFileLengthsWithoutConsultingStoreOrPrivilegedSizer() throws Exception {
        File large = sizedMedia("a-large.mp3", 40);
        File small = sizedMedia("b-small.mp3", 10);
        File mid = sizedMedia("c-mid.mp4", 20);
        FakeSession session = new FakeSession();
        FakeDirSizeStore store = new FakeDirSizeStore();
        FakeSizer sizer = new FakeSizer();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                mid, new File[]{large, small, mid}, FileSorting.SORT_SIZE, false, store, sizer, session);

        assertEquals(3, result.items.size());
        assertEquals(1, result.startIndex);
        assertEquals(small.getAbsolutePath(), result.items.get(0).path);
        assertEquals(mid.getAbsolutePath(), result.items.get(1).path);
        assertEquals(large.getAbsolutePath(), result.items.get(2).path);
        assertEquals(0, store.calls);
        assertEquals(0, sizer.calls);
    }

    @Test
    public void singleMediaFileAmongNonMediaBuildsOneFullItemAtStartZero() throws Exception {
        File only = media("only.opus");
        FakeSession session = new FakeSession();

        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(
                only, new File[]{media("cover.jpg"), only}, FileSorting.SORT_NAME, true,
                new FakeDirSizeStore(), new FakeSizer(), session);

        assertFalse(result.isEmpty());
        assertEquals(1, result.items.size());
        assertEquals(0, result.startIndex);
        assertEquals(Arrays.asList(only.getAbsolutePath()), session.fullPaths);
        assertTrue(session.fastPaths.isEmpty());
    }

    private File media(String name) throws IOException {
        return folder.newFile(name);
    }

    private File sizedMedia(String name, int size) throws IOException {
        File file = folder.newFile(name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(new byte[size]);
        }
        return file;
    }

    /** In-memory session port recording queue-item construction and transport use. */
    private static final class FakeSession implements PlayerSessionPort {
        final List<String> fullPaths = new ArrayList<>();
        final List<String> fastPaths = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        int transportCalls;

        private PlayerQueueItem buildFull(String path) {
            fullPaths.add(path);
            events.add("full:" + path);
            return new PlayerQueueItem(path, path, "full", null, null, 0L, false);
        }

        private PlayerQueueItem buildFast(String path) {
            fastPaths.add(path);
            events.add("fast:" + path);
            return new PlayerQueueItem(path, path, "fast", null, null, 0L, false);
        }

        @Override
        public void play() { transportCalls++; }
        @Override
        public void pause() { transportCalls++; }
        @Override
        public void playPause() { transportCalls++; }
        @Override
        public void stop() { transportCalls++; }
        @Override
        public void next() { transportCalls++; }
        @Override
        public void previous() { transportCalls++; }
        @Override
        public void seekTo(long arg0) {}
        @Override
        public void skipForward() {}
        @Override
        public void skipBackward() {}
        @Override
        public void playItem(PlayerQueueItem arg0) { transportCalls++; }
        @Override
        public void playQueue(List<PlayerQueueItem> arg0, int arg1) { transportCalls++; }
        @Override
        public void addAndPlay(int arg0) {}
        @Override
        public void addItemToQueue(PlayerQueueItem arg0) {}
        @Override
        public void addItemsToQueue(List<PlayerQueueItem> arg0) {}
        @Override
        public void setQueueItems(List<PlayerQueueItem> arg0, int arg1) {}
        @Override
        public void removeFromQueue(int arg0) {}
        @Override
        public void clearQueue() {}
        @Override
        public int getCurrentIndex() { return 0; }
        @Override
        public PlayerQueueItem getCurrentQueueItem() { return null; }
        @Override
        public List<PlayerQueueItem> getQueueSnapshot() { return null; }
        @Override
        public PlayerQueueItem buildItem(String arg0) { return buildFull(arg0); }
        @Override
        public PlayerQueueItem buildItemFast(String arg0) { return buildFast(arg0); }
        @Override
        public PlayerPlaybackState getPlaybackState() { return null; }
        @Override
        public boolean isPlaying() { return false; }
        @Override
        public int getCurrentPosition() { return 0; }
        @Override
        public int getDuration() { return 0; }
        @Override
        public PlayerStateSnapshot getSnapshot() { return null; }
        @Override
        public PlayerRepeatMode getPlayerRepeatMode() { return null; }
        @Override
        public void setPlayerRepeatMode(PlayerRepeatMode arg0) {}
        @Override
        public boolean isShuffle() { return false; }
        @Override
        public void setShuffle(boolean arg0) {}
        @Override
        public float getPlaybackSpeed() { return 0f; }
        @Override
        public void setPlaybackSpeed(float arg0) {}
        @Override
        public boolean isMuted() { return false; }
        @Override
        public void setMuted(boolean arg0) {}
        @Override
        public void setVolume(float arg0, float arg1) {}
        @Override
        public boolean isKeepScreenOn() { return false; }
        @Override
        public void setKeepScreenOn(boolean arg0) {}
        @Override
        public int getSkipDuration() { return 0; }
        @Override
        public void setSkipDuration(int arg0) {}
        @Override
        public boolean hasABRepeat() { return false; }
        @Override
        public int getABRepeatA() { return 0; }
        @Override
        public int getABRepeatB() { return 0; }
        @Override
        public void setABRepeat(int arg0, int arg1) {}
        @Override
        public void clearABRepeat() {}
        @Override
        public boolean isPlayingVideo() { return false; }
        @Override
        public void setVideoSurface(Object arg0) {}
        @Override
        public void markSurfaceChanging() {}
        @Override
        public int getLastVideoWidth() { return 0; }
        @Override
        public int getLastVideoHeight() { return 0; }
        @Override
        public boolean isVideoBackgroundPlay() { return false; }
        @Override
        public void setVideoBackgroundPlay(boolean arg0) {}
        @Override
        public void incrementUIVisible() {}
        @Override
        public void decrementUIVisible() {}
        @Override
        public boolean isUIVisible() { return false; }
        @Override
        public boolean isUsingSoftwareDecoder() { return false; }
        @Override
        public boolean canRetryWithSoftwareDecoder() { return false; }
        @Override
        public boolean markSoftwareDecoderPrompted(PlayerQueueItem arg0) { return false; }
        @Override
        public void retryWithSoftwareDecoder() {}
        @Override
        public void retryWithDeviceDecoder() {}
        @Override
        public boolean isCodecPackLoaded() { return false; }
        @Override
        public boolean isCodecPackInstalled() { return false; }
        @Override
        public List<PlayerSubtitleTrack> sessionSubtitleTracks() { return null; }
        @Override
        public boolean isSubtitlesEnabled() { return false; }
        @Override
        public void setSubtitlesEnabled(boolean arg0) {}
        @Override
        public boolean isSubtitleAutoLoad() { return false; }
        @Override
        public void setSubtitleAutoLoad(boolean arg0) {}
        @Override
        public int getSubtitleDelayMs() { return 0; }
        @Override
        public void setSubtitleDelayMs(int arg0) {}
        @Override
        public String getActiveSubtitleLabel() { return null; }
        @Override
        public void selectSubtitleTrack(int arg0) {}
        @Override
        public boolean setExternalSubtitle(String arg0) { return false; }
        @Override
        public int getExternalCueCount() { return 0; }
        @Override
        public boolean hasExternalCues() { return false; }
        @Override
        public void addListener(PlayerSessionListener arg0) {}
        @Override
        public void removeListener(PlayerSessionListener arg0) {}
    }

    /** Folder-size cache fake that counts every collaborator touch. */
    private static final class FakeDirSizeStore implements DirSizeStore {
        int calls;

        @Override public void preload() { calls++; }
        @Override public boolean isReady() { calls++; return false; }
        @Override public Long peek(File dir) { calls++; return null; }
        @Override public boolean isInCooldown(File dir) { calls++; return false; }
        @Override public boolean isInCooldown(String path) { calls++; return false; }
        @Override public void recordCooldown(String path, long durationMs) { calls++; }
        @Override public boolean isInFlight(String path) { calls++; return false; }
        @Override public boolean tryClaimScan(String path) { calls++; return false; }
        @Override public void releaseScan(String path) { calls++; }
        @Override public void releaseScans(Collection<String> paths) { calls++; }
        @Override public void record(File dir, long size) { calls++; }
        @Override public void recordBatch(Map<String, Long> batch) { calls++; }
        @Override public void invalidate(File dir) { calls++; }
        @Override public void invalidatePrefix(File root) { calls++; }
        @Override public void scheduleSave() { calls++; }
    }

    /** Privileged size sizer fake that must stay idle for plain media files. */
    private static final class FakeSizer implements ElevatedDirSizer {
        int calls;

        @Override public boolean hasNativeBinary() { calls++; return false; }
        @Override public Map<String, Long> sizes(List<String> paths, int timeoutMs) {
            calls++;
            return null;
        }
        @Override public Map<String, Long> dirSizeTree(String parentPath) { calls++; return null; }
        @Override public long dirSize(String path) { calls++; return 0L; }
    }
}
