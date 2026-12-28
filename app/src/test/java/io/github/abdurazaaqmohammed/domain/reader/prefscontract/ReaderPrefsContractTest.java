package io.github.abdurazaaqmohammed.domain.reader.prefscontract;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.Alignment;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.FitMode;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.FontFamily;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.Orientation;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.PageMode;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs.ThemeMode;

import org.junit.Test;

/** Pure JVM contract tests for the {@link ReaderPrefs} snapshot value object. */
public class ReaderPrefsContractTest {

    @Test
    public void constructorInitializesAll19DefaultFields() {
        assertDefaultPrefs(new ReaderPrefs());
    }

    @Test
    public void defaultsReturnsDefaultSnapshotInNewInstance() {
        ReaderPrefs first = ReaderPrefs.defaults();
        ReaderPrefs second = ReaderPrefs.defaults();
        assertNotSame(first, second);
        assertDefaultPrefs(first);
        assertDefaultPrefs(second);
    }

    @Test
    public void themeModeValuesMatchDeclaredOrderAndCount() {
        ThemeMode[] expected = {ThemeMode.SYSTEM, ThemeMode.DAY, ThemeMode.NIGHT,
                ThemeMode.SEPIA, ThemeMode.CONSOLE};
        ThemeMode[] actual = ThemeMode.values();
        assertEquals(5, actual.length);
        assertArrayEquals(expected, actual);
    }

    @Test
    public void fontFamilyValuesMatchDeclaredOrderAndCount() {
        FontFamily[] expected = {FontFamily.SERIF, FontFamily.SANS,
                FontFamily.MONOSPACE, FontFamily.SYSTEM};
        FontFamily[] actual = FontFamily.values();
        assertEquals(4, actual.length);
        assertArrayEquals(expected, actual);
    }

    @Test
    public void alignmentValuesMatchDeclaredOrderAndCount() {
        Alignment[] expected = {Alignment.START, Alignment.JUSTIFY, Alignment.CENTER};
        Alignment[] actual = Alignment.values();
        assertEquals(3, actual.length);
        assertArrayEquals(expected, actual);
    }

    @Test
    public void pageModeValuesMatchDeclaredOrderAndCount() {
        PageMode[] expected = {PageMode.SCROLL, PageMode.PAGED};
        PageMode[] actual = PageMode.values();
        assertEquals(2, actual.length);
        assertArrayEquals(expected, actual);
    }

    @Test
    public void fitModeValuesMatchDeclaredOrderAndCount() {
        FitMode[] expected = {FitMode.WIDTH, FitMode.PAGE};
        FitMode[] actual = FitMode.values();
        assertEquals(2, actual.length);
        assertArrayEquals(expected, actual);
    }

    @Test
    public void orientationValuesMatchDeclaredOrderAndCount() {
        Orientation[] expected = {Orientation.AUTO, Orientation.PORTRAIT,
                Orientation.LANDSCAPE};
        Orientation[] actual = Orientation.values();
        assertEquals(3, actual.length);
        assertArrayEquals(expected, actual);
    }

    @Test
    public void withThemeModeReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withThemeMode(ThemeMode.CONSOLE);
        ReaderPrefs expected = new ReaderPrefs(
                ThemeMode.CONSOLE, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withFontFamilyReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withFontFamily(FontFamily.SANS);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, FontFamily.SANS, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withFontSizeReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withFontSize(31);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, 31, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withLineSpacingX10ReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withLineSpacingX10(25);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, 25,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withMarginDpReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withMarginDp(34);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                34, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withAlignmentReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withAlignment(Alignment.CENTER);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, Alignment.CENTER, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withBoldTextReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withBoldText(false);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, false, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withBrightnessReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withBrightness(185);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, 185, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withContrastReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withContrast(140);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, 140,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withPageModeReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withPageMode(PageMode.SCROLL);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                PageMode.SCROLL, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withFitModeReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withFitMode(FitMode.WIDTH);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, FitMode.WIDTH, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withOrientationReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withOrientation(Orientation.PORTRAIT);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, Orientation.PORTRAIT, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withKeepScreenOnReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withKeepScreenOn(true);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, true, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withTapZonesReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withTapZones(true);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, true,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withVolumeKeysReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withVolumeKeys(true);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                true, base.ttsRate, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withTtsRateReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withTtsRate(1.85f);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, 1.85f, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withTtsRateX10DividesBy10fAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withTtsRateX10(27);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, 27 / 10f, base.ttsPitch, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertEquals(2.7f, result.ttsRate, 0.0f);
        assertPrefsEquals(before, base);

        ReaderPrefs fractional = base.withTtsRateX10(7);
        assertNotSame(base, fractional);
        assertEquals(0.7f, fractional.ttsRate, 0.0f);
        assertEquals(base.ttsPitch, fractional.ttsPitch, 0.0f);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withTtsPitchReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withTtsPitch(1.15f);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, 1.15f, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withTtsPitchX10DividesBy10fAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withTtsPitchX10(19);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, 19 / 10f, base.eyeProtection, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertEquals(1.9f, result.ttsPitch, 0.0f);
        assertPrefsEquals(before, base);

        ReaderPrefs fractional = base.withTtsPitchX10(6);
        assertNotSame(base, fractional);
        assertEquals(0.6f, fractional.ttsPitch, 0.0f);
        assertEquals(base.ttsRate, fractional.ttsRate, 0.0f);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withEyeProtectionReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withEyeProtection(false);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, false, base.eyeIntensity);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    @Test
    public void withEyeIntensityReturnsNewInstanceAndPreservesOther18Fields() {
        ReaderPrefs base = nonDefaultPrefs();
        ReaderPrefs before = copyOf(base);
        ReaderPrefs result = base.withEyeIntensity(88);
        ReaderPrefs expected = new ReaderPrefs(
                base.themeMode, base.fontFamily, base.fontSize, base.lineSpacingX10,
                base.marginDp, base.alignment, base.boldText, base.brightness, base.contrast,
                base.pageMode, base.fitMode, base.orientation, base.keepScreenOn, base.tapZones,
                base.volumeKeys, base.ttsRate, base.ttsPitch, base.eyeProtection, 88);
        assertNotSame(base, result);
        assertPrefsEquals(expected, result);
        assertPrefsEquals(before, base);
    }

    private static void assertDefaultPrefs(ReaderPrefs prefs) {
        assertEquals("themeMode", ThemeMode.SYSTEM, prefs.themeMode);
        assertEquals("fontFamily", FontFamily.SERIF, prefs.fontFamily);
        assertEquals("fontSize", 18, prefs.fontSize);
        assertEquals("lineSpacingX10", 16, prefs.lineSpacingX10);
        assertEquals("marginDp", 18, prefs.marginDp);
        assertEquals("alignment", Alignment.START, prefs.alignment);
        assertEquals("boldText", false, prefs.boldText);
        assertEquals("brightness", 100, prefs.brightness);
        assertEquals("contrast", 100, prefs.contrast);
        assertEquals("pageMode", PageMode.SCROLL, prefs.pageMode);
        assertEquals("fitMode", FitMode.WIDTH, prefs.fitMode);
        assertEquals("orientation", Orientation.AUTO, prefs.orientation);
        assertEquals("keepScreenOn", true, prefs.keepScreenOn);
        assertEquals("tapZones", true, prefs.tapZones);
        assertEquals("volumeKeys", true, prefs.volumeKeys);
        assertEquals("ttsRate", 1.0f, prefs.ttsRate, 0.0f);
        assertEquals("ttsPitch", 1.0f, prefs.ttsPitch, 0.0f);
        assertEquals("eyeProtection", false, prefs.eyeProtection);
        assertEquals("eyeIntensity", 30, prefs.eyeIntensity);
    }

    private static ReaderPrefs nonDefaultPrefs() {
        return new ReaderPrefs(ThemeMode.SEPIA, FontFamily.MONOSPACE, 23, 19, 27,
                Alignment.JUSTIFY, true, 72, 118, PageMode.PAGED, FitMode.PAGE,
                Orientation.LANDSCAPE, false, false, false, 1.35f, 0.85f, true, 64);
    }

    private static ReaderPrefs copyOf(ReaderPrefs p) {
        return new ReaderPrefs(p.themeMode, p.fontFamily, p.fontSize, p.lineSpacingX10,
                p.marginDp, p.alignment, p.boldText, p.brightness, p.contrast,
                p.pageMode, p.fitMode, p.orientation, p.keepScreenOn, p.tapZones,
                p.volumeKeys, p.ttsRate, p.ttsPitch, p.eyeProtection, p.eyeIntensity);
    }

    private static void assertPrefsEquals(ReaderPrefs expected, ReaderPrefs actual) {
        assertEquals("themeMode", expected.themeMode, actual.themeMode);
        assertEquals("fontFamily", expected.fontFamily, actual.fontFamily);
        assertEquals("fontSize", expected.fontSize, actual.fontSize);
        assertEquals("lineSpacingX10", expected.lineSpacingX10, actual.lineSpacingX10);
        assertEquals("marginDp", expected.marginDp, actual.marginDp);
        assertEquals("alignment", expected.alignment, actual.alignment);
        assertEquals("boldText", expected.boldText, actual.boldText);
        assertEquals("brightness", expected.brightness, actual.brightness);
        assertEquals("contrast", expected.contrast, actual.contrast);
        assertEquals("pageMode", expected.pageMode, actual.pageMode);
        assertEquals("fitMode", expected.fitMode, actual.fitMode);
        assertEquals("orientation", expected.orientation, actual.orientation);
        assertEquals("keepScreenOn", expected.keepScreenOn, actual.keepScreenOn);
        assertEquals("tapZones", expected.tapZones, actual.tapZones);
        assertEquals("volumeKeys", expected.volumeKeys, actual.volumeKeys);
        assertEquals("ttsRate", expected.ttsRate, actual.ttsRate, 0.0f);
        assertEquals("ttsPitch", expected.ttsPitch, actual.ttsPitch, 0.0f);
        assertEquals("eyeProtection", expected.eyeProtection, actual.eyeProtection);
        assertEquals("eyeIntensity", expected.eyeIntensity, actual.eyeIntensity);
    }
}
