package io.github.ratul.topactivity.analysis;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class UiMeasurementsTest {

    private static UiSnapshot snapshot(UiNode root, int width, int height, float density) {
        return new UiSnapshot(root, 1L, 2L, 3L, "com.example", "Main",
                width, height, density, 1, false, 0);
    }

    private static UiNode.Builder node(int left, int top, int right, int bottom,
                                       String className) {
        return new UiNode.Builder(new UiBounds(left, top, right, bottom), className,
                "com.example");
    }

    @Test
    public void screenMarginsParentGapsAndSiblingGapsUsePixelsAndDp() {
        UiNode first = node(20, 40, 80, 100, "android.widget.Button").build();
        UiNode second = node(100, 120, 160, 180, "android.widget.Button").build();
        UiNode root = node(0, 0, 200, 400, "android.widget.LinearLayout")
                .child(first)
                .child(second)
                .build();
        snapshot(root, 200, 400, 2.0f);

        UiMeasurements.Edges screen = UiMeasurements.marginsToScreen(first, 200, 400);
        assertEquals(20, screen.left);
        assertEquals(40, screen.top);
        assertEquals(120, screen.right);
        assertEquals(300, screen.bottom);

        UiMeasurements.Edges parent = UiMeasurements.gapsToParent(second);
        assertNotNull(parent);
        assertEquals(100, parent.left);
        assertEquals(120, parent.top);
        assertEquals(40, parent.right);
        assertEquals(220, parent.bottom);
        assertNull(UiMeasurements.gapsToParent(root));

        UiMeasurements.Gap gap = UiMeasurements.gapToNextSibling(first);
        assertNotNull(gap);
        assertEquals(20, gap.horizontalPx);
        assertEquals(20, gap.verticalPx);
        UiMeasurements.Gap previous = UiMeasurements.gapToPreviousSibling(second);
        assertNotNull(previous);
        assertEquals(20, previous.horizontalPx);
        assertEquals(20, previous.verticalPx);
        assertNull(UiMeasurements.gapToNextSibling(second));
        assertNull(UiMeasurements.gapToPreviousSibling(first));

        UiMeasurements.Gap overlap = UiMeasurements.gapBetween(
                new UiBounds(0, 0, 50, 50), new UiBounds(20, 20, 70, 70));
        assertEquals(0, overlap.horizontalPx);
        assertEquals(0, overlap.verticalPx);
        UiMeasurements.Edges overflow = UiMeasurements.marginsToContainer(
                new UiBounds(100, 120, 220, 180), new UiBounds(0, 100, 200, 200));
        assertEquals(-20, overflow.right);
        assertEquals(20, overflow.bottom);

        assertEquals(10, UiMeasurements.pxToDp(20, 2.0f));
        assertEquals(11, UiMeasurements.pxToDp(21, 2.0f));
        assertEquals(21, UiMeasurements.pxToDp(21, 0f));
        assertEquals(-5, UiMeasurements.pxToDp(-10, 2.0f));
    }

    @Test
    public void engineReportsImageEditableAndVisibleDuplicateIdFindings() {
        UiNode unlabeledImage = node(10, 10, 60, 60, "android.widget.ImageView").build();
        UiNode labeledImage = node(70, 10, 120, 60, "android.widget.ImageView")
                .contentDescription("Profile photo")
                .build();
        UiNode imageWithTextChild = node(130, 10, 180, 60, "android.widget.ImageView")
                .child(node(135, 15, 175, 55, "android.widget.TextView").text("Logo").build())
                .build();
        UiNode imageButton = node(10, 70, 70, 130, "android.widget.ImageButton")
                .clickable(true)
                .build();
        UiNode emptyEditable = node(10, 140, 190, 190, "android.widget.EditText")
                .editable(true)
                .build();
        UiNode hintEditable = node(10, 200, 190, 250, "android.widget.EditText")
                .editable(true)
                .hintText("Email")
                .build();
        UiNode textEditable = node(10, 260, 190, 310, "android.widget.EditText")
                .editable(true)
                .text("filled")
                .build();
        UiNode duplicateFirst = node(10, 320, 90, 370, "android.widget.TextView")
                .resourceId("com.example:id/duplicate")
                .text("First")
                .build();
        UiNode duplicateSecond = node(100, 320, 190, 370, "android.widget.TextView")
                .resourceId("com.example:id/duplicate")
                .text("Second")
                .build();
        UiNode duplicateHidden = node(0, 0, 50, 50, "android.widget.TextView")
                .resourceId("com.example:id/duplicate")
                .visibleToUser(false)
                .build();
        UiNode once = node(10, 330, 50, 370, "android.widget.TextView")
                .resourceId("com.example:id/unique")
                .build();
        UiNode root = node(0, 0, 200, 400, "android.widget.FrameLayout")
                .child(unlabeledImage)
                .child(labeledImage)
                .child(imageWithTextChild)
                .child(imageButton)
                .child(emptyEditable)
                .child(hintEditable)
                .child(textEditable)
                .child(duplicateFirst)
                .child(duplicateSecond)
                .child(duplicateHidden)
                .child(once)
                .build();
        UiSnapshot snapshot = snapshot(root, 200, 400, 2.0f);
        UiAnalysis analysis = UiAnalysisEngine.analyze(snapshot);

        assertEquals(1, countType(analysis.findings, UiFinding.Type.IMAGE_WITHOUT_LABEL,
                unlabeledImage.index));
        assertEquals(0, countType(analysis.findings, UiFinding.Type.IMAGE_WITHOUT_LABEL,
                labeledImage.index));
        assertEquals(0, countType(analysis.findings, UiFinding.Type.IMAGE_WITHOUT_LABEL,
                imageWithTextChild.index));
        assertEquals(1, countType(analysis.findings, UiFinding.Type.IMAGE_WITHOUT_LABEL,
                imageButton.index));
        assertEquals(1, countType(analysis.findings, UiFinding.Type.UNLABELED_CLICKABLE,
                imageButton.index));

        assertEquals(1, countType(analysis.findings, UiFinding.Type.EMPTY_EDITABLE,
                emptyEditable.index));
        assertEquals(0, countType(analysis.findings, UiFinding.Type.EMPTY_EDITABLE,
                hintEditable.index));
        assertEquals(0, countType(analysis.findings, UiFinding.Type.EMPTY_EDITABLE,
                textEditable.index));

        int duplicateOccurrences = 0;
        UiFinding duplicate = null;
        for (UiFinding finding : analysis.findings) {
            if (finding.type == UiFinding.Type.DUPLICATE_ID) {
                duplicateOccurrences++;
                duplicate = finding;
            }
        }
        assertEquals(1, duplicateOccurrences);
        assertNotNull(duplicate);
        assertEquals(duplicateFirst.index, duplicate.nodeIndex);
        assertEquals(2, duplicate.value1);
        assertEquals(UiFinding.Severity.WARNING, duplicate.severity);
        assertFalse(analysis.findings.stream().anyMatch(
                f -> f.type == UiFinding.Type.DUPLICATE_ID
                        && f.nodeIndex == duplicateHidden.index));
    }

    private static int countType(List<UiFinding> findings, UiFinding.Type type, int nodeIndex) {
        int count = 0;
        for (UiFinding finding : findings) {
            if (finding.type == type && finding.nodeIndex == nodeIndex) count++;
        }
        return count;
    }

    @Test
    public void eventLogKeepsBoundedNewestFirstPlainAndSanitized() {
        UiEventLog log = new UiEventLog(3);
        log.addAnnouncement(100L, "com.a", "com.a.Main", "First");
        log.addAnnouncement(200L, "com.a", "com.a.Main", "   ");
        log.addAnnouncement(300L, "com.b", "com.b.Screen", "Second\nline");
        log.addAnnouncement(400L, "com.c", "com.c.Outer$Inner", null);
        log.addAnnouncement(500L, "com.d", null, new StringBuilder("Fourth"));
        assertEquals(3, log.size());

        List<UiEventLog.Entry> entries = log.snapshot();
        assertEquals(3, entries.size());
        assertEquals(500L, entries.get(0).timestampMillis);
        assertEquals("com.d", entries.get(0).packageName);
        assertEquals("", entries.get(0).className);
        assertEquals("Fourth", entries.get(0).text);
        assertEquals(300L, entries.get(1).timestampMillis);
        assertEquals("Second\nline", entries.get(1).text);
        assertEquals(100L, entries.get(2).timestampMillis);

        String plain = log.formatPlain();
        assertTrue(plain.contains("500 | com.d |  | Fourth"));
        assertTrue(plain.contains("300 | com.b | Screen | Second line"));
        assertEquals(3, plain.split("\n").length);

        boolean immutableRejected = false;
        try {
            entries.clear();
        } catch (UnsupportedOperationException expected) {
            immutableRejected = true;
        }
        assertTrue(immutableRejected);
        assertEquals(3, log.size());
        log.clear();
        assertEquals(0, log.size());
        assertTrue(log.formatPlain().isEmpty());
    }

    @Test
    public void eventLogTruncatesVeryLongAnnouncements() {
        UiEventLog log = new UiEventLog(1);
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 600; i++) longText.append('a');
        log.addAnnouncement(1L, "pkg", "Class", longText);
        assertEquals(500, log.snapshot().get(0).text.length());
        log.addAnnouncement(2L, "pkg", "Class", "ok");
        assertEquals("ok", log.snapshot().get(0).text);
        assertNull(null);
    }
}
