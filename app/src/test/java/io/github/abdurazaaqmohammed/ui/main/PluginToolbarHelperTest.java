package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import android.os.Bundle;

import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.plugins.ipc.PluginHost;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.ui.main.PluginToolbarHelper;

public class PluginToolbarHelperTest {

    /** Builds a plugin through the package-private constructor. */
    private static PluginHost.ExternalPlugin plugin(String id) throws Exception {
        Constructor<?> c = PluginHost.ExternalPlugin.class.getDeclaredConstructor(
                String.class, String.class, String.class, CharSequence.class, Bundle.class);
        c.setAccessible(true);
        return (PluginHost.ExternalPlugin) c.newInstance("com.example." + id, "Plugin" + id, id, id, null);
    }

    /** Builds an entry through the package-private constructor. */
    private static ExternalActions.Entry entry(PluginHost.ExternalPlugin p, String id, String title) throws Exception {
        Constructor<?> c = ExternalActions.Entry.class.getDeclaredConstructor(
                PluginHost.ExternalPlugin.class, String.class, String.class);
        c.setAccessible(true);
        return (ExternalActions.Entry) c.newInstance(p, id, title);
    }

    /** Overwrites the final plugin field (Entry built with a live plugin first). */
    private static ExternalActions.Entry withPlugin(ExternalActions.Entry e, PluginHost.ExternalPlugin p) throws Exception {
        Field f = ExternalActions.Entry.class.getDeclaredField("plugin");
        f.setAccessible(true);
        f.set(e, p);
        return e;
    }

    @Test
    public void duplicateIdKeepsFirst() throws Exception {
        PluginHost.ExternalPlugin p1 = plugin("p1");
        PluginHost.ExternalPlugin p2 = plugin("p2");
        List<ExternalActions.Entry> in = Arrays.asList(entry(p1, "a", "A1"), entry(p2, "a", "A2"));
        List<ExternalActions.Entry> out = PluginToolbarHelper.distinctEntries(in);
        assertEquals(1, out.size());
        assertSame(p1, out.get(0).plugin);
    }

    @Test
    public void nullEntryNullIdNullPluginDropped() throws Exception {
        List<ExternalActions.Entry> in = Arrays.asList(
                null,
                entry(plugin("p"), null, "T"),
                withPlugin(entry(plugin("q"), "a", "T"), null));
        assertEquals(0, PluginToolbarHelper.distinctEntries(in).size());
    }

    @Test
    public void emptyAndNullList() {
        assertEquals(0, PluginToolbarHelper.distinctEntries(
                Collections.<ExternalActions.Entry>emptyList()).size());
        assertEquals(0, PluginToolbarHelper.distinctEntries(null).size());
    }

    @Test
    public void mixedKeepsOrder() throws Exception {
        List<ExternalActions.Entry> in = Arrays.asList(
                entry(plugin("p1"), "b", "B"),
                entry(plugin("p2"), "a", "A"),
                entry(plugin("p3"), "b", "B2"));
        List<ExternalActions.Entry> out = PluginToolbarHelper.distinctEntries(in);
        assertEquals(2, out.size());
        assertEquals("b", out.get(0).id);
        assertEquals("a", out.get(1).id);
    }
}
