package io.github.abdurazaaqmohammed.domain.files;

/**
 * Pure conditional checks extracted from the preview option menus.
 * Each rule uses only String, boolean, and int values.
 * Comments give the original line in FileOpener.java.
 */
public class PreviewOptionsRules {

    public static final PreviewOptionsRules defaultInstance = new PreviewOptionsRules();

    /**
     * FileOpener.java line 1675: the option index must be inside the menu.
     */
    public boolean isValidOptionIndex(int which, int optionCount) {
        return which >= 0 && which < optionCount;
    }

    /**
     * FileOpener.java line 1685: a machine value of 0 or more marks an ELF file.
     */
    public boolean isElfMachine(int machine) {
        return machine >= 0;
    }

    /**
     * FileOpener.java line 1692: a hook entry needs an id and a plugin name.
     */
    public boolean isInvalidHookEntry(String id, String plugin) {
        return id == null || id.isEmpty() || plugin == null || plugin.isEmpty();
    }

    /**
     * FileOpener.java line 1712: a missing title falls back to the plugin name.
     */
    public boolean usesFallbackTitle(String title) {
        return title == null || title.isEmpty();
    }

    /**
     * FileOpener.java line 1959: the ARM64 magic bytes are 'A', 'R', 'M', 0x64.
     */
    public boolean isArm64Magic(int b0, int b1, int b2, int b3) {
        return b0 == 'A' && b1 == 'R' && b2 == 'M' && b3 == 0x64;
    }

    /**
     * FileOpener.java line 1966: the zImage magic value is 0x016f2818.
     */
    public boolean isZImageMagic(int magic) {
        return magic == 0x016f2818;
    }

    /**
     * FileOpener.java line 2015: the menu shows the banner only when it has text.
     */
    public boolean hasBanner(String banner) {
        return banner != null && !banner.isEmpty();
    }
}
