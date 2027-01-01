package io.github.abdurazaaqmohammed.privilege.adb;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Owns the ADB connection state. All methods that reach the network block, so
 * call them from a worker thread. {@link #state()} never blocks.
 */
public final class AdbLink {

    public enum State { UNSUPPORTED, NOT_PAIRED, DISCONNECTED, CONNECTING, CONNECTED, PAIRING_REQUIRED }

    public enum Failure { NONE, SERVICE_NOT_FOUND, PAIRING_FAILED, CONNECTION_FAILED }

    /** The two flags that survive a restart. No address, port, or code is stored. */
    public interface Store {
        boolean paired();

        /** False after the user disconnects; stops automatic reconnection. */
        boolean wanted();

        void save(boolean paired, boolean wanted);
    }

    public interface Listener {
        void onStateChanged(State state);
    }

    private final AdbClient client;
    private final Store store;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile State state;
    private volatile Failure failure = Failure.NONE;

    public AdbLink(AdbClient client, Store store, boolean supported) {
        this.client = client;
        this.store = store;
        this.state = !supported ? State.UNSUPPORTED
                : store.paired() ? State.DISCONNECTED : State.NOT_PAIRED;
    }

    public State state() {
        return state;
    }

    public Failure failure() {
        return failure;
    }

    public boolean connected() {
        return state == State.CONNECTED;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public synchronized boolean pair(int port, String code) {
        if (state == State.UNSUPPORTED) return false;
        move(State.CONNECTING, Failure.NONE);
        try {
            client.pair(port, code);
        } catch (IOException e) {
            move(store.paired() ? State.DISCONNECTED : State.NOT_PAIRED, Failure.PAIRING_FAILED);
            return false;
        }
        store.save(true, true);
        return connect();
    }

    /** The Retry action: a user request, so it also re-enables reconnection. */
    public synchronized boolean retry() {
        if (state == State.UNSUPPORTED) return false;
        store.save(store.paired(), true);
        return connect();
    }

    /** Reconnects after a lifecycle or network event, unless the user disconnected. */
    public synchronized boolean reconnectIfWanted() {
        if (state == State.UNSUPPORTED || !store.paired() || !store.wanted()) return false;
        if (connected() && client.isConnected()) return true;
        return connect();
    }

    private boolean connect() {
        if (client.isConnected()) {
            move(State.CONNECTED, Failure.NONE);
            return true;
        }
        move(State.CONNECTING, Failure.NONE);
        try {
            client.disconnect();
            client.connect();
        } catch (AdbClient.PairingRequired e) {
            store.save(false, store.wanted());
            move(State.PAIRING_REQUIRED, Failure.NONE);
            return false;
        } catch (AdbClient.ServiceNotFound e) {
            move(idle(), Failure.SERVICE_NOT_FOUND);
            return false;
        } catch (IOException e) {
            move(idle(), Failure.CONNECTION_FAILED);
            return false;
        }
        store.save(true, true);
        move(State.CONNECTED, Failure.NONE);
        return true;
    }

    private State idle() {
        return store.paired() ? State.DISCONNECTED : State.NOT_PAIRED;
    }

    /**
     * Opens a stream. A dead connection gets one reconnect, but only before the
     * stream exists: a command that already started is never run twice.
     */
    public AdbChannel open(String destination) throws IOException {
        if (!client.isConnected() && !reconnectIfWanted()) {
            checkAlive();
            throw new IOException("ADB is not connected");
        }
        try {
            return client.open(destination);
        } catch (IOException e) {
            // A sleeping or restarted daemon can leave a socket that still looks
            // connected. Replace it now; the command itself is not run again.
            reset();
            throw e;
        }
    }

    /** Drops the connection and connects again. */
    public synchronized boolean reset() {
        if (state == State.UNSUPPORTED || !store.paired() || !store.wanted()) return false;
        client.disconnect();
        return connect();
    }

    /** Call when a stream ends without a result. */
    public synchronized void checkAlive() {
        if (state == State.CONNECTED && !client.isConnected()) {
            move(idle(), Failure.CONNECTION_FAILED);
        }
    }

    public synchronized void disconnect() {
        if (state == State.UNSUPPORTED) return;
        store.save(store.paired(), false);
        client.disconnect();
        move(idle(), Failure.NONE);
    }

    public synchronized void forget() {
        if (state == State.UNSUPPORTED) return;
        client.disconnect();
        client.forgetIdentity();
        store.save(false, false);
        move(State.NOT_PAIRED, Failure.NONE);
    }

    private void move(State next, Failure why) {
        failure = why;
        if (state == next) return;
        state = next;
        for (Listener listener : listeners) listener.onStateChanged(next);
    }
}
