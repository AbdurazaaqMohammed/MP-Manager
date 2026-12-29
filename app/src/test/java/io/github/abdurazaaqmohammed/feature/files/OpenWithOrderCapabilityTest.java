package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.files.OpenWithOrder;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Capability declaration contract for the open-with registry. */
public class OpenWithOrderCapabilityTest {

    @Test
    public void everyDeclaredIdResolves() {
        for (OpenWithOrder.Option option : OpenWithOrder.allOptions()) {
            assertTrue(OpenWithOrder.optionById(option.id) != null);
        }
    }

    @Test
    public void officePreviewDeclaresOfficeExtensions() {
        OpenWithOrder.Option office = OpenWithOrder.optionById(OpenWithOrder.BUILTIN_OFFICE);
        assertTrue(office != null);
        assertTrue(office.supports("xlsx"));
        assertTrue(office.supports("pptx"));
        assertFalse(office.supports("zip"));
        assertFalse(office.supports("class"));
    }

    @Test
    public void classViewerIsRestricted() {
        OpenWithOrder.Option clazz = OpenWithOrder.optionById(OpenWithOrder.BUILTIN_CLASS);
        assertTrue(clazz != null);
        assertTrue(clazz.supports("class"));
        assertFalse(clazz.supports("xlsx"));
    }

    @Test
    public void universalToolsSupportEverything() {
        OpenWithOrder.Option hex = OpenWithOrder.optionById(OpenWithOrder.BUILTIN_HEX);
        assertTrue(hex != null);
        assertTrue(hex.supports("xlsx"));
        assertTrue(hex.supports("bin"));
        assertTrue(hex.supports(null));
    }
}
