package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.RectF;

import com.google.android.material.color.MaterialColors;

import org.junit.Test;

import java.util.Arrays;
import java.util.Map;

import io.github.abdurazaaqmohammed.re.api.CfgGraph;
import io.github.abdurazaaqmohammed.re.api.DisasmInsn;

import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.INSTRUMENTATION;
import static io.github.abdurazaaqmohammed.ui.viewer.elf.NativeReTestSupport.field;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import io.github.abdurazaaqmohammed.ui.viewer.elf.CfgView;

public class CfgViewRedrawInstrumentedTest {
    @Test public void redrawSelectionAndClearNeverLeakNodePaint() {
        INSTRUMENTATION.runOnMainSync(() -> {
            CfgView view = new CfgView(new androidx.appcompat.view.ContextThemeWrapper(
                    INSTRUMENTATION.getTargetContext(), io.github.abdurazaaqmohammed.MPManager.R.style.Theme_MyApp_Light));
            float density = view.getResources().getDisplayMetrics().density;
            view.layout(0, 0, (int) (500 * density), (int) (400 * density));
            CfgGraph graph = CfgGraph.fromInstructions(0x1000, Arrays.asList(
                    new DisasmInsn(0x1000, 4, "b #0x1004"), new DisasmInsn(0x1004, 4, "ret")));
            assertEquals(2, graph.nodes.size());
            view.setGraph(graph);
            int base = MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurface,
                    MaterialColors.getColor(view, android.R.attr.colorBackground, 0xff121212));
            Bitmap drawn = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
            Bitmap baseline = null;
            Bitmap selectedFrame = null;
            try {
                Canvas canvas = new Canvas(drawn);
                view.draw(canvas);
                for (CfgGraph.Node node : graph.nodes) assertEquals(base, fill(drawn, view, node));
                baseline = drawn.copy(Bitmap.Config.ARGB_8888, false);
                view.draw(canvas);
                assertTrue("Idle redraw changed pixels", baseline.sameAs(drawn));

                view.selectNode(graph.nodes.get(0));
                view.draw(canvas);
                assertNotEquals(base, fill(drawn, view, graph.nodes.get(0)));
                assertEquals("Selection leaked to the next node", base,
                        fill(drawn, view, graph.nodes.get(1)));
                selectedFrame = drawn.copy(Bitmap.Config.ARGB_8888, false);
                view.draw(canvas);
                assertTrue("Selection tint accumulated on redraw", selectedFrame.sameAs(drawn));

                view.selectNode(graph.nodes.get(1));
                view.draw(canvas);
                assertEquals(base, fill(drawn, view, graph.nodes.get(0)));
                assertNotEquals(base, fill(drawn, view, graph.nodes.get(1)));
                view.selectNode(null);
                view.draw(canvas);
                assertNull(view.selectedNode());
                assertTrue("Clearing selection did not restore the initial frame", baseline.sameAs(drawn));
                view.setGraph(graph);
                view.draw(canvas);
                assertTrue("Resetting the graph changed its unselected colors", baseline.sameAs(drawn));
            } finally {
                drawn.recycle();
                if (baseline != null) baseline.recycle();
                if (selectedFrame != null) selectedFrame.recycle();
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static int fill(Bitmap image, CfgView view, CfgGraph.Node node) {
        Map<CfgGraph.Node, RectF> boxes = (Map<CfgGraph.Node, RectF>) field(view, "boxes");
        RectF box = boxes.get(node);
        assertNotNull(box);
        float scale = (Float) field(view, "scale");
        float density = view.getResources().getDisplayMetrics().density;
        int x = Math.round((Float) field(view, "offsetX") + (box.left + box.width() * 0.6f) * scale);
        int y = Math.round((Float) field(view, "offsetY") + (box.top + box.height() * 0.6f) * scale);
        return image.getPixel(x, y);
    }
}
