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
import io.github.abdu.util.image.LivePhotoDetector;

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
    public void detectsVendorAppendedMp4WithoutXmpAndTrimsSamsungTrailer() throws Exception {
        byte[] mp4 = fakeMp4("vendor_motion_video_bytes");
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0});
        data.write(new byte[2048]);
        data.write(mp4);
        data.write("SEFH".getBytes(StandardCharsets.US_ASCII));
        data.write(new byte[]{1, 2, 3, 4});
        File img = tempFolder.newFile("samsung_style.jpg");
        Files.write(img.toPath(), data.toByteArray());

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals(2052, info.videoOffset);
        assertEquals(mp4.length, info.videoLength);

        File out = new File(tempFolder.getRoot(), "samsung_video.mp4");
        LivePhotoDetector.extractEmbeddedVideo(img, info, out);
        assertArrayEquals(mp4, Files.readAllBytes(out.toPath()));
    }

    @Test
    public void detectsAppendedMp4InAvifWithoutReadingXmp() throws Exception {
        byte[] mp4 = fakeMp4("vendored_avif_motion_video");
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        data.write(0);
        data.write(0);
        data.write(0);
        data.write(0x18);
        data.write("ftyp".getBytes(StandardCharsets.US_ASCII));
        data.write("avif".getBytes(StandardCharsets.US_ASCII));
        data.write(new byte[12]);
        data.write(new byte[512]);
        int expected = data.size();
        data.write(mp4);
        File img = tempFolder.newFile("motion.avif");
        Files.write(img.toPath(), data.toByteArray());

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals(expected, info.videoOffset);
        assertEquals(-1L, info.videoLength);
        assertEquals("video/mp4", info.mime);
    }

    @Test
    public void detectsSidecarForUpperAndNewImageExtensions() throws Exception {
        File img = tempFolder.newFile("Trip.AVIF");
        Files.write(img.toPath(), new byte[]{1, 2, 3});
        File mov = tempFolder.newFile("Trip.MOV");
        Files.write(mov.toPath(), fakeMp4("uppercase_mov"));
        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isSidecar());
        assertEquals(mov.getAbsolutePath(), info.sidecarFile.getAbsolutePath());

        File tiff = tempFolder.newFile("Still.TIFF");
        Files.write(tiff.toPath(), new byte[]{4, 5, 6});
        File mp4 = tempFolder.newFile("Still.MP4");
        Files.write(mp4.toPath(), fakeMp4("paired_tiff"));
        LivePhotoDetector.Info second = LivePhotoDetector.detect(tiff);
        assertNotNull(second);
        assertTrue(second.isSidecar());
        assertEquals("video/mp4", second.mime);
    }

    @Test
    public void detectsAndExtractsLivpArchive() throws Exception {
        byte[] still = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9};
        byte[] mov = fakeMp4("apple_livp_video_payload");
        File livp = tempFolder.newFile("IMG_0001.LIVP");
        try (java.util.zip.ZipOutputStream zos =
                     new java.util.zip.ZipOutputStream(Files.newOutputStream(livp.toPath()))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("IMG_0001.heic"));
            zos.write(still);
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("IMG_0001.mov"));
            zos.write(mov);
            zos.closeEntry();
        }
        LivePhotoDetector.Info info = LivePhotoDetector.detect(livp);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals("video/quicktime", info.mime);
        assertEquals("IMG_0001.mov", info.containerEntry);

        File videoOut = new File(tempFolder.getRoot(), "livp_out.mov");
        LivePhotoDetector.extractEmbeddedVideo(livp, info, videoOut);
        assertArrayEquals(mov, Files.readAllBytes(videoOut.toPath()));

        File stillOut = LivePhotoDetector.extractStillImage(livp, tempFolder.newFolder("livp_cache"));
        assertTrue(stillOut.isFile());
        assertArrayEquals(still, Files.readAllBytes(stillOut.toPath()));
        assertTrue(stillOut.getName().endsWith(".heic"));
    }

    @Test
    public void rejectsLivpWithoutVideo() throws Exception {
        File livp = tempFolder.newFile("plain.livp");
        try (java.util.zip.ZipOutputStream zos =
                     new java.util.zip.ZipOutputStream(Files.newOutputStream(livp.toPath()))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("only.jpg"));
            zos.write(new byte[]{(byte) 0xFF, (byte) 0xD8});
            zos.closeEntry();
        }
        assertNull(LivePhotoDetector.detect(livp));
    }

    @Test
    public void returnsNullForPlainImage() throws Exception {
        File img = tempFolder.newFile("plain.jpg");
        Files.write(img.toPath(), new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xD9});
        assertNull(LivePhotoDetector.detect(img));
    }

    private static byte[] mp4Box(String type, byte[] payload) {
        int size = 8 + payload.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write((size >>> 24) & 0xFF);
        out.write((size >>> 16) & 0xFF);
        out.write((size >>> 8) & 0xFF);
        out.write(size & 0xFF);
        byte[] tag = type.getBytes(StandardCharsets.US_ASCII);
        out.write(tag, 0, tag.length);
        out.write(payload, 0, payload.length);
        return out.toByteArray();
    }

    @Test
    public void scansAllXmpPacketsForMotionMarker() throws Exception {
        byte[] mp4 = fakeMp4("second_xmp_packet_video");
        String first = "<x:xmpmeta><rdf:Description GCamera:MicroVideo=\"0\"/></x:xmpmeta>";
        String second = "<x:xmpmeta><rdf:Description GCamera:MicroVideo=\"1\" "
                + "GCamera:MicroVideoOffset=\"" + mp4.length + "\"/></x:xmpmeta>";
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        jpeg.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1});
        jpeg.write(first.getBytes(StandardCharsets.ISO_8859_1));
        jpeg.write(new byte[64]);
        int expectedOffset = jpeg.size() + second.getBytes(StandardCharsets.ISO_8859_1).length;
        jpeg.write(second.getBytes(StandardCharsets.ISO_8859_1));
        jpeg.write(mp4);
        File img = tempFolder.newFile("second_xmp.jpg");
        Files.write(img.toPath(), jpeg.toByteArray());

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals(expectedOffset, info.videoOffset);
    }

    @Test
    public void ignoresAppleDoubleAndMacMetadataEntriesInLivp() throws Exception {
        byte[] still = new byte[]{(byte) 0xFF, (byte) 0xD8, 1, 2, (byte) 0xFF, (byte) 0xD9};
        byte[] mov = fakeMp4("real_livp_video");
        File livp = tempFolder.newFile("clean.LIVP");
        try (java.util.zip.ZipOutputStream zos =
                     new java.util.zip.ZipOutputStream(Files.newOutputStream(livp.toPath()))) {
            zos.putNextEntry(new java.util.zip.ZipEntry("__MACOSX/._clean.heic"));
            zos.write(new byte[]{(byte) 0xFF, (byte) 0xD8, 9});
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("._fake.mov"));
            zos.write(new byte[]{1, 2, 3});
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("__MACOSX/clean.mov"));
            zos.write(new byte[]{4, 5, 6});
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("clean.heic"));
            zos.write(still);
            zos.closeEntry();
            zos.putNextEntry(new java.util.zip.ZipEntry("clean.mov"));
            zos.write(mov);
            zos.closeEntry();
        }
        LivePhotoDetector.Info info = LivePhotoDetector.detect(livp);
        assertNotNull(info);
        assertTrue(info.isEmbedded());
        assertEquals("clean.mov", info.containerEntry);
        assertEquals("video/quicktime", info.mime);

        File cache = tempFolder.newFolder("livp_clean_cache");
        File stillOut = LivePhotoDetector.extractStillImage(livp, cache);
        assertArrayEquals(still, Files.readAllBytes(stillOut.toPath()));
        String[] names = cache.list();
        assertNotNull(names);
        assertEquals(1, names.length);
        assertTrue(!names[0].endsWith(".tmp"));
    }

    @Test
    public void ignoresTrailerMarkerInsideMp4Payload() throws Exception {
        byte[] ftyp = mp4Box("ftyp", "isom\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1));
        byte[] mdatPayload = new byte[256];
        byte[] text = "video-data".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(text, 0, mdatPayload, 0, text.length);
        byte[] marker = "SEFH".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(marker, 0, mdatPayload, 200, marker.length);
        byte[] mdat = mp4Box("mdat", mdatPayload);
        ByteArrayOutputStream mp4 = new ByteArrayOutputStream();
        mp4.write(ftyp);
        mp4.write(mdat);
        byte[] video = mp4.toByteArray();

        ByteArrayOutputStream fileData = new ByteArrayOutputStream();
        fileData.write(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0});
        fileData.write(new byte[512]);
        int videoStart = fileData.size();
        fileData.write(video);
        fileData.write(marker);
        fileData.write(new byte[]{1, 2, 3, 4});
        File img = tempFolder.newFile("embedded_marker.jpg");
        Files.write(img.toPath(), fileData.toByteArray());

        LivePhotoDetector.Info info = LivePhotoDetector.detect(img);
        assertNotNull(info);
        assertEquals(videoStart, info.videoOffset);
        assertEquals(video.length, info.videoLength);
        File out = new File(tempFolder.getRoot(), "embedded_marker.mp4");
        LivePhotoDetector.extractEmbeddedVideo(img, info, out);
        assertArrayEquals(video, Files.readAllBytes(out.toPath()));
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
