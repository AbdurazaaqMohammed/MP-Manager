package io.github.abdurazaaqmohammed.ui.main;



import io.github.abdurazaaqmohammed.re.api.ApkSigningApi.SigningKey;
import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;







import java.io.IOException;
import java.util.concurrent.CountDownLatch;


/** Signing key gate for archive write operations. */
final class ZipSignerHelper {

    private ZipSignerHelper() { }

    static SigningKey requireZipSigner(FileOperationsHelper host) throws IOException {
        SigningKey[] signer = new SigningKey[1];
        CountDownLatch ready = new CountDownLatch(1);
        host.context.handler.post(() -> {
            if (host.context.isFinishing() || host.context.isDestroyed()) {
                ready.countDown();
                return;
            }
            ReGatewayHolder.gateway().apkSigningApi().requireSigningKey(host.context, sw -> {
                signer[0] = sw;
                ready.countDown();
            }, ready::countDown);
        });
        try {
            ready.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransferCancelledException();
        }
        if (signer[0] == null) throw new TransferCancelledException();
        return signer[0];
    }
}
