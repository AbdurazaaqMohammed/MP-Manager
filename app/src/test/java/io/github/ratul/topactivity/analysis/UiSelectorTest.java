package io.github.ratul.topactivity.analysis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import io.github.abdu.ui.main.MainActivity;

public class UiSelectorTest {

    private static UiSnapshot snapshot(UiNode root) {
        return new UiSnapshot(root, 1L, 2L, 3L, "com.example", "MainActivity",
                200, 300, 2.0f, 1, false, 0);
    }

    private static UiNode.Builder node(int left, int top, int right, int bottom,
                                       String className) {
        return new UiNode.Builder(new UiBounds(left, top, right, bottom), className,
                "com.example");
    }

    private static UiSnapshot sample() {
        UiNode save = node(10, 20, 90, 80, "android.widget.Button")
                .resourceId("com.example:id/save")
                .text("Save changes")
                .contentDescription("Save")
                .clickable(true)
                .build();
        UiNode edit = node(10, 100, 190, 160, "android.widget.EditText")
                .resourceId("com.example:id/name")
                .hintText("Name")
                .editable(true)
                .build();
        UiNode photo = node(10, 190, 60, 240, "android.widget.ImageView")
                .contentDescription("Profile photo")
                .build();
        UiNode disabled = node(70, 240, 110, 280, "android.widget.Button")
                .text("Save")
                .clickable(true)
                .enabled(false)
                .build();
        UiNode container = node(0, 170, 200, 300, "android.widget.LinearLayout")
                .child(photo)
                .child(disabled)
                .build();
        UiNode hidden = node(0, 0, 10, 10, "android.widget.TextView")
                .text("Hidden target")
                .visibleToUser(false)
                .build();
        UiNode root = node(0, 0, 200, 300, "android.widget.FrameLayout")
                .resourceId("com.example:id/root")
                .child(save)
                .child(edit)
                .child(container)
                .child(hidden)
                .build();
        return snapshot(root);
    }

    private static List<Integer> matching(UiSnapshot snapshot, String query)
            throws UiSelector.ParseException {
        UiSelector.Query parsed = UiSelector.parse(query);
        List<Integer> result = new ArrayList<>();
        for (UiNode node : snapshot.nodes()) {
            if (parsed.matches(snapshot, node)) result.add(node.index);
        }
        return result;
    }

    private static void assertParseFails(String query) {
        try {
            UiSelector.parse(query);
            throw new AssertionError("Expected parse failure for: " + query);
        } catch (UiSelector.ParseException expected) {
            assertNotNull(expected.getMessage());
        }
    }

    @Test
    public void classIdAndAttributeSelectorsMatch() throws Exception {
        UiSnapshot snapshot = sample();
        assertEquals(2, matching(snapshot, "Button").size());
        assertEquals(2, matching(snapshot, ".Button").size());
        assertEquals(2, matching(snapshot, "android.widget.Button").size());
        assertEquals(7, matching(snapshot, "*").size());
        assertEquals(1, matching(snapshot, "#save").size());
        assertEquals(1, matching(snapshot, "#com.example:id/name").size());
        assertEquals(1, matching(snapshot, "[resource-id='name']").size());
        assertEquals(1, matching(snapshot, "[text='Save']").size());
        assertEquals(1, matching(snapshot, "[text*='changes']").size());
        assertEquals(2, matching(snapshot, "[text^='Save']").size());
        assertEquals(1, matching(snapshot, "[text$='changes']").size());
        assertEquals(1, matching(snapshot, "[desc~='^Profile photo$']").size());
        assertEquals(2, matching(snapshot, "Button[clickable=true]").size());
        assertEquals(1, matching(snapshot, "Button:disabled").size());
        assertEquals(1, matching(snapshot, "Button:enabled").size());
        assertEquals(1, matching(snapshot, ":editable").size());
        assertEquals(2, matching(snapshot, ":clickable").size());
        assertEquals(1, matching(snapshot, "[hint='Name']").size());
        assertEquals(1, matching(snapshot, "[desc='Save']").size());
    }

    @Test
    public void attributeOperatorsAndNumericComparisonsWork() throws Exception {
        UiSnapshot snapshot = sample();
        assertEquals(1, matching(snapshot, "[text='Save changes']").size());
        assertEquals(0, matching(snapshot, "[text!='Save changes'][text='Save changes']").size());
        assertEquals(2, matching(snapshot, "[resource-id!='root'][resource-id]").size());
        assertEquals(1, matching(snapshot, "[resource-id='save']").size());
        assertEquals(3, matching(snapshot, "[width>=110]").size());
        assertEquals(3, matching(snapshot, "[width>110]").size());
        assertEquals(5, matching(snapshot, "[height<=60]").size());
        assertEquals(2, matching(snapshot, "[depth=2]").size());
        assertEquals(1, matching(snapshot, "[width=180]").size());
        assertParseFails("[missing-attribute='x']");
        assertParseFails("[width='abc']");
        assertParseFails("[text='unterminated]");
        assertParseFails("[text~='[']");
    }

    @Test
    public void combinatorsAndUnionsWork() throws Exception {
        UiSnapshot snapshot = sample();
        assertEquals(1, matching(snapshot, "FrameLayout > Button").size());
        assertEquals(2, matching(snapshot, "FrameLayout Button").size());
        assertEquals(1, matching(snapshot, "LinearLayout > Button").size());
        assertEquals(1, matching(snapshot, "Button + EditText").size());
        assertEquals(1, matching(snapshot, "Button ~ LinearLayout").size());
        assertEquals(3, matching(snapshot, "Button, EditText").size());
        assertEquals(2, matching(snapshot, "#save, #name").size());
        assertEquals(1, matching(snapshot, "LinearLayout > ImageView + Button").size());
        assertEquals(0, matching(snapshot, "EditText > Button").size());
        assertParseFails("FrameLayout >");
        assertParseFails("Button:bogus");
        assertParseFails("Button[");
        assertParseFails("Button,");
    }

    @Test
    public void xpathSelectorsWork() throws Exception {
        UiSnapshot snapshot = sample();
        assertEquals(2, matching(snapshot, "//Button").size());
        assertEquals(1, matching(snapshot, "//Button[@text='Save']").size());
        assertEquals(1, matching(snapshot, "//Button[contains(@text, 'changes')]").size());
        assertEquals(2, matching(snapshot, "//Button[starts-with(@text, 'Save')]").size());
        assertEquals(1, matching(snapshot, "//*[@resource-id='com.example:id/save']").size());
        assertEquals(1, matching(snapshot, "/FrameLayout[1]/LinearLayout[1]/Button[1]").size());
        assertEquals(2, matching(snapshot, "//android.widget.Button").size());
        assertEquals(2, matching(snapshot, "//Button[@clickable=true]").size());
        assertEquals(2, matching(snapshot, "//Button[@clickable='true']").size());
        assertEquals(1, matching(snapshot, "//Button[@enabled='false']").size());
        assertParseFails("//Button[contains(@text)]");
        assertParseFails("//Button[");
        assertParseFails("//");
        assertParseFails("//Button[@missing='x']");
        assertParseFails("//Button[@text='unterminated]");
    }

    @Test
    public void generatedLocatorsRoundTripForAllNodes() throws Exception {
        UiSnapshot snapshot = sample();
        for (UiNode node : snapshot.nodes()) {
            String xpath = UiNodeLocator.toXPath(snapshot, node);
            assertFalse(xpath.isEmpty());
            UiSelector.Query query = UiSelector.parse(xpath);
            List<Integer> matches = new ArrayList<>();
            for (UiNode candidate : snapshot.nodes()) {
                if (query.matches(snapshot, candidate)) matches.add(candidate.index);
            }
            assertEquals("XPath " + xpath + " should match only node " + node.index,
                    1, matches.size());
            assertTrue(matches.contains(node.index));
        }
        UiNode edit = snapshot.nodeAt(2);
        assertEquals("//*[@resource-id='com.example:id/name']",
                UiNodeLocator.toXPath(snapshot, edit));
        String python = UiNodeLocator.toAppiumPython(snapshot, edit);
        assertTrue(python.contains("driver.find_element(By.XPATH,"));
        assertTrue(python.contains("//*[@resource-id='com.example:id/name']"));
    }

    @Test
    public void locatorFallsBackWhenTextContainsBothQuoteStyles() throws Exception {
        UiNode tricky = node(0, 0, 40, 40, "android.widget.TextView")
                .text("He said \"a\" and 'b'")
                .build();
        UiNode root = node(0, 0, 100, 100, "android.widget.FrameLayout").child(tricky).build();
        UiSnapshot snapshot = snapshot(root);
        String xpath = UiNodeLocator.toXPath(snapshot, tricky);
        assertEquals("/FrameLayout[1]/TextView[1]", xpath);
        UiSelector.Query query = UiSelector.parse(xpath);
        assertTrue(query.matches(snapshot, tricky));
        assertFalse(query.matches(snapshot, root));
        String python = UiNodeLocator.toAppiumPython(snapshot, tricky);
        assertTrue(python.contains("'/FrameLayout[1]/TextView[1]'"));
    }

    @Test
    public void apiumPythonEscapesQuotesAndUsesFallback() throws Exception {
        UiNode button = node(0, 0, 40, 40, "android.widget.Button")
                .resourceId("com.example:id/a'b")
                .build();
        UiNode root = node(0, 0, 100, 100, "android.widget.FrameLayout").child(button).build();
        UiSnapshot snapshot = snapshot(root);
        String xpath = UiNodeLocator.toXPath(snapshot, button);
        assertEquals("//*[@resource-id=\"com.example:id/a'b\"]", xpath);
        String python = UiNodeLocator.toAppiumPython(snapshot, button);
        assertTrue(python.contains("By.XPATH, \"//*[@resource-id=\\\"com.example:id/a'b\\\"]\""));
        assertNotNull(UiNodeLocator.toAppiumPython(snapshot, root));
    }

    @Test
    public void structuredDetectionKeepsPlainTextFallback() {
        assertFalse(UiSelector.isStructured("save"));
        assertFalse(UiSelector.isStructured("Save changes"));
        assertFalse(UiSelector.isStructured("#1"));
        assertFalse(UiSelector.isStructured("a b"));
        assertTrue(UiSelector.isStructured("#save"));
        assertTrue(UiSelector.isStructured(".Button"));
        assertTrue(UiSelector.isStructured("[clickable=true]"));
        assertTrue(UiSelector.isStructured("Button:clickable"));
        assertTrue(UiSelector.isStructured("FrameLayout > Button"));
        assertTrue(UiSelector.isStructured("//Button"));
        assertTrue(UiSelector.isStructured("Button["));
    }

    @Test
    public void treeFlattenerDispatchesSelectorsAndKeepsPlainFallback() {
        UiSnapshot snapshot = sample();
        HashSet<Integer> collapsed = new HashSet<>();
        UiTreeFlattener.Result plain = UiTreeFlattener.flatten(snapshot, collapsed, "hidden target");
        assertEquals(1, plain.matchCount);
        assertEquals(2, plain.rows.size());
        assertNull(plain.error);
        assertTrue(plain.rows.get(1).searchMatch);

        UiTreeFlattener.Result selected = UiTreeFlattener.flatten(snapshot, collapsed,
                "Button[clickable=true]");
        assertNull(selected.error);
        assertEquals(2, selected.matchCount);
        assertEquals(4, selected.rows.size());
        assertEquals(0, UiTreeFlattener.flatten(snapshot, collapsed, "#1").matchCount);

        UiTreeFlattener.Result invalid = UiTreeFlattener.flatten(snapshot, collapsed,
                "Button[text=]");
        assertNotNull(invalid.error);
        assertEquals(0, invalid.matchCount);
        assertTrue(invalid.rows.isEmpty());

        UiTreeFlattener.Result xpath = UiTreeFlattener.flatten(snapshot, collapsed,
                "//Button[@text='Save']");
        assertNull(xpath.error);
        assertEquals(1, xpath.matchCount);
        assertTrue(xpath.rows.get(xpath.rows.size() - 1).searchMatch);
    }
}
