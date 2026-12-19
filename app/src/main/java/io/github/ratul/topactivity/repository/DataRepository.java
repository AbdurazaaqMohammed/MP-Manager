/*
 *   Copyright (C) 2022 Ratul Hasan
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU General Public License as published by
 *   the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU General Public License for more details.
 *
 *   You should have received a copy of the GNU General Public License
 *   along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.ratul.topactivity.repository;

import io.github.abdurazaaqmohammed.MPManager.BuildConfig;
import io.github.ratul.topactivity.ui.ClipboardActivity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class DataRepository {

    public interface StateListener {
        void onStateChanged(ServiceState state);
    }

    private static final int HISTORY_LIMIT = 50;

    private static final DataRepository INSTANCE = new DataRepository();

    public static DataRepository getInstance() {
        return INSTANCE;
    }

    private final ArrayDeque<HistoryItem> historyDeque = new ArrayDeque<>(HISTORY_LIMIT);
    private volatile ServiceState appState = new ServiceState();
    private final List<StateListener> listeners = new CopyOnWriteArrayList<>();
    private final ArrayDeque<ServiceState> pendingNotifications = new ArrayDeque<>();
    private boolean deliveringNotifications;

    private DataRepository() {
    }

    public ServiceState getAppState() {
        return appState;
    }

    public void addListener(StateListener listener) {
        if (listener == null) return;
        listeners.add(listener);
    }

    public void removeListener(StateListener listener) {
        if (listener == null) return;
        listeners.remove(listener);
    }

    private void notifyListeners(ServiceState state) {
        for (StateListener listener : listeners) {
            try {
                listener.onStateChanged(state);
            } catch (RuntimeException | Error ignored) {
            }
        }
    }

    /**
     * Adds a state snapshot to the ordered delivery queue. The caller holds
     * the repository lock so queue order matches state mutation order.
     * Returns true when the caller must drain the queue.
     */
    private boolean enqueueNotificationLocked(ServiceState snapshot) {
        pendingNotifications.addLast(snapshot);
        if (deliveringNotifications) return false;
        deliveringNotifications = true;
        return true;
    }

    /**
     * Delivers queued snapshots in order on one thread at a time, outside
     * the repository lock. Concurrent updates return without blocking, and
     * the active drainer delivers their snapshots after the current one.
     */
    private void deliverPendingNotifications() {
        while (true) {
            ServiceState next;
            synchronized (this) {
                next = pendingNotifications.pollFirst();
                if (next == null) {
                    deliveringNotifications = false;
                    return;
                }
            }
            notifyListeners(next);
        }
    }

    public void updateStatus(boolean isRunning) {
        ServiceState snapshot;
        boolean deliver;
        synchronized (this) {
            snapshot = new ServiceState(
                    isRunning,
                    appState.getPkg(),
                    appState.getCls(),
                    appState.getHistory()
            );
            appState = snapshot;
            deliver = enqueueNotificationLocked(snapshot);
        }
        if (deliver) deliverPendingNotifications();
    }

    public void updateData(String newPkg, String newCls) {
        if (newPkg == null || newCls == null) return;
        // Prevent adding copy activity
        if (newPkg.equals(BuildConfig.APPLICATION_ID)
                && newCls.equals(ClipboardActivity.class.getName())) {
            return;
        }

        ServiceState snapshot;
        boolean deliver;
        synchronized (this) {
            if (!appState.isRunning()) return;

            // Prevent rapid duplicate emissions
            if (newPkg.equals(appState.getPkg()) && newCls.equals(appState.getCls())) {
                return;
            }

            HistoryItem newItem = new HistoryItem(newPkg, newCls);
            historyDeque.addFirst(newItem);
            if (historyDeque.size() > HISTORY_LIMIT) {
                historyDeque.removeLast();
            }

            List<HistoryItem> history = new ArrayList<>(historyDeque);
            snapshot = new ServiceState(true, newPkg, newCls, history);
            appState = snapshot;
            deliver = enqueueNotificationLocked(snapshot);
        }
        if (deliver) deliverPendingNotifications();
    }

    public void clearHistory() {
        ServiceState snapshot;
        boolean deliver;
        synchronized (this) {
            historyDeque.clear();
            snapshot = new ServiceState(
                    appState.isRunning(),
                    appState.getPkg(),
                    appState.getCls(),
                    new ArrayList<>()
            );
            appState = snapshot;
            deliver = enqueueNotificationLocked(snapshot);
        }
        if (deliver) deliverPendingNotifications();
    }
}
