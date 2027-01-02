package io.github.abdu.ui.network.http;

import android.content.Context;
import android.content.Intent;

import androidx.core.content.ContextCompat;

import io.github.abdu.domain.network.http.HttpFileServerRuntimePort;
import io.github.abdu.domain.network.http.HttpServerConfig;
import io.github.abdu.domain.network.http.HttpServerStatus;

/** Runs the HTTP file server service behind the domain runtime port. */
public final class HttpFileServerRuntimePortAdapter implements HttpFileServerRuntimePort {
    private final Context appContext;

    public HttpFileServerRuntimePortAdapter(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override
    public HttpServerStatus status() {
        return new HttpServerStatus(
                HttpFileServerService.isActive(),
                HttpFileServerService.getState(),
                HttpFileServerService.getLastError(),
                HttpFileServerService.getActivePort(),
                HttpFileServerService.getActiveRoot(),
                HttpFileServerService.isWritable());
    }

    @Override
    public void start(HttpServerConfig config) {
        ContextCompat.startForegroundService(appContext,
                HttpFileServerService.startIntent(appContext, config));
    }

    @Override
    public void stop() {
        appContext.stopService(new Intent(appContext, HttpFileServerService.class));
    }
}
