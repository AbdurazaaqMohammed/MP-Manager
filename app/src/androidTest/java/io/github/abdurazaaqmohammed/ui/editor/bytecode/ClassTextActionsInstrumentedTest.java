package io.github.abdurazaaqmohammed.ui.editor.bytecode;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Parcel;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import io.github.abdurazaaqmohammed.ui.editor.bytecode.ClassTextActions;

public class ClassTextActionsInstrumentedTest {
    @Test public void clipboardTextFitsSmallParcelWithoutSplittingSurrogatePair() {
        String text = "x".repeat(ClassTextActions.MAX_CLIPBOARD_CHARS - 1) + "\ud83d\ude00tail";
        String clipped = ClassTextActions.clipboardText(text);
        assertEquals(ClassTextActions.MAX_CLIPBOARD_CHARS - 1, clipped.length());
        Parcel parcel = Parcel.obtain();
        try {
            android.content.ClipData.newPlainText("Bytecode", clipped).writeToParcel(parcel, 0);
            assertTrue("Clipboard has margin below Binder limit", parcel.dataSize() < 160_000);
        } finally { parcel.recycle(); }
    }

    @Test public void largeShareHasOnlyGrantedUriAndFileRoundTrips() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(context.getPackageName().endsWith(".editorregression"));
        String text = "\u4e2d\ud83d\ude00 bytecode\n".repeat(30_000);
        File file = File.createTempFile("jasm-share-", ".txt", context.getCacheDir());
        try {
            Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
            Intent share = ClassTextActions.shareIntent(context, file, "Bytecode");
            assertFalse(share.hasExtra(Intent.EXTRA_TEXT));
            assertTrue((share.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
            Uri uri = share.getParcelableExtra(Intent.EXTRA_STREAM);
            assertNotNull(uri);
            assertEquals("content", uri.getScheme());
            assertEquals(uri, share.getClipData().getItemAt(0).getUri());
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                assertNotNull(in);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
                assertArrayEquals(text.getBytes(StandardCharsets.UTF_8), bytes.toByteArray());
            }
            Parcel parcel = Parcel.obtain();
            try { share.writeToParcel(parcel, 0); assertTrue(parcel.dataSize() < 16_384); }
            finally { parcel.recycle(); }
        } finally { file.delete(); }
    }
}
