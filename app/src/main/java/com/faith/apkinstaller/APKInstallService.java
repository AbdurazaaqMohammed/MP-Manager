package com.faith.apkinstaller;


import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.IBinder;

import io.github.abdurazaaqmohammed.feature.apk.ApkInstallDialogHelper;

public class APKInstallService extends Service {

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        int status = intent != null && intent.hasExtra(PackageInstaller.EXTRA_STATUS)
                ? intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                : PackageInstaller.STATUS_FAILURE;
        int sessionId = intent != null
                ? intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
                : -1;
        String statusMessage = intent != null
                ? intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                : null;

        switch (status) {
            case PackageInstaller.STATUS_PENDING_USER_ACTION:
                Intent confirmationIntent = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                if (confirmationIntent != null) {
                    confirmationIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(confirmationIntent);
                }
                break;

            case PackageInstaller.STATUS_SUCCESS:
                sendResult(true, status, statusMessage, sessionId);
                break;

            default:
                sendResult(false, status, statusMessage, sessionId);
                break;
        }

        stopSelf();
        return START_NOT_STICKY;
    }

    private void sendResult(boolean success, int status, String statusMessage, int sessionId) {
        Intent result = new Intent(ApkInstallDialogHelper.ACTION_INSTALL_RESULT);
        result.setPackage(getPackageName());
        result.putExtra(ApkInstallDialogHelper.EXTRA_INSTALL_SUCCESS, success);
        result.putExtra(ApkInstallDialogHelper.EXTRA_INSTALL_STATUS, status);
        result.putExtra(ApkInstallDialogHelper.EXTRA_INSTALL_SESSION_ID, sessionId);
        if (statusMessage != null) {
            result.putExtra(ApkInstallDialogHelper.EXTRA_INSTALL_MESSAGE, statusMessage);
        }
        sendBroadcast(result);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
