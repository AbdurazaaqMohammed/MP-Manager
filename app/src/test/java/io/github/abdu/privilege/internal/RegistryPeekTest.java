package io.github.abdu.privilege.internal;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.github.abdu.privilege.api.ShellSession;
import io.github.abdu.privilege.spi.Capability;
import io.github.abdu.privilege.spi.PrivilegeBackend;
import io.github.abdu.privilege.spi.ShellCap;
import io.github.abdu.privilege.internal.Registry;

/**
 * JVM coverage of peek-only shell resolution: {@code forCapabilityPeeked}
 * must pick the highest-priority backend whose cached peeks are
 * definitively true, skip unknown/false backends, and never touch the
 * blocking availability/authorization probes (no su exec, no binder init)
 * that {@code PrivilegeManager.shell()} must avoid on the caller's thread.
 */
public class RegistryPeekTest {

    @Before
    @After
    public void resetRegistry() {
        Registry.clearForTest();
    }

    @Test
    public void peekedResolutionPicksHighestPriorityDefinitiveBackend() {
        FakeBackend root = new FakeBackend("root", 30, Boolean.TRUE, Boolean.TRUE);
        FakeBackend dhizuku = new FakeBackend("dhizuku", 20, Boolean.TRUE, Boolean.TRUE);
        FakeBackend shizuku = new FakeBackend("shizuku", 10, Boolean.TRUE, Boolean.TRUE);
        Registry.register(shizuku);
        Registry.register(dhizuku);
        Registry.register(root);

        PrivilegeBackend chosen = Registry.forCapabilityPeeked(null, ShellCap.class);

        assertSame(root, chosen);
        assertFalse("peeked resolution must not call blocking isAvailable", root.blockingCalled);
        assertFalse("peeked resolution must not call blocking isAuthorized", dhizuku.blockingCalled);
    }

    @Test
    public void peekedResolutionFallsThroughUnknownAndFalseBackends() {
        // Root is enabled-but-unknown (transient probe failure): skipped,
        // not treated as definitively unavailable, and the next priority wins.
        FakeBackend root = new FakeBackend("root", 30, Boolean.TRUE, null);
        FakeBackend dhizuku = new FakeBackend("dhizuku", 20, Boolean.FALSE, Boolean.FALSE);
        FakeBackend shizuku = new FakeBackend("shizuku", 10, Boolean.TRUE, Boolean.TRUE);
        Registry.register(root);
        Registry.register(dhizuku);
        Registry.register(shizuku);

        PrivilegeBackend chosen = Registry.forCapabilityPeeked(null, ShellCap.class);

        assertSame(shizuku, chosen);
        assertFalse(root.blockingCalled);
        assertFalse(dhizuku.blockingCalled);
        assertFalse(shizuku.blockingCalled);
    }

    @Test
    public void peekedResolutionReturnsNullWhenNothingDefinitive() {
        Registry.register(new FakeBackend("root", 30, null, null));
        Registry.register(new FakeBackend("dhizuku", 20, Boolean.FALSE, Boolean.FALSE));

        assertNull(Registry.forCapabilityPeeked(null, ShellCap.class));
    }

    @Test
    public void peekedResolutionSkipsUnknownAvailabilityEvenWhenAuthorized() {
        FakeBackend dhizuku = new FakeBackend("dhizuku", 20, null, Boolean.TRUE);
        FakeBackend shizuku = new FakeBackend("shizuku", 10, Boolean.TRUE, Boolean.TRUE);
        Registry.register(dhizuku);
        Registry.register(shizuku);

        assertSame(shizuku, Registry.forCapabilityPeeked(null, ShellCap.class));
    }

    /** Fake backend whose blocking probes record any call — peeked resolution must never make one. */
    private static final class FakeBackend implements PrivilegeBackend, ShellCap {
        private final String id;
        private final int priority;
        private final Boolean peekAvailable;
        private final Boolean peekAuthorized;
        boolean blockingCalled;

        FakeBackend(String id, int priority, Boolean peekAvailable, Boolean peekAuthorized) {
            this.id = id;
            this.priority = priority;
            this.peekAvailable = peekAvailable;
            this.peekAuthorized = peekAuthorized;
        }

        @Override public String id() { return id; }

        @Override public String label() { return id; }

        @Override public int priorityFor(Class<? extends Capability> capability) { return priority; }

        @Override public boolean isAvailable(Context context) {
            blockingCalled = true;
            return false;
        }

        @Override public boolean isAuthorized(Context context) {
            blockingCalled = true;
            return false;
        }

        @Override public Boolean peekAvailable(Context context) { return peekAvailable; }

        @Override public Boolean peekAuthorized(Context context) { return peekAuthorized; }

        @Override public ShellSession openShell() { return StubShell.INSTANCE; }
    }

    private enum StubShell implements ShellSession {
        INSTANCE;

        @Override public Result exec(String command, long timeoutSeconds) {
            return new Result(false, "", "stub", -1);
        }

        @Override public Result exec(String command) { return exec(command, 30); }

        @Override public boolean isGranted() { return false; }

        @Override public boolean isAvailable() { return false; }

        @Override public boolean isInstalled(Context context) { return false; }

        @Override public void warmUp(Context context) { }

        @Override public void requestPermission() { }

        @Override public void openShizukuApp(Context context) { }

        @Override public void onBinderReceived(Runnable callback) { }
    }
}
