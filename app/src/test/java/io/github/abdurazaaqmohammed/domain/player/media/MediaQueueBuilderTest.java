package io.github.abdurazaaqmohammed.domain.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.abdu.domain.files.DirSizeStore;
import io.github.abdu.domain.files.ElevatedDirSizer;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import io.github.abdu.domain.player.media.MediaQueueBuilder;
import io.github.abdu.domain.player.media.PlayerQueueItem;
import io.github.abdu.domain.player.media.PlayerSessionPort;

/** JVM tests for the media queue builder extracted from MainActivity. */
public class MediaQueueBuilderTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private RecordingSession session;

    /**
     * Fake session for the wide PlayerSessionPort. The proxy answers the two
     * build methods the queue builder uses and records the builder path;
     * every other method is a no-op or a neutral default.
     */
    private static final class RecordingSession implements InvocationHandler {
        final List<String> fullItems = new ArrayList<>();
        final List<String> fastItems = new ArrayList<>();
        PlayerSessionPort proxy;

        static PlayerSessionPort create(RecordingSession handler) {
            return (PlayerSessionPort) Proxy.newProxyInstance(
                    PlayerSessionPort.class.getClassLoader(),
                    new Class<?>[]{PlayerSessionPort.class}, handler);
        }

        @Override
        public Object invoke(Object proxy, java.lang.reflect.Method method, Object[] args) {
            switch (method.getName()) {
                case "buildItem": {
                    String path = (String) args[0];
                    fullItems.add(path);
                    return new PlayerQueueItem(path, path, "full", null, null, 0, false);
                }
                case "buildItemFast": {
                    String path = (String) args[0];
                    fastItems.add(path);
                    return new PlayerQueueItem(path, path, "fast", null, null, 0, false);
                }
                case "isPlaying":
                case "isShuffle":
                case "isMuted":
                case "isKeepScreenOn":
                case "isPlayingVideo":
                case "isVideoBackgroundPlay":
                case "isUIVisible":
                case "isUsingSoftwareDecoder":
                case "canRetryWithSoftwareDecoder":
                case "markSoftwareDecoderPrompted":
                case "isCodecPackLoaded":
                case "isCodecPackInstalled":
                case "isSubtitlesEnabled":
                case "isSubtitleAutoLoad":
                case "hasExternalCues":
                case "hasABRepeat":
                    return Boolean.FALSE;
                case "getCurrentIndex":
                case "getCurrentPosition":
                case "getDuration":
                case "getLastVideoWidth":
                case "getLastVideoHeight":
                case "getExternalCueCount":
                case "getSkipDuration":
                case "getABRepeatA":
                case "getABRepeatB":
                case "getSubtitleDelayMs":
                case "getVolume":
                    return 0;
                default:
                    return defaultValue(method.getReturnType());
            }
        }

        private static Object defaultValue(Class<?> type) {
            if (type == boolean.class) return Boolean.FALSE;
            if (type == int.class) return 0;
            if (type == long.class) return 0L;
            if (type == float.class) return 0f;
            if (type == double.class) return 0d;
            return null;
        }
    }

    @Before
    public void setUp() {
        session = new RecordingSession();
        session.proxy = RecordingSession.create(session);
    }

    private File media(String name) throws IOException {
        return folder.newFile(name);
    }

    private final File root() {
        return folder.getRoot();
    }

    @Test
    public void keepsOnlyAudioAndVideoFiles() throws Exception {
        media("b.mp3");
        media("a.mp4");
        folder.newFile("notes.txt");
        folder.newFile("image.png");

        File current = new File(folder.getRoot(), "b.mp3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(current,
                folder.getRoot().listFiles(), 0, false, store(), sizer(), session.proxy);

        assertEquals(2, result.items.size());
        assertFalse(result.isEmpty());
    }

    @Test
    public void sortsByNameAscendingAndStartsAtIndexZero() throws Exception {
        media("c.mp3");
        media("a.mp3");
        media("b.mp4");

        File first = new File(folder.getRoot(), "a.mp3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(first,
                folder.getRoot().listFiles(), 0, false, store(), sizer(), session.proxy);

        assertEquals(0, result.startIndex);
        assertEquals(first.getAbsolutePath(), result.items.get(0).path);
    }

    @Test
    public void reverseSortMovesFirstImageToLastIndex() throws Exception {
        media("a.mp3");
        media("b.mp3");
        media("c.mp3");

        File first = new File(folder.getRoot(), "a.mp3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(first,
                folder.getRoot().listFiles(), 0, true, store(), sizer(), session.proxy);

        assertEquals(2, result.startIndex);
        assertEquals(first.getAbsolutePath(),
                result.items.get(result.items.size() - 1).path);
    }

    @Test
    public void matchesCurrentByNameIgnoringCase() throws Exception {
        media("Track One.mp3");
        media("track two.mp3");

        // Requested path differs only by case from the on-disk sibling; the
        // builder matches by case-insensitive file name like the original code.
        File current = new File(folder.getRoot(), "TRACK ONE.MP3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(current,
                folder.getRoot().listFiles(), 0, false, store(), sizer(), session.proxy);

        assertEquals(0, result.startIndex);
        // buildItem records the on-disk sibling path, not the requested casing.
        assertTrue(session.fullItems.get(0).endsWith("Track One.mp3"));
        assertEquals(1, session.fullItems.size());
    }

    @Test
    public void currentFileGetsFullMetadataOthersGetFastItems() throws Exception {
        media("one.mp3");
        media("two.mp3");

        File current = new File(folder.getRoot(), "one.mp3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(current,
                folder.getRoot().listFiles(), 0, false, store(), sizer(), session.proxy);

        assertEquals(1, session.fullItems.size());
        assertEquals(current.getAbsolutePath(), session.fullItems.get(0));
        assertEquals(1, session.fastItems.size());
        assertEquals(2, result.items.size());
    }

    @Test
    public void emptyFolderYieldsEmptyResult() throws Exception {
        File current = new File(folder.getRoot(), "missing.mp3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(current,
                folder.getRoot().listFiles(), 0, false, store(), sizer(), session.proxy);

        assertTrue(result.isEmpty());
        assertEquals(0, result.items.size());
    }

    @Test
    public void nullSiblingsYieldsEmptyResult() throws Exception {
        File current = new File(folder.getRoot(), "missing.mp3");
        MediaQueueBuilder.QueueResult result = MediaQueueBuilder.build(current,
                null, 0, false, store(), sizer(), session.proxy);

        assertTrue(result.isEmpty());
    }

    private static DirSizeStore store() {
        return new DirSizeStore() {
        @Override public void preload() { }
        @Override public boolean isReady() { return true; }
        @Override public boolean isInCooldown(File dir) { return false; }
        @Override public boolean isInCooldown(String path) { return false; }
        @Override public void recordCooldown(String path, long durationMs) { }
        @Override public boolean isInFlight(String path) { return false; }
        @Override public boolean tryClaimScan(String path) { return false; }
        @Override public void releaseScan(String path) { }
        @Override public void releaseScans(java.util.Collection<String> paths) { }
        @Override public void invalidate(File dir) { }
        @Override public void invalidatePrefix(File root) { }
            @Override
            public Long peek(File dir) {
                return null;
            }

            @Override
            public void record(File dir, long size) {
            }

            @Override
            public void recordBatch(java.util.Map<String, Long> batch) {
            }

            @Override
            public void scheduleSave() {
            }
        };
    }

    private static ElevatedDirSizer sizer() {
        return new ElevatedDirSizer() {
            @Override
            public boolean hasNativeBinary() {
                return false;
            }

            @Override
            public java.util.Map<String, Long> sizes(java.util.List<String> paths, int timeoutMs) {
                return java.util.Collections.emptyMap();
            }

            @Override
            public java.util.Map<String, Long> dirSizeTree(String parentPath) {
                return java.util.Collections.emptyMap();
            }

            @Override
            public long dirSize(String path) {
                return 0L;
            }
        };
    }
}
