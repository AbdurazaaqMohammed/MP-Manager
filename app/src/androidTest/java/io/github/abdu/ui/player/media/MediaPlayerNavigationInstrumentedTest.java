package io.github.abdu.ui.player.media;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.View;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.viewer.MediaItem;
import io.github.abdu.ui.viewer.PlayerManager;
import io.github.abdu.ui.player.media.MediaPlayerActivity;

/**
 * Player navigation and surface handling: the next/previous buttons move
 * through the media siblings of a folder, and a released Surface is never
 * handed to MediaPlayer (orientation-toggle relaunch crash).
 */
public class MediaPlayerNavigationInstrumentedTest {

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private Context context;
    private File dir;
    private MediaPlayerActivity current;

    @Before public void setUp() throws Exception {
        context = instrumentation.getTargetContext();
        assertTrue("Requires isolated regression package",
                context.getPackageName().endsWith(".editorregression"));
        dir = new File(context.getCacheDir(), "navigation-fixture");
        if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Cannot create " + dir);
        write(dir, "a.mp4");
        write(dir, "b.mp4");
        write(dir, "c.mp4");
    }

    @After public void tearDown() {
        if (current != null && !current.isDestroyed()) {
            instrumentation.runOnMainSync(() -> current.finish());
            instrumentation.waitForIdleSync();
        }
        instrumentation.runOnMainSync(() -> {
            PlayerManager manager = PlayerManager.getInstance(context);
            manager.setSurface(null);
            manager.clearQueue();
        });
        instrumentation.waitForIdleSync();
        if (dir != null) {
            File[] files = dir.listFiles();
            if (files != null) for (File file : files) file.delete();
            dir.delete();
        }
    }

    @Test public void nextAndPreviousMoveThroughFolderSiblings() throws Exception {
        current = (MediaPlayerActivity) instrumentation.startActivitySync(
                new Intent(context, MediaPlayerActivity.class)
                        .putExtra("play_path", new File(dir, "b.mp4").getAbsolutePath())
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.waitForIdleSync();

        PlayerManager manager = PlayerManager.getInstance(context);
        assertEquals("Queue holds every media sibling", 3, manager.getQueue().size());
        assertEquals("b.mp4", currentName(manager));

        click(R.id.btnNext);
        assertEquals("c.mp4", currentName(manager));

        click(R.id.btnPrevious);
        assertEquals("b.mp4", currentName(manager));
        click(R.id.btnPrevious);
        assertEquals("a.mp4", currentName(manager));
    }

    @Test public void releasedSurfaceIsNotHandedToMediaPlayer() throws Exception {
        PlayerManager manager = PlayerManager.getInstance(context);
        SurfaceTexture texture = new SurfaceTexture(0);
        Surface surface = new Surface(texture);
        instrumentation.runOnMainSync(() -> manager.setSurface(surface));
        surface.release();

        // The stored Surface is now released: starting playback must not throw.
        File clip = new File(dir, "a.mp4");
        instrumentation.runOnMainSync(() ->
                manager.play(PlayerManager.buildMediaItem(context, clip.getAbsolutePath())));
        instrumentation.waitForIdleSync();

        instrumentation.runOnMainSync(() -> manager.setSurface(null));
        texture.release();
    }

    private void click(int id) {
        instrumentation.waitForIdleSync();
        View view = current.findViewById(id);
        assertNotNull("Missing view " + id, view);
        instrumentation.runOnMainSync(view::performClick);
        instrumentation.waitForIdleSync();
    }

    private static String currentName(PlayerManager manager) {
        MediaItem item = manager.getCurrentItem();
        assertNotNull("No current item", item);
        return new File(item.path).getName();
    }

    private static void write(File dir, String name) throws Exception {
        try (FileOutputStream out = new FileOutputStream(new File(dir, name))) {
            out.write(new byte[1024]);
        }
    }
}
