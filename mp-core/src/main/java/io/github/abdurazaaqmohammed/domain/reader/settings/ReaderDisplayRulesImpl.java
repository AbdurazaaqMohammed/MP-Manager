package io.github.abdurazaaqmohammed.domain.reader.settings;

import java.util.Locale;

/** Pure Java implementation of ReaderDisplayRules matching ReaderSettings formulas. */
public final class ReaderDisplayRulesImpl implements ReaderDisplayRules {

    public ReaderDisplayRulesImpl() {
    }

    @Override
    public int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public PaletteColors palette(ReaderPrefs prefs, boolean systemNight) {
        ReaderPrefs.ThemeMode mode = prefs == null ? ReaderPrefs.ThemeMode.SYSTEM : prefs.themeMode;
        return palette(mode, systemNight);
    }

    @Override
    public PaletteColors palette(ReaderPrefs.ThemeMode mode, boolean systemNight) {
        ReaderPrefs.ThemeMode resolved = mode == null ? ReaderPrefs.ThemeMode.SYSTEM : mode;
        boolean night = resolved == ReaderPrefs.ThemeMode.NIGHT
                || (resolved == ReaderPrefs.ThemeMode.SYSTEM && systemNight);
        switch (resolved) {
            case SEPIA:
                return new PaletteColors(0xFFF3E9D2, 0xFF433422, 0xFF8A7557, 0xFF8D5A2B, 0xFFE8CF9F);
            case CONSOLE:
                return new PaletteColors(0xFF0B1710, 0xFFB9E7C4, 0xFF6FA37F, 0xFF7DE3A7, 0xFF1E4630);
            case DAY:
                return new PaletteColors(0xFFFAF7F2, 0xFF1F1B16, 0xFF6F6459, 0xFF1565C0, 0xFFFFE0B2);
            case NIGHT:
                return new PaletteColors(0xFF000000, 0xFFE6E1E5, 0xFF9E9A9F, 0xFF8AB4F8, 0xFF4A4458);
            default:
                return night
                        ? new PaletteColors(0xFF121212, 0xFFE6E1E5, 0xFF9E9A9F, 0xFF8AB4F8, 0xFF4A4458)
                        : new PaletteColors(0xFFFAF7F2, 0xFF1F1B16, 0xFF6F6459, 0xFF1565C0, 0xFFFFE0B2);
        }
    }

    @Override
    public String cssFamily(ReaderPrefs.FontFamily family) {
        ReaderPrefs.FontFamily resolved = family == null ? ReaderPrefs.FontFamily.SERIF : family;
        switch (resolved) {
            case SANS: return "'Noto Sans',sans-serif";
            case MONOSPACE: return "'Noto Sans Mono',monospace";
            case SYSTEM: return "system-ui,sans-serif";
            default: return "Georgia,'Noto Serif',serif";
        }
    }

    @Override
    public String readingStyle(ReaderPrefs prefs, PaletteColors palette) {
        ReaderPrefs snapshot = prefs == null ? new ReaderPrefs() : prefs;
        PaletteColors p = palette != null ? palette : palette(snapshot, false);
        String align = snapshot.alignment == ReaderPrefs.Alignment.JUSTIFY ? "justify"
                : snapshot.alignment == ReaderPrefs.Alignment.CENTER ? "center" : "start";
        int m = snapshot.marginDp;
        return "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>"
                + "html,body{margin:0;padding:" + m + "px " + (m + 2) + "px 64px;background:#"
                + hex(p.background) + ";color:#" + hex(p.foreground) + ";font-family:"
                + cssFamily(snapshot.fontFamily)
                + ";font-size:" + snapshot.fontSize + "px;line-height:" + (snapshot.lineSpacingX10 / 10f)
                + ";overflow-wrap:break-word;text-align:" + align + ";"
                + (snapshot.boldText ? "font-weight:600;" : "")
                + "max-width:100%;overflow-x:hidden;}"
                + "img,svg,video{max-width:100%!important;height:auto!important;}"
                + "div,figure,table,p{max-width:100%!important;box-sizing:border-box;}"
                + "h1,h2,h3,h4{line-height:1.3;}"
                + "a{color:#" + hex(p.link) + ";}"
                + "blockquote{margin:1em 0;padding:0 1em;border-left:3px solid #" + hex(p.muted)
                + ";color:#" + hex(p.muted) + ";}"
                + "hr{border:0;border-top:1px solid #" + hex(p.muted) + ";opacity:.4;}"
                + "::selection{background:#" + hex(p.selection) + ";}"
                + "mark{background:#" + hex(p.selection) + ";color:inherit;}"
                + "</style>";
    }

    @Override
    public String hex(int argb) {
        return String.format(Locale.ROOT, "%06X", argb & 0xFFFFFF);
    }
}
