package io.github.abdurazaaqmohammed.feature.lan;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import io.github.abdurazaaqmohammed.domain.network.lan.LanTransferPort;
import io.github.abdurazaaqmohammed.domain.network.lan.LanReceiverSession;
import io.github.abdurazaaqmohammed.domain.network.lan.LanReceiverListener;
import io.github.abdurazaaqmohammed.domain.network.lan.LanSharedFile;
import io.github.abdurazaaqmohammed.ui.network.lan.LanTransferActivity;

/** Injects a receiver through the active domain port. */
final class LanTransferTestPort {
    interface Factory { LanTransferServer create(File directory, String name, String pin, int port); }
    static void install(LanTransferActivity activity, Factory factory) {
        try {
            Field field = LanTransferActivity.class.getDeclaredField("transferPort");
            field.setAccessible(true);
            LanTransferPort delegate = (LanTransferPort) field.get(activity);
            LanTransferPort port = (LanTransferPort) Proxy.newProxyInstance(
                    LanTransferPort.class.getClassLoader(), new Class<?>[]{LanTransferPort.class},
                    (proxy, method, args) -> {
                        if (method.getName().equals("createReceiver")) {
                            return wrap(factory.create(new File((String) args[0]), (String) args[1],
                                    (String) args[2], (Integer) args[3]));
                        }
                        try { return method.invoke(delegate, args); }
                        catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
                    });
            field.set(activity, port);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static LanReceiverSession wrap(LanTransferServer server) {
        return new LanReceiverSession() {
            public void setListener(LanReceiverListener listener) {
                server.setListener(file -> listener.onUploadSaved(file.getName(), file.getAbsolutePath()));
            }
            public void start() throws java.io.IOException { server.start(); }
            public void requestStop() { server.requestStop(); }
            public void close() { server.close(); }
            public boolean isRunning() { return server.isRunning(); }
            public int port() { return server.port(); }
            public String pin() { return server.pin(); }
            public String deviceName() { return server.deviceName(); }
            public LanSharedFile share(String path) {
                LanTransferServer.Share share = server.share(new File(path));
                return new LanSharedFile(share.token(), path, share.file().getName());
            }
            public void unshare(String token) { server.unshare(token); }
            public List<LanSharedFile> shares() {
                List<LanSharedFile> shares = new ArrayList<>();
                for (LanTransferServer.Share share : server.shares()) {
                    shares.add(new LanSharedFile(share.token(), share.file().getPath(), share.file().getName()));
                }
                return shares;
            }
        };
    }
}
