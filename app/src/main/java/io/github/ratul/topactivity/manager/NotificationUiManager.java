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
package io.github.ratul.topactivity.manager;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.receivers.NotificationActionReceiver;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.repository.ServiceState;

public class NotificationUiManager {

    public static final int NOTIFICATION_ID = 62345;
    public static final int PACKAGE_COPY_ACTION_ID = 3429872;
    public static final int CLASS_COPY_ACTION_ID = 3429873;
    public static final int STOP_ACTION_ID = 908435;
    public static final String CHANNEL_ID = "activity_info";

    private final Context context;
    private final NotificationManagerCompat notificationManager;

    private final String packageLabel;
    private final String classLabel;
    private final String stopLabel;
    private final String packageCopied;
    private final String classCopied;

    private final DataRepository.StateListener stateListener = this::onStateChanged;
    private final Object stateLock = new Object();
    private boolean listenerRegistered;

    public NotificationUiManager(Context context) {
        Context appContext = context.getApplicationContext();
        this.context = appContext != null ? appContext : context;
        this.notificationManager = NotificationManagerCompat.from(this.context);
        this.packageLabel = this.context.getString(R.string.package_label);
        this.classLabel = this.context.getString(R.string.class_label);
        this.stopLabel = this.context.getString(R.string.stop);
        this.packageCopied = this.context.getString(R.string.package_copied);
        this.classCopied = this.context.getString(R.string.class_copied);
    }

    public void show() {
        synchronized (stateLock) {
            if (!notificationManager.areNotificationsEnabled()) return;

            if (!listenerRegistered) {
                listenerRegistered = true;
                DataRepository.getInstance().addListener(stateListener);
            }

            ServiceState serviceState = DataRepository.getInstance().getAppState();
            updateNotification(serviceState.getPkg(), serviceState.getCls());
        }
    }

    private void onStateChanged(ServiceState state) {
        if (state == null || !state.isRunning()) {
            hide();
            return;
        }
        if (state.getPkg().isEmpty() || state.getCls().isEmpty()) return;
        synchronized (stateLock) {
            if (!listenerRegistered) return;
            updateNotification(state.getPkg(), state.getCls());
        }
    }

    private void hide() {
        synchronized (stateLock) {
            unregisterListenerLocked();
            notificationManager.cancel(NOTIFICATION_ID);
        }
    }

    private void unregisterListenerLocked() {
        if (!listenerRegistered) return;
        listenerRegistered = false;
        DataRepository.getInstance().removeListener(stateListener);
    }

    @SuppressLint("MissingPermission")
    private void updateNotification(String pkg, String cls) {
        NotificationCompat.Action copyPkg = new NotificationCompat.Action(
                R.drawable.ic_package, packageLabel,
                actionCopyPendingIntent(PACKAGE_COPY_ACTION_ID, pkg, packageCopied)
        );
        NotificationCompat.Action copyClass = new NotificationCompat.Action(
                R.drawable.ic_class, classLabel,
                actionCopyPendingIntent(CLASS_COPY_ACTION_ID, cls, classCopied)
        );
        NotificationCompat.Action stop = new NotificationCompat.Action(
                R.drawable.close_24px, stopLabel, actionStopPendingIntent()
        );

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(pkg)
                .setSmallIcon(R.drawable.ic_logo)
                .setContentText(cls)
                .setAutoCancel(false)
                .setOngoing(true)
                .addAction(copyPkg)
                .addAction(copyClass)
                .addAction(stop)
                .build();

        notificationManager.notify(NOTIFICATION_ID, notification);
    }

    private PendingIntent actionCopyPendingIntent(int requestCode, String text, String message) {
        Intent intent = new Intent(context, NotificationActionReceiver.class);
        intent.putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ACTION, NotificationActionReceiver.ACTION_COPY);
        intent.putExtra(Intent.EXTRA_TEXT, text);
        intent.putExtra(Intent.EXTRA_ASSIST_CONTEXT, message);
        return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private PendingIntent actionStopPendingIntent() {
        Intent intent = new Intent(context, NotificationActionReceiver.class);
        intent.putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ACTION, NotificationActionReceiver.ACTION_STOP);
        return PendingIntent.getBroadcast(
                context, STOP_ACTION_ID, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
