package io.github.abdurazaaqmohammed.feature.files.network;

import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory;
import org.apache.sshd.common.util.OsUtils;
import org.apache.sshd.common.util.io.PathUtils;
import org.apache.sshd.core.CoreModuleProperties;
import org.apache.sshd.mina.MinaServiceFactoryFactory;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.auth.password.UserAuthPasswordFactory;
import org.apache.sshd.server.forward.RejectAllForwardingFilter;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.sftp.SftpModuleProperties;
import org.apache.sshd.sftp.server.DirectoryHandle;
import org.apache.sshd.sftp.server.FileHandle;
import org.apache.sshd.sftp.server.SftpFileSystemAccessor;
import org.apache.sshd.sftp.server.SftpSubsystemProxy;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerConfig;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryStream;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.OpenOption;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.security.MessageDigest;
import java.security.Security;
import java.util.Collections;

/** Minimal SSH server exposing only SFTP, with a virtual filesystem rooted at one shared folder. */
public final class SftpServer implements AutoCloseable {
    private final SshServer sshServer;

    public SftpServer(SftpServerConfig config, File hostKeyFile) {
        try {
            java.nio.file.Path hostKeyPath = hostKeyFile.getCanonicalFile().toPath();
            if (hostKeyPath.startsWith(config.root.toPath())) {
                throw new IllegalArgumentException("The shared folder cannot include app-private data");
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not validate the shared folder", e);
        }
        // SSHD resolves EC parameters through BC during static initialization. Android's
        // stripped BC provider must be replaced before any SSHD defaults are initialized.
        synchronized (SftpServer.class) {
            if (OsUtils.isAndroid()) {
                Path appHome = hostKeyFile.getAbsoluteFile().toPath().getParent();
                PathUtils.setUserHomeFolderResolver(() -> appHome);
                OsUtils.setCurrentWorkingDirectoryResolver(() -> appHome);
            }
            if (!(Security.getProvider("BC") instanceof BouncyCastleProvider)) {
                Security.removeProvider("BC");
                Security.addProvider(new BouncyCastleProvider());
            }
        }
        sshServer = SshServer.setUpDefaultServer();
        // Link creation is refused below; advertising hardlink would break clients
        // that use it to publish staged uploads instead of falling back to rename.
        SftpModuleProperties.OPENSSH_EXTENSIONS.set(sshServer,
                "fsync@openssh.com=1,lsetstat@openssh.com=1,"
                        + "posix-rename@openssh.com=1,limits@openssh.com=1");
        sshServer.setHost("0.0.0.0");
        sshServer.setIoServiceFactoryFactory(new MinaServiceFactoryFactory());
        sshServer.setPort(config.port);
        sshServer.setUserAuthFactories(Collections.singletonList(UserAuthPasswordFactory.INSTANCE));
        sshServer.setShellFactory(null);
        sshServer.setCommandFactory(null);
        sshServer.setForwardingFilter(RejectAllForwardingFilter.INSTANCE);
        CoreModuleProperties.MAX_AUTH_REQUESTS.set(sshServer, 6);
        SimpleGeneratorHostKeyProvider hostKey = new SimpleGeneratorHostKeyProvider(hostKeyFile.toPath());
        hostKey.setAlgorithm("RSA");
        hostKey.setKeySize(2048);
        sshServer.setKeyPairProvider(hostKey);
        sshServer.setPasswordAuthenticator((user, password, session) ->
                config.username.equals(user) && constantTimeEquals(config.password, password));
        sshServer.setFileSystemFactory(new VirtualFileSystemFactory(config.root.toPath()));
        SftpFileSystemAccessor safeAccessor = new SftpFileSystemAccessor() {
            @Override
            public Map<String, ?> readFileAttributes(SftpSubsystemProxy subsystem, Path file,
                    String view, LinkOption... options) throws IOException {
                Map<String, ?> attributes = SftpFileSystemAccessor.super
                        .readFileAttributes(subsystem, file, view, options);
                Object permissions = attributes.get("permissions");
                if (!(permissions instanceof Set<?>)) return attributes;
                // Android NIO desugaring converts top-level attribute values, but not
                // enums nested in a Set. Recreate them in the caller's enum type.
                Set<PosixFilePermission> normalized = EnumSet.noneOf(PosixFilePermission.class);
                for (Object permission : (Set<?>) permissions) {
                    normalized.add(PosixFilePermission.valueOf(((Enum<?>) permission).name()));
                }
                Map<String, Object> result = new HashMap<>(attributes);
                result.put("permissions", normalized);
                return result;
            }

            @Override
            public LinkOption[] resolveFileAccessLinkOptions(SftpSubsystemProxy subsystem, Path file,
                    int command, String extension, boolean followLinks) {
                // A symlink inside the share must never redirect an SFTP operation outside it.
                return new LinkOption[]{LinkOption.NOFOLLOW_LINKS};
            }

            @Override
            public SeekableByteChannel openFile(SftpSubsystemProxy subsystem, FileHandle fileHandle, Path file,
                    String handle, Set<? extends OpenOption> options, FileAttribute<?>... attrs) throws java.io.IOException {
                rejectSymlinkPath(file);
                Set<OpenOption> safeOptions = new HashSet<>(options);
                safeOptions.add(LinkOption.NOFOLLOW_LINKS);
                return Files.newByteChannel(file, safeOptions, attrs);
            }

            @Override
            public DirectoryStream<Path> openDirectory(SftpSubsystemProxy subsystem, DirectoryHandle dirHandle,
                    Path dir, String handle, LinkOption... options) throws java.io.IOException {
                rejectSymlinkPath(dir);
                return SftpFileSystemAccessor.super.openDirectory(subsystem, dirHandle, dir, handle, options);
            }

            // NOFOLLOW_LINKS only protects the leaf component of a path, so every mutating
            // operation must also refuse paths that reach the file system through a
            // symlinked directory inside the share. Reads are confined by openFile and
            // openDirectory; the setters below cover mkdir, deletion, rename, copy, and
            // metadata changes (chmod, mtime, ownership, extensions such as lsetstat).
            @Override
            public void createDirectory(SftpSubsystemProxy subsystem, Path dir) throws java.io.IOException {
                rejectSymlinkPath(dir);
                SftpFileSystemAccessor.super.createDirectory(subsystem, dir);
            }

            @Override
            public void removeFile(SftpSubsystemProxy subsystem, Path file, boolean followLinks)
                    throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.removeFile(subsystem, file, followLinks);
            }

            @Override
            public void renameFile(SftpSubsystemProxy subsystem, Path source, Path target,
                    java.util.Collection<java.nio.file.CopyOption> options) throws java.io.IOException {
                rejectSymlinkPath(source);
                rejectSymlinkPath(target);
                SftpFileSystemAccessor.super.renameFile(subsystem, source, target, options);
            }

            @Override
            public void copyFile(SftpSubsystemProxy subsystem, Path source, Path target,
                    java.util.Collection<java.nio.file.CopyOption> options) throws java.io.IOException {
                rejectSymlinkPath(source);
                rejectSymlinkPath(target);
                SftpFileSystemAccessor.super.copyFile(subsystem, source, target, options);
            }

            @Override
            public void setFileAttribute(SftpSubsystemProxy subsystem, Path file, String view, String attribute,
                    Object value, LinkOption... options) throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.setFileAttribute(subsystem, file, view, attribute, value, options);
            }

            @Override
            public void setFilePermissions(SftpSubsystemProxy subsystem, Path file,
                    Set<PosixFilePermission> permissions, LinkOption... options) throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.setFilePermissions(subsystem, file, permissions, options);
            }

            @Override
            public void setFileOwner(SftpSubsystemProxy subsystem, Path file, java.security.Principal owner,
                    LinkOption... options) throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.setFileOwner(subsystem, file, owner, options);
            }

            @Override
            public void setGroupOwner(SftpSubsystemProxy subsystem, Path file, java.security.Principal group,
                    LinkOption... options) throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.setGroupOwner(subsystem, file, group, options);
            }

            @Override
            public void setFileAccessControl(SftpSubsystemProxy subsystem, Path file,
                    java.util.List<java.nio.file.attribute.AclEntry> acl, LinkOption... options)
                    throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.setFileAccessControl(subsystem, file, acl, options);
            }

            @Override
            public void applyExtensionFileAttributes(SftpSubsystemProxy subsystem, Path file,
                    java.util.Map<String, byte[]> attributes, LinkOption... options) throws java.io.IOException {
                rejectSymlinkPath(file);
                SftpFileSystemAccessor.super.applyExtensionFileAttributes(subsystem, file, attributes, options);
            }

            private void rejectSymlinkPath(Path path) throws java.io.IOException {
                Path current = path.toAbsolutePath().normalize();
                while (current != null) {
                    if (Files.isSymbolicLink(current))
                        throw new AccessDeniedException("symbolic links are not supported");
                    if (current.equals(current.getRoot())) return;
                    current = current.getParent();
                }
            }

            @Override
            public void createLink(SftpSubsystemProxy subsystem, Path link, Path existing, boolean symbolic)
                    throws java.io.IOException {
                throw new AccessDeniedException("links are not supported");
            }

            @Override
            public String resolveLinkTarget(SftpSubsystemProxy subsystem, Path link) throws java.io.IOException {
                throw new AccessDeniedException("symbolic links are not supported");
            }
        };
        sshServer.setSubsystemFactories(Collections.singletonList(new SftpSubsystemFactory.Builder()
                .withFileSystemAccessor(safeAccessor).build()));
    }

    public void start() throws IOException {
        sshServer.start();
    }

    boolean isRunning() {
        return sshServer.isStarted();
    }

    @Override
    public void close() throws IOException {
        sshServer.stop(true);
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        if (actual == null) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }
}
