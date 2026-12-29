package io.github.abdurazaaqmohammed.domain.files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MenuOrderRulesTest {

    private final MenuOrderRules rules = MenuOrderRules.defaultInstance;

    private static List<String> validIds() {
        return new ArrayList<>(Arrays.asList("a", "b", "c", "d"));
    }

    // parseSavedOrder: ApkMoreMenuOrder.load(Context), lines 94-105

    @Test
    public void parseSavedOrderNullReturnsEmpty() {
        assertTrue(rules.parseSavedOrder(null, validIds()).isEmpty());
    }

    @Test
    public void parseSavedOrderEmptyStringReturnsEmpty() {
        assertTrue(rules.parseSavedOrder("", validIds()).isEmpty());
    }

    @Test
    public void parseSavedOrderKeepsAllKnownIdsInSavedOrder() {
        assertEquals(Arrays.asList("a", "b", "c"),
                rules.parseSavedOrder("a,b,c", validIds()));
    }

    @Test
    public void parseSavedOrderTrimsAndDropsUnknownIds() {
        assertEquals(Arrays.asList("a", "b"),
                rules.parseSavedOrder("a, x ,b", validIds()));
    }

    @Test
    public void parseSavedOrderDropsDuplicateIds() {
        assertEquals(Arrays.asList("a", "b"),
                rules.parseSavedOrder("a,a,b", validIds()));
    }

    @Test
    public void parseSavedOrderOnlyUnknownReturnsEmpty() {
        assertTrue(rules.parseSavedOrder("z,z", validIds()).isEmpty());
    }

    // appendMissing: ApkMoreMenuOrder.load(Context), lines 107-111

    @Test
    public void appendMissingToEmptyOrderAppendsAll() {
        assertEquals(Arrays.asList("a", "b"),
                rules.appendMissing(new ArrayList<>(), Arrays.asList("a", "b")));
    }

    @Test
    public void appendMissingKeepsExistingOrderThenAppends() {
        assertEquals(Arrays.asList("b", "a", "c"),
                rules.appendMissing(new ArrayList<>(Arrays.asList("b")),
                        validIds().subList(0, 3)));
    }

    @Test
    public void appendMissingInsertsOnlyMissingIdAtEnd() {
        assertEquals(Arrays.asList("c", "a", "b"),
                rules.appendMissing(new ArrayList<>(Arrays.asList("c", "a")),
                        validIds().subList(0, 3)));
    }

    @Test
    public void appendMissingWithEmptyValidIdsKeepsOrder() {
        assertEquals(Arrays.asList("d"),
                rules.appendMissing(new ArrayList<>(Arrays.asList("d")),
                        new ArrayList<String>()));
    }

    @Test
    public void appendMissingWithFullOrderChangesNothing() {
        List<String> order = new ArrayList<>(Arrays.asList("a", "b"));
        rules.appendMissing(order, Arrays.asList("a", "b"));
        assertEquals(Arrays.asList("a", "b"), order);
    }

    // serializeOrder: ApkMoreMenuOrder.save(Context, List), lines 115-121

    @Test
    public void serializeOrderNullReturnsNull() {
        assertNull(rules.serializeOrder(null));
    }

    @Test
    public void serializeOrderEmptyListReturnsEmptyString() {
        assertEquals("", rules.serializeOrder(new ArrayList<>()));
    }

    @Test
    public void serializeOrderSingleIdHasNoSeparator() {
        assertEquals("a", rules.serializeOrder(Arrays.asList("a")));
    }

    @Test
    public void serializeOrderJoinsWithCommas() {
        assertEquals("a,b,c", rules.serializeOrder(Arrays.asList("a", "b", "c")));
    }

    // mergeOrder: ApkMoreMenuOrder.load(Context), lines 94-111

    @Test
    public void mergeOrderNullSavedReturnsFullDefaultOrder() {
        assertEquals(Arrays.asList("a", "b", "c", "d"),
                rules.mergeOrder(null, validIds()));
    }

    @Test
    public void mergeOrderSingleSavedIdMovesItToFront() {
        assertEquals(Arrays.asList("c", "a", "b", "d"),
                rules.mergeOrder("c", validIds()));
    }

    @Test
    public void mergeOrderDropsUnknownSavedIdAndAppendsRest() {
        assertEquals(Arrays.asList("c", "a", "b", "d"),
                rules.mergeOrder("c,a,x", validIds()));
    }

    @Test
    public void mergeOrderHonorsSavedOrderThenAppendsRest() {
        assertEquals(Arrays.asList("b", "a", "c", "d"),
                rules.mergeOrder("b,a", validIds()));
    }

    @Test
    public void mergeOrderEmptyValidIdsReturnsEmpty() {
        assertTrue(rules.mergeOrder("a", new ArrayList<String>()).isEmpty());
    }
}
