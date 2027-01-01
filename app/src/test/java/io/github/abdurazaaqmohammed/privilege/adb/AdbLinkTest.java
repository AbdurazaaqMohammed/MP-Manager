package io.github.abdurazaaqmohammed.privilege.adb;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class AdbLinkTest {

    private static final class FakeStore implements AdbLink.Store {
        boolean paired;
        boolean wanted;

        @Override
        public boolean paired() {
            return paired;
        }

        @Override
        public boolean wanted() {
            return wanted;
        }

        @Override
        public void save(boolean p, boolean w) {
            paired = p;
            wanted = w;
        }
    }

    private static final class FakeClient implements AdbClient {
        boolean connected;
        boolean forgotten;
        IOException pairError;
        IOException connectError;
        int connects;
        int opens;

        @Override
        public void pair(int port, String code) throws IOException {
            if (pairError != null) throw pairError;
        }

        @Override
        public void connect() throws IOException {
            connects++;
            if (connectError != null) throw connectError;
            connected = true;
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public AdbChannel open(String destination) throws IOException {
            opens++;
            throw new IOException("stream refused");
        }

        @Override
        public void disconnect() {
            connected = false;
        }

        @Override
        public void forgetIdentity() {
            forgotten = true;
        }
    }

    private final FakeClient client = new FakeClient();
    private final FakeStore store = new FakeStore();

    private AdbLink link() {
        return new AdbLink(client, store, true);
    }

    @Test
    public void startStateFollowsSupportAndPairing() {
        assertEquals(AdbLink.State.NOT_PAIRED, link().state());
        assertEquals(AdbLink.State.UNSUPPORTED, new AdbLink(client, store, false).state());
        store.paired = true;
        assertEquals(AdbLink.State.DISCONNECTED, link().state());
    }

    @Test
    public void unsupportedDeviceNeverReachesTheClient() {
        AdbLink link = new AdbLink(client, store, false);
        assertFalse(link.pair(0, "123456"));
        assertFalse(link.retry());
        assertEquals(0, client.connects);
    }

    @Test
    public void pairingConnectsAndReportsEachState() {
        AdbLink link = link();
        List<AdbLink.State> seen = new ArrayList<>();
        link.addListener(seen::add);
        assertTrue(link.pair(0, "123456"));
        assertArrayEquals(new Object[]{AdbLink.State.CONNECTING, AdbLink.State.CONNECTED},
                seen.toArray());
        assertTrue(store.paired);
        assertTrue(store.wanted);
    }

    @Test
    public void wrongCodeStaysUnpaired() {
        client.pairError = new IOException("bad code");
        AdbLink link = link();
        assertFalse(link.pair(0, "000000"));
        assertEquals(AdbLink.State.NOT_PAIRED, link.state());
        assertEquals(AdbLink.Failure.PAIRING_FAILED, link.failure());
        assertFalse(store.paired);
    }

    @Test
    public void revokedKeyAsksForANewPairing() {
        store.paired = true;
        store.wanted = true;
        client.connectError = new AdbClient.PairingRequired(null);
        AdbLink link = link();
        assertFalse(link.retry());
        assertEquals(AdbLink.State.PAIRING_REQUIRED, link.state());
        assertFalse(store.paired);
    }

    @Test
    public void missingServiceIsReportedAndRetryRecovers() {
        store.paired = true;
        client.connectError = new AdbClient.ServiceNotFound(null);
        AdbLink link = link();
        assertFalse(link.retry());
        assertEquals(AdbLink.Failure.SERVICE_NOT_FOUND, link.failure());
        client.connectError = null;
        assertTrue(link.retry());
        assertEquals(AdbLink.Failure.NONE, link.failure());
    }

    @Test
    public void userDisconnectStopsAutomaticReconnection() {
        AdbLink link = link();
        link.pair(0, "123456");
        link.disconnect();
        assertEquals(AdbLink.State.DISCONNECTED, link.state());
        assertFalse(link.reconnectIfWanted());
        assertEquals(1, client.connects);
        assertTrue(link.retry());
    }

    @Test
    public void droppedConnectionIsNoticedAndRestored() {
        AdbLink link = link();
        link.pair(0, "123456");
        client.connected = false;
        link.checkAlive();
        assertEquals(AdbLink.State.DISCONNECTED, link.state());
        assertTrue(link.reconnectIfWanted());
        assertEquals(AdbLink.State.CONNECTED, link.state());
    }

    @Test
    public void failedStreamIsNotRetried() {
        AdbLink link = link();
        link.pair(0, "123456");
        assertThrows(IOException.class, () -> link.open("shell:x"));
        assertEquals(1, client.opens);
    }

    @Test
    public void failedStreamReplacesAStaleConnection() {
        AdbLink link = link();
        link.pair(0, "123456");
        assertThrows(IOException.class, () -> link.open("shell:x"));
        assertEquals(2, client.connects);
        assertEquals(AdbLink.State.CONNECTED, link.state());
    }

    @Test
    public void forgetDeletesTheKey() {
        AdbLink link = link();
        link.pair(0, "123456");
        link.forget();
        assertTrue(client.forgotten);
        assertFalse(store.paired);
        assertEquals(AdbLink.State.NOT_PAIRED, link.state());
    }
}
