package io.github.ratul.topactivity.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.MPManager.BuildConfig;
import io.github.ratul.topactivity.ui.ClipboardActivity;
import io.github.abdu.util.misc.CorePortsHolder;

public class DataRepositoryTest {

    private final DataRepository repository = DataRepository.getInstance();
    private final List<DataRepository.StateListener> listeners = new ArrayList<>();

    @Before
    public void resetState() {
        io.github.abdu.util.misc.CorePortsHolder.bindConfig(0, BuildConfig.APPLICATION_ID, false);
        repository.updateStatus(false);
        repository.clearHistory();
    }

    @After
    public void cleanup() {
        for (DataRepository.StateListener listener : listeners) {
            repository.removeListener(listener);
        }
        listeners.clear();
        repository.updateStatus(false);
        repository.clearHistory();
    }

    private void listen(DataRepository.StateListener listener) {
        listeners.add(listener);
        repository.addListener(listener);
    }

    @Test
    public void updateDataIsIgnoredWhileStopped() {
        repository.updateStatus(false);
        AtomicInteger notifications = new AtomicInteger();
        listen(state -> notifications.incrementAndGet());
        ServiceState before = repository.getAppState();

        repository.updateData("com.example.stopped", "com.example.stopped.Main");

        ServiceState after = repository.getAppState();
        assertEquals(0, notifications.get());
        assertEquals(before.getPkg(), after.getPkg());
        assertEquals(before.getCls(), after.getCls());
        assertTrue(after.getHistory().isEmpty());
    }

    @Test
    public void historyStaysCappedAndSnapshotsStayImmutable() {
        repository.updateStatus(true);
        for (int i = 0; i < 60; i++) {
            repository.updateData("com.example.history",
                    "com.example.history.Activity" + i);
        }

        ServiceState state = repository.getAppState();
        assertEquals(50, state.getHistory().size());
        assertEquals("com.example.history.Activity59",
                state.getHistory().get(0).getCls());
        assertEquals("com.example.history.Activity10",
                state.getHistory().get(49).getCls());

        List<HistoryItem> snapshot = state.getHistory();
        try {
            snapshot.add(new HistoryItem("com.example.other", "Other"));
            fail("History snapshot must be immutable");
        } catch (UnsupportedOperationException expected) {
        }
        try {
            snapshot.clear();
            fail("History snapshot must be immutable");
        } catch (UnsupportedOperationException expected) {
        }

        repository.updateData("com.example.history", "com.example.history.Activity60");
        assertEquals(50, state.getHistory().size());
        assertEquals("com.example.history.Activity59",
                state.getHistory().get(0).getCls());
        ServiceState latest = repository.getAppState();
        assertEquals(50, latest.getHistory().size());
        assertEquals("com.example.history.Activity60",
                latest.getHistory().get(0).getCls());
        assertEquals("com.example.history.Activity11",
                latest.getHistory().get(49).getCls());
    }

    @Test
    public void nullAndDuplicateUpdatesAreIgnored() {
        repository.updateStatus(true);
        AtomicInteger notifications = new AtomicInteger();
        listen(state -> notifications.incrementAndGet());

        repository.updateData(null, "com.example.null.Main");
        repository.updateData("com.example.null", null);
        repository.updateData("com.example.dup", "com.example.dup.Main");
        repository.updateData("com.example.dup", "com.example.dup.Main");

        assertEquals(1, notifications.get());
        assertEquals(1, repository.getAppState().getHistory().size());
    }

    @Test
    public void clipboardActivityUpdatesAreFiltered() {
        repository.updateStatus(true);
        AtomicInteger notifications = new AtomicInteger();
        listen(state -> notifications.incrementAndGet());

        repository.updateData(BuildConfig.APPLICATION_ID,
                ClipboardActivity.class.getName());

        assertEquals(0, notifications.get());
        assertTrue(repository.getAppState().getHistory().isEmpty());
    }

    @Test
    public void listenerRuntimeExceptionsAreIsolated() {
        repository.updateStatus(true);
        AtomicInteger failingCalls = new AtomicInteger();
        AtomicInteger healthyCalls = new AtomicInteger();
        listen(state -> {
            failingCalls.incrementAndGet();
            throw new IllegalStateException("listener failure");
        });
        listen(state -> healthyCalls.incrementAndGet());

        repository.updateData("com.example.isolate", "com.example.isolate.Main");

        assertEquals(1, failingCalls.get());
        assertEquals(1, healthyCalls.get());
    }

    @Test
    public void listenersRunOutsideRepositoryLock() {
        repository.updateStatus(true);
        repository.clearHistory();
        AtomicBoolean spawned = new AtomicBoolean(false);
        AtomicBoolean completed = new AtomicBoolean(false);
        CountDownLatch finished = new CountDownLatch(1);
        listen(state -> {
            if (!spawned.compareAndSet(false, true)) return;
            Thread worker = new Thread(() -> {
                repository.updateData("com.example.lock", "com.example.lock.Second");
                finished.countDown();
            });
            worker.start();
            try {
                completed.set(finished.await(2, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        repository.updateData("com.example.lock", "com.example.lock.First");

        assertTrue("Listener notification must not hold the repository lock",
                completed.get());
        assertEquals("com.example.lock.Second",
                repository.getAppState().getCls());
    }

    @Test
    public void concurrentUpdatesDeliverInOrderWithoutOverlap() throws Exception {
        repository.updateStatus(true);
        repository.clearHistory();
        CountDownLatch firstEntered = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondDelivered = new CountDownLatch(1);
        AtomicInteger activeCallbacks = new AtomicInteger();
        AtomicInteger maxActiveCallbacks = new AtomicInteger();
        AtomicInteger callbackCount = new AtomicInteger();
        List<String> delivered = Collections.synchronizedList(new ArrayList<>());
        listen(state -> {
            int active = activeCallbacks.incrementAndGet();
            maxActiveCallbacks.accumulateAndGet(active, Math::max);
            delivered.add(state.getCls());
            int call = callbackCount.incrementAndGet();
            try {
                if (call == 1) {
                    firstEntered.countDown();
                    try {
                        releaseFirst.await(2, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                } else if (call == 2) {
                    secondDelivered.countDown();
                }
            } finally {
                activeCallbacks.decrementAndGet();
            }
        });

        Thread first = new Thread(() ->
                repository.updateData("com.example.order", "com.example.order.First"));
        first.start();
        assertTrue(firstEntered.await(2, TimeUnit.SECONDS));

        Thread second = new Thread(() ->
                repository.updateData("com.example.order", "com.example.order.Second"));
        try {
            second.start();
            second.join(2000);
            assertFalse("Second update must not block on the first listener",
                    second.isAlive());
            assertEquals("Second state must wait for the first delivery to finish",
                    1, callbackCount.get());
            assertEquals("Listener callbacks must never overlap",
                    1, maxActiveCallbacks.get());
        } finally {
            releaseFirst.countDown();
        }

        first.join(3000);
        second.join(3000);
        assertTrue(secondDelivered.await(2, TimeUnit.SECONDS));
        assertEquals(1, maxActiveCallbacks.get());
        assertEquals(Arrays.asList("com.example.order.First", "com.example.order.Second"),
                delivered);
    }
}
