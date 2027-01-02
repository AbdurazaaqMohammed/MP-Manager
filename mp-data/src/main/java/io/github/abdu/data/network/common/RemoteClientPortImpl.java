package io.github.abdu.data.network.common;

import io.github.abdu.data.network.s3.S3RemoteClient;
import io.github.abdu.data.network.sftp.SftpClient;
import io.github.abdu.data.network.webdav.WebDavClient;
import io.github.abdu.domain.network.common.RemoteClient;
import io.github.abdu.domain.network.common.RemoteClientPort;

import java.io.IOException;

/** Constructs the moved protocol clients; the single construction site for feature callers. */
public final class RemoteClientPortImpl implements RemoteClientPort {

    @Override
    public RemoteClient s3(String endpoint, String bucket, String prefix, String region,
                           String accessKey, String secretKey) {
        return new S3RemoteClient(endpoint, bucket, prefix, region, accessKey, secretKey);
    }

    @Override
    public RemoteClient sftp(String host, int port, String username, String password,
                             String pinnedFingerprint) throws IOException {
        return new SftpClient(host, port, username, password, pinnedFingerprint);
    }

    @Override
    public RemoteClient sftpWithKey(String host, int port, String username, byte[] privateKey,
                                    byte[] passphrase, String keyName, String pinnedFingerprint)
            throws IOException {
        return new SftpClient(host, port, username, privateKey, passphrase, keyName,
                pinnedFingerprint);
    }

    @Override
    public RemoteClient webdav(String address, String username, String password) {
        return new WebDavClient(address, username, password);
    }
}