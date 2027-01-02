package io.github.abdurazaaqmohammed.util.svg;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.svg.SvgVectorConverter;

public class SvgVectorConverterTest {

    private static SvgVectorConverter.Result convert(String body) throws IOException {
        return SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"24\" height=\"24\" "
                        + "viewBox=\"0 0 24 24\">" + body + "</svg>");
    }

    @Test
    public void convertsMinimalDocumentDeterministically() throws IOException {
        String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"24\" height=\"24\" "
                + "viewBox=\"0 0 24 24\"><path d=\"M0 0h24v24H0z\" fill=\"#FF0000\" "
                + "stroke=\"#000000\" stroke-width=\"2\"/></svg>";
        SvgVectorConverter.Result result = SvgVectorConverter.convert(svg);

        String expected = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                + "<vector xmlns:android=\"http://schemas.android.com/apk/res/android\"\n"
                + "    android:width=\"24dp\"\n"
                + "    android:height=\"24dp\"\n"
                + "    android:viewportWidth=\"24\"\n"
                + "    android:viewportHeight=\"24\">\n"
                + "<path\n"
                + "    android:pathData=\"M0 0h24v24H0z\"\n"
                + "    android:fillColor=\"#FF0000\"\n"
                + "    android:strokeColor=\"#000000\"\n"
                + "    android:strokeWidth=\"2\" />\n"
                + "</vector>\n";
        assertEquals(expected, result.vectorXml());
        assertEquals(1, result.pathCount());
        assertTrue(result.hasPaths());
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    public void readsPixelDimensionsAndFallsBackToViewBox() throws IOException {
        SvgVectorConverter.Result px = SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"48px\" height=\"24px\">"
                        + "<path d=\"M0 0h1v1z\"/></svg>");
        assertEquals(48f, px.widthDp(), 0.001f);
        assertEquals(24f, px.heightDp(), 0.001f);

        SvgVectorConverter.Result box = SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 12 6\">"
                        + "<path d=\"M0 0h1v1z\"/></svg>");
        assertEquals(12f, box.widthDp(), 0.001f);
        assertEquals(6f, box.heightDp(), 0.001f);
    }

    @Test
    public void defaultsToTwentyFourDpWithWarning() throws IOException {
        SvgVectorConverter.Result result = SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><path d=\"M0 0h1v1z\"/></svg>");
        assertEquals(24f, result.widthDp(), 0.001f);
        assertEquals(24f, result.heightDp(), 0.001f);
        assertTrue(result.warnings().contains(SvgVectorConverter.WARNING_DEFAULT_SIZE));
    }

    @Test
    public void convertsCircleToTwoArcs() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<circle cx=\"12\" cy=\"12\" r=\"5\" fill=\"none\" stroke=\"#00FF00\"/>");
        assertTrue(result.vectorXml().contains(
                "android:pathData=\"M 7,12 a 5,5 0 1 0 10,0 a 5,5 0 1 0 -10,0 Z\""));
        assertTrue(result.vectorXml().contains("android:strokeColor=\"#00FF00\""));
        assertFalse(result.vectorXml().contains("android:fillColor"));
    }

    @Test
    public void convertsEllipse() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<ellipse cx=\"6\" cy=\"4\" rx=\"6\" ry=\"4\" fill=\"#112233\"/>");
        assertTrue(result.vectorXml().contains(
                "android:pathData=\"M 0,4 a 6,4 0 1 0 12,0 a 6,4 0 1 0 -12,0 Z\""));
    }

    @Test
    public void convertsSharpRect() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<rect x=\"1\" y=\"2\" width=\"10\" height=\"8\" fill=\"#0000FF\"/>");
        assertTrue(result.vectorXml().contains(
                "android:pathData=\"M 1,2 h 10 v 8 h -10 Z\""));
    }

    @Test
    public void convertsRoundedRectToArcs() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<rect x=\"1\" y=\"2\" width=\"10\" height=\"8\" rx=\"2\" ry=\"2\" fill=\"#0000FF\"/>");
        assertTrue(result.vectorXml().contains(
                "android:pathData=\"M 3,2 h 6 a 2,2 0 0 1 2,2 v 4 a 2,2 0 0 1 -2,2 "
                        + "h -6 a 2,2 0 0 1 -2,-2 v -4 a 2,2 0 0 1 2,-2 Z\""));
    }

    @Test
    public void convertsLineAndPolygon() throws IOException {
        SvgVectorConverter.Result line = SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><line x1=\"1\" y1=\"2\" x2=\"3\" "
                        + "y2=\"4\" stroke=\"#FFFFFF\"/></svg>");
        assertTrue(line.vectorXml().contains("android:pathData=\"M 1,2 L 3,4\""));

        SvgVectorConverter.Result polygon = convert(
                "<polygon points=\"0,0 10,0 10,10\" fill=\"#ABCDEF\"/>");
        assertTrue(polygon.vectorXml().contains(
                "android:pathData=\"M 0,0 L 10,0 L 10,10 Z\""));
    }

    @Test
    public void groupTransformBecomesVectorGroup() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<g transform=\"translate(4 6)\">"
                        + "<path d=\"M0 0h2v2z\" fill=\"#111111\"/></g>");
        String xml = result.vectorXml();
        assertTrue(xml.contains("<group android:translateX=\"4\""));
        assertTrue(xml.contains("android:translateY=\"6\">"));
        assertTrue(xml.contains("</group>"));
    }

    @Test
    public void rotationMatrixDecomposesToGroupRotation() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<g transform=\"matrix(0 1 -1 0 0 0)\">"
                        + "<path d=\"M0 0h2v2z\" fill=\"#111111\"/></g>");
        assertTrue(result.vectorXml().contains("android:rotation=\"90\""));
    }

    @Test
    public void shearedGroupChildrenAreKeptUntransformedWithWarning() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<g transform=\"skewX(20)\">"
                        + "<path d=\"M0 0h2v2z\" fill=\"#111111\"/></g>");
        String xml = result.vectorXml();
        assertFalse(xml.contains("<group"));
        // The transform cannot be expressed, but the artwork must not vanish.
        assertTrue(xml.contains("M0 0h2v2z"));
        assertTrue(result.warnings().toString().contains("shear"));
    }

    @Test
    public void shapeTransformBecomesGroup() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<rect x=\"1\" y=\"2\" width=\"10\" height=\"8\" fill=\"#0000FF\""
                        + " transform=\"translate(4 6)\"/>");
        String xml = result.vectorXml();
        assertTrue(xml.contains("<group android:translateX=\"4\""));
        assertTrue(xml.contains("android:translateY=\"6\">"));
        assertTrue(xml.contains("M 1,2 h 10 v 8 h -10 Z"));
        assertTrue(xml.contains("</group>"));
    }

    @Test
    public void identityGroupKeepsChildrenWithoutGroup() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<g transform=\"translate(0 0)\">"
                        + "<path d=\"M0 0h2v2z\" fill=\"#111111\"/></g>");
        String xml = result.vectorXml();
        assertFalse(xml.contains("<group"));
        assertTrue(xml.contains("M0 0h2v2z"));
    }

    @Test
    public void alphaHexColorsRotateToAndroidOrder() throws IOException {
        // SVG #RRGGBBAA -> Android #AARRGGBB; CSS #RGBA -> #AARRGGBB.
        SvgVectorConverter.Result eight = convert("<path d=\"M0 0h1v1z\" fill=\"#FF0000FF\"/>");
        assertTrue(eight.vectorXml().contains("android:fillColor=\"#FFFF0000\""));
        SvgVectorConverter.Result four = convert("<path d=\"M0 0h1v1z\" fill=\"#F008\"/>");
        assertTrue(four.vectorXml().contains("android:fillColor=\"#88FF0000\""));
    }

    @Test
    public void styleClipPathAndClassesWarn() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<style>.accent{fill:#FF0000}</style>"
                        + "<clipPath id=\"c\"><rect width=\"5\" height=\"5\"/></clipPath>"
                        + "<path class=\"accent\" d=\"M0 0h2v2z\" fill=\"#111111\"/>");
        String warnings = result.warnings().toString();
        assertTrue(warnings, warnings.contains("CSS"));
        assertTrue(warnings, warnings.contains("clipPath"));
    }

    @Test
    public void compactSignedPointsParse() throws IOException {
        // Sign-as-separator and dot-as-separator forms must not drop the shape.
        SvgVectorConverter.Result result = convert(
                "<polygon points=\"0-5 10-5 10 10\" fill=\"#111111\"/>");
        assertTrue(result.vectorXml().contains("M 0,-5 L 10,-5 L 10,10 Z"));
        SvgVectorConverter.Result dots = convert(
                "<line x1=\".5\" y1=\".5\" x2=\"5.5\" y2=\"5\" stroke=\"#111111\"/>");
        assertTrue(dots.vectorXml().contains("M 0.5,0.5 L 5.5,5"));
    }

    @Test
    public void styleAttributeCarriesFillAndAlpha() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<path d=\"M0 0h2v2z\" style=\"fill:#00FF00;fill-opacity:0.5\"/>");
        String xml = result.vectorXml();
        assertTrue(xml.contains("android:fillColor=\"#00FF00\""));
        assertTrue(xml.contains("android:fillAlpha=\"0.5\""));
    }

    @Test
    public void opacityMultipliesWithFillOpacity() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<path d=\"M0 0h2v2z\" fill=\"#000000\" opacity=\"0.5\" fill-opacity=\"0.8\"/>");
        assertTrue(result.vectorXml().contains("android:fillAlpha=\"0.4\""));
    }

    @Test
    public void shortHexNamedAndRgbColors() throws IOException {
        SvgVectorConverter.Result shortHex = convert("<path d=\"M0 0h1v1z\" fill=\"#0f0\"/>");
        assertTrue(shortHex.vectorXml().contains("android:fillColor=\"#00FF00\""));

        SvgVectorConverter.Result named = convert("<path d=\"M0 0h1v1z\" fill=\"red\"/>");
        assertTrue(named.vectorXml().contains("android:fillColor=\"#FF0000\""));

        SvgVectorConverter.Result rgb = convert("<path d=\"M0 0h1v1z\" fill=\"rgb(255, 0, 0)\"/>");
        assertTrue(rgb.vectorXml().contains("android:fillColor=\"#FF0000\""));
    }

    @Test
    public void gradientFillUsesFirstStop() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<defs><linearGradient id=\"g\"><stop offset=\"0\" stop-color=\"#123456\"/>"
                        + "<stop offset=\"1\" stop-color=\"#654321\"/></linearGradient></defs>"
                        + "<path d=\"M0 0h2v2z\" fill=\"url(#g)\"/>");
        assertTrue(result.vectorXml().contains("android:fillColor=\"#123456\""));
    }

    @Test
    public void displayNoneIsSkipped() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<path d=\"M0 0h1v1z\" fill=\"#000000\" display=\"none\"/>"
                        + "<path d=\"M1 1h2v2z\" fill=\"#111111\"/>");
        assertEquals(1, result.pathCount());
        assertFalse(result.vectorXml().contains("M0 0h1v1z"));
    }

    @Test
    public void fillRuleEvenOddIsPreserved() throws IOException {
        SvgVectorConverter.Result result = convert(
                "<path d=\"M0 0h10v10H0z\" fill=\"#000000\" fill-rule=\"evenodd\"/>");
        assertTrue(result.vectorXml().contains("android:fillType=\"evenOdd\""));
    }

    @Test
    public void viewBoxOffsetBecomesRootTranslateGroup() throws IOException {
        SvgVectorConverter.Result result = SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"50\" "
                        + "viewBox=\"10 20 100 50\"><path d=\"M0 0h1v1z\"/></svg>");
        String xml = result.vectorXml();
        assertTrue(xml.contains("android:translateX=\"-10\""));
        assertTrue(xml.contains("android:translateY=\"-20\""));
        assertTrue(xml.contains("android:viewportWidth=\"100\""));
        assertTrue(xml.contains("android:viewportHeight=\"50\""));
    }

    @Test
    public void textElementsWarnInsteadOfRendering() throws IOException {
        SvgVectorConverter.Result result = convert("<text x=\"0\" y=\"10\">hi</text>");
        assertEquals(0, result.pathCount());
        assertFalse(result.hasPaths());
        assertTrue(result.warnings().toString().contains("text"));
    }

    @Test
    public void uniqueSiblingAddsCounterInsteadOfOverwriting() throws IOException {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("svg-names");
        java.io.File source = new java.io.File(dir.toFile(), "icon.svg");
        try {
            java.io.File first = SvgVectorConverter.uniqueSibling(source, ".vector.xml");
            assertEquals("icon.vector.xml", first.getName());
            assertTrue(first.createNewFile());

            java.io.File second = SvgVectorConverter.uniqueSibling(source, ".vector.xml");
            assertEquals("icon-2.vector.xml", second.getName());
            assertTrue(second.createNewFile());

            java.io.File third = SvgVectorConverter.uniqueSibling(source, ".vector.xml");
            assertEquals("icon-3.vector.xml", third.getName());
        } finally {
            java.io.File[] files = dir.toFile().listFiles();
            if (files != null) for (java.io.File file : files) file.delete();
            dir.toFile().delete();
        }
    }

    @Test
    public void writeVectorBesideNamesOutputFromSource() throws IOException {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("svg-write");
        java.io.File source = new java.io.File(dir.toFile(), "logo.svg");
        try {
            SvgVectorConverter.Result result = SvgVectorConverter.convertFile(
                    write(source, "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"8\" height=\"8\">"
                            + "<rect width=\"8\" height=\"8\" fill=\"#010203\"/></svg>"));
            java.io.File target = SvgVectorConverter.writeVectorBeside(source, result);
            assertEquals("logo.vector.xml", target.getName());
            String written = new String(java.nio.file.Files.readAllBytes(target.toPath()),
                    java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(result.vectorXml(), written);
        } finally {
            java.io.File[] files = dir.toFile().listFiles();
            if (files != null) for (java.io.File file : files) file.delete();
            dir.toFile().delete();
        }
    }

    private static java.io.File write(java.io.File file, String content) throws IOException {
        java.nio.file.Files.write(file.toPath(),
                content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return file;
    }

    @Test
    public void rootFillInheritsToChildren() throws IOException {
        SvgVectorConverter.Result result = SvgVectorConverter.convert(
                "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"10\" height=\"10\" fill=\"#334455\">"
                        + "<path d=\"M0 0h5v5z\"/></svg>");
        assertTrue(result.vectorXml().contains("android:fillColor=\"#334455\""));
    }

    @Test
    public void malformedXmlThrows() {
        try {
            SvgVectorConverter.convert("<svg><path></svg>");
            fail("expected IOException");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("well-formed"));
        }
    }

    @Test
    public void nonSvgRootThrows() {
        try {
            SvgVectorConverter.convert("<html><body/></html>");
            fail("expected IOException");
        } catch (IOException expected) {
            assertTrue(expected.getMessage().contains("<svg>"));
        }
    }
}
