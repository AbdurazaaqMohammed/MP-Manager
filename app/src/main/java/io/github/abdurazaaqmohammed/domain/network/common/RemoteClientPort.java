package io.github.abdurazaaqmohammed.domain.network.common;

import java.io.IOException;

/**
 * Builds the blocking remote clients. The data layer implements this port, and
 * feature code reaches it through the ServiceLocator accessor netRemoteClientPort.
 */
public interface RemoteClientPort {
    RemoteClient s3(String endpoint, String bucket, String prefix, String region,
                    String accessKey, String secretKey);

    RemoteClient sftp(String host, int port, String username, String password,
                      String pinnedFingerprint) throws IOException;

    RemoteClient sftpWithKey(String host, int port, String username, byte[] privateKey,
                             byte[] passphrase, String keyName, String pinnedFingerprint)
            throws IOException;

    RemoteClient webdav(String address, String username, String password);
}