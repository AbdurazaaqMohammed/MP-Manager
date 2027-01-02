package io.github.abdu.ui.editor.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import javax.xml.parsers.DocumentBuilderFactory;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.UIHelper;
import io.github.abdu.ui.editor.arsc.ArscTextActivity;
import io.github.abdu.ui.editor.core.TextActionWindow;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.ui.editor.core.UnifiedEditorSyntaxUiOps;
import io.github.abdu.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdu.ui.editor.dex.views.CustomCompletionLayout;
import io.github.abdu.ui.editor.hex.HexEditorActivity;
import io.github.abdu.ui.editor.html.HtmlViewerActivity;

/**
 * Regression guards for dark/black/light theme support across editor popups,
 * menus, HTML/ARSC viewers, and monochrome vector icons.
 */
public class TextActionWindowThemeTest {

    private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    private static final List<String> MONOCHROME_FILL_DRAWABLES = Arrays.asList(
            "ic_arrow_down_mt.xml",
            "ic_arrow_up_mt.xml",
            "ic_close_mt.xml",
            "ic_compress_code_mt.xml",
            "ic_delete_mt.xml",
            "ic_duplicate_mt.xml",
            "ic_edit_mt.xml",
            "ic_empty_mt.xml",
            "ic_eye_mt.xml",
            "ic_format_code_mt.xml",
            "ic_goto_mt.xml",
            "ic_hash_mt.xml",
            "ic_instruction_query_mt.xml",
            "ic_java_mt.xml",
            "ic_jump_line_mt.xml",
            "ic_left_arrow_mt.xml",
            "ic_link_mt.xml",
            "ic_lowercase_mt.xml",
            "ic_paste_mt.xml",
            "ic_replace_mt.xml",
            "ic_right_arrow_mt.xml",
            "ic_selectall_mt.xml",
            "ic_setting_mt.xml",
            "ic_share_mt.xml",
            "ic_tag_mt.xml",
            "ic_text_select_start_mt.xml",
            "ic_translate_mt.xml",
            "ic_uppercase_mt.xml",
            "ic_wrap_text_mt.xml",
            "hex_undo_24px.xml",
            "hex_redo_24px.xml",
            "hex_keyboard_24px.xml",
            "ic_exit.xml",
            "drag_handle_24px.xml",
            "baseline_task_24.xml",
            "ic_flow_diagram.xml",
            "ic_locate.xml",
            "screen_ocr_24px.xml",
            "ic_hammer.xml",
            "ic_inspect.xml",
            "ic_chevron_right.xml"
    );

    @Test
    public void monochromeIconsUseThemeTintInsteadOfHardcodedColors() throws Exception {
        File drawableDir = locateRepoFile("mp-ui/src/main/res/drawable");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);

        for (String name : MONOCHROME_FILL_DRAWABLES) {
            Element root = parseVectorRoot(factory, drawableDir, name);
            NodeList paths = root.getElementsByTagName("path");
            assertTrue(name + " must contain at least one path", paths.getLength() > 0);
            for (int i = 0; i < paths.getLength(); i++) {
                Element path = (Element) paths.item(i);
                assertEquals(
                        name + " path must use @android:color/white so tint works on light and dark themes",
                        "@android:color/white",
                        path.getAttributeNS(ANDROID_NS, "fillColor")
                );
            }
        }
    }

    @Test
    public void textActionWindowUsesThemeSurfaceAndBluishWhiteJumpTint() throws Exception {
        String source = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/core/TextActionWindow.java");

        assertFalse("Must not hardcode white background (-1)", source.contains("backgroundDrawable.setColor(-1)"));
        assertTrue("Should resolve elevated surface via ThemeRegistry", source.contains("ThemeRegistry.elevatedSurfaceColor"));
        assertTrue("Should resolve onSurface via ThemeRegistry", source.contains("ThemeRegistry.onSurfaceColor"));
        assertTrue("Should use bluish white jump tint in dark mode", source.contains("0xFFC7E4FC"));
        assertTrue("Should refresh theme in displayWindow", source.contains("public void displayWindow()"));
        assertTrue("Should refresh theme on editor color scheme change", source.contains("protected void applyColorScheme()"));
        assertTrue("Should apply ImageTintList on popup buttons", source.contains("ImageViewCompat.setImageTintList"));

        String fragment = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/core/UnifiedEditorFragment.java");
        assertTrue(
                "UnifiedEditorFragment.applyThemeInPlace should delegate to the syntax ops satellite",
                fragment.contains("UnifiedEditorSyntaxUiOps.applyThemeInPlace(this)")
        );
        String syntaxOps = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/core/UnifiedEditorSyntaxUiOps.java");
        assertTrue(
                "UnifiedEditorSyntaxUiOps.applyThemeInPlace should refresh TextActionWindow",
                syntaxOps.contains("fragment.currentActionWindow.applyTheme()")
        );
    }

    @Test
    public void viewersMenusAndDialogsAvoidHardcodedLightOrWhiteTextColors() throws Exception {
        String arsc = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/arsc/ArscTextActivity.java");
        assertFalse("ArscTextActivity must not fall back to 0xFFFFFFFF", arsc.contains("0xFFFFFFFF"));
        assertTrue("ArscTextActivity should use ThemeRegistry.elevatedSurfaceColor", arsc.contains("ThemeRegistry.elevatedSurfaceColor"));

        String completion = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/dex/views/CustomCompletionLayout.java");
        assertFalse("CustomCompletionLayout must not initialize background to Color.WHITE", completion.contains("gd.setColor(Color.WHITE)"));
        assertTrue("CustomCompletionLayout should use ThemeRegistry.elevatedSurfaceColor", completion.contains("ThemeRegistry.elevatedSurfaceColor"));

        String html = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/html/HtmlViewerActivity.java");
        assertFalse("HtmlViewerActivity must not force WebView Color.WHITE unconditionally", html.contains("webView.setBackgroundColor(Color.WHITE)"));
        assertTrue("HtmlViewerActivity should configure WebView darkening", html.contains("setAlgorithmicDarkeningAllowed"));

        String hex = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/hex/HexEditorActivity.java");
        assertTrue("HexEditorActivity must tint menu icons", hex.contains("ThemeRegistry.tintMenuIcons(this, menu)"));

        String trans = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/editor/dex/activity/TranslationModeActivity.java");
        assertTrue("TranslationModeActivity must tint menu icons", trans.contains("ThemeRegistry.tintMenuIcons(this, menu)"));

        String uiHelper = readRepoText("mp-ui/src/main/java/io/github/abdu/ui/common/util/UIHelper.java");
        assertFalse("UIHelper.styleEditText must not hardcode Color.WHITE", uiHelper.contains("editText.setTextColor(Color.WHITE)"));
        assertTrue("UIHelper should use ThemeRegistry.onSurfaceColor", uiHelper.contains("ThemeRegistry.onSurfaceColor"));
    }

    private static Element parseVectorRoot(DocumentBuilderFactory factory, File dir, String name) throws Exception {
        File file = new File(dir, name);
        assertTrue("Missing drawable: " + name, file.isFile());
        Document doc = factory.newDocumentBuilder().parse(file);
        Element root = doc.getDocumentElement();
        assertEquals("Expected vector root in " + name, "vector", root.getTagName());
        assertEquals(
                name + " must tint from ?attr/colorControlNormal",
                "?attr/colorControlNormal",
                root.getAttributeNS(ANDROID_NS, "tint")
        );
        return root;
    }

    private static File locateRepoFile(String relativePath) {
        File direct = new File(relativePath);
        if (direct.exists()) return direct;
        File fromModule = new File("..", relativePath);
        if (fromModule.exists()) return fromModule;
        throw new AssertionError("Cannot locate " + relativePath + " from " + new File(".").getAbsolutePath());
    }

    private static String readRepoText(String relativePath) throws Exception {
        return new String(Files.readAllBytes(locateRepoFile(relativePath).toPath()), StandardCharsets.UTF_8);
    }
}
