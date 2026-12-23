package io.github.abdurazaaqmohammed.util.image;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class LivePhotoDetectorTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    private static byte[] fakeMp4(String payload) {
        byte[] body = payload.getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0);
        out.write(0);
        out.write(0);
        out.write(0x18);
        out.write('f');
        out.write('t');
        out.write('y');
        out.write('p');
        out.write(body, 0, body.length);
        return out.toByteArray();
    }

    @Test
    public void detectsAndExtractsMicroVideoV1() throws Exception {
        byte[] mp4 = fakeMp4("mp42isom_test_video_bytes");
        String xmp = "<x:xmpmeta><rdf:RDF><rdf:Description GCamera:MicroVideo=\"1\" "
                + "GCamera:MicroVideoOffset=\"" + mp4.length + "\"/></rdf:RDF></x:xmpmeta>";
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        jpeg.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1});
        jpeg.write(xmp.getBytes(StandardCharsets.ISO_8859_1));
        int expectedOffset = jpeg.size();
        jpeg.write(mp4);

        File img = tempFolder.newFile("motion_v1.jpg");
        Files.write(img.toPath(), jpeg.toByteArray());

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals(expectedOffset, info.videoOffset);
        assertEquals("video/mp4", info.mime);

        File out = new File(tempFolder.getRoot(), "extracted.mp4");
        LivePhotoDetector.extractEmbeddedVideo(img, info, out);
        assertArrayEquals(mp4, Files.readAllBytes(out.toPath()));
    }

    @Test
    public void detectsMotionPhotoV2ContainerDirectory() throws Exception {
        byte[] mp4 = fakeMp4("qt__motion_v2_video_payload");
        String xmp = "<x:xmpmeta><rdf:RDF><rdf:Description GCamera:MotionPhoto=\"1\">"
                + "<Container:Directory><rdf:Seq>"
                + "<rdf:li><Container:Item Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\"/></rdf:li>"
                + "<rdf:li><Container:Item Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" "
                + "Item:Length=\"" + mp4.length + "\"/></rdf:li>"
                + "</rdf:Seq></Container:Directory>"
                + "</rdf:Description></rdf:RDF></x:xmpmeta>";
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        jpeg.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1});
        jpeg.write(xmp.getBytes(StandardCharsets.ISO_8859_1));
        int expectedOffset = jpeg.size();
        jpeg.write(mp4);

        File img = tempFolder.newFile("motion_v2.jpg");
        Files.write(img.toPath(), jpeg.toByteArray());

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals(expectedOffset, info.videoOffset);
        assertEquals("video/mp4", info.mime);
    }

    @Test
    public void detectsPairedSidecarMovForHeic() throws Exception {
        File img = tempFolder.newFile("IMG_1001.HEIC");
        Files.write(img.toPath(), new byte[]{0, 1, 2, 3});
        File mov = tempFolder.newFile("IMG_1001.mov");
        Files.write(mov.toPath(), fakeMp4("apple_live_photo"));

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isSidecar());
        assertEquals(mov.getAbsolutePath(), info.sidecarFile.getAbsolutePath());
        assertEquals("video/quicktime", info.mime);
    }

    @Test
    public void returnsNullForPlainImage() throws Exception {
        File img = tempFolder.newFile("plain.jpg");
        Files.write(img.toPath(), new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9});
        assertNull(LivePhotoDetector.detect(img));
    }

    @Test
    public void rejectsEmbeddedOffsetWithoutFtypBox() throws Exception {
        byte[] garbage = "not_a_real_mp4_video_stream".getBytes(StandardCharsets.US_ASCII);
        String xmp = "<x:xmpmeta><rdf:Description GCamera:MicroVideo=\"1\" "
                + "GCamera:MicroVideoOffset=\"" + garbage.length + "\"/></x:xmpmeta>";
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        jpeg.write(new byte[]{(byte) 0xFF, (byte) 0xD8});
        jpeg.write(xmp.getBytes(StandardCharsets.ISO_8859_1));
        jpeg.write(garbage);

        File img = tempFolder.newFile("bad_motion.jpg");
        Files.write(img.toPath(), jpeg.toByteArray());
        assertNull(LivePhotoDetector.detect(img));
    }
}
