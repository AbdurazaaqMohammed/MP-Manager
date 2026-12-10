# Network protocols

Remote profiles are no longer a chain of `if (protocol.equals(...))` checks.
`NetworkProtocolRegistry` holds one `NetworkProtocol` per supported scheme, and
`NetworkProfile` delegates validation, connection and address normalization to
the registered implementation.

## Built-ins

Registration order is display order:

| Id | Class | Notes |
| --- | --- | --- |
| `webdav` | `WebDavNetworkProtocol` | HTTP(S) collection URL, optional basic auth |
| `smb` | `SmbNetworkProtocol` | SMB2/3, `smb://host/share`, optional port and domain |
| `sftp` | `SftpNetworkProtocol` | SSH, password or private key, optional host-key pin |

`NetworkConnectionsDialog` prepends its FTP tab (FTP has its own profile store)
and then renders one tab per registered protocol. Labels, address hints and the
help line come from the descriptor, so a new protocol does not need new string
plumbing unless it adds custom fields.

## Contract

```java
public interface NetworkProtocol {
    String id();
    int labelRes();
    int addressHintRes();
    default int helpRes() { return 0; }
    default boolean supportsHostKeyPin() { return false; }
    void validate(NetworkProfile profile);       // throws IllegalArgumentException
    RemoteClient connect(NetworkProfile profile) throws IOException;
    String canonicalAddress(NetworkProfile profile);
}
```

`validate` must not mutate the profile; `NetworkProfile.validate` adds the
default-name fill afterwards. `canonicalAddress` is used for pin identity and
duplicate detection, so it must be stable across equivalent inputs (case,
default port, trailing slash) — the SMB and SFTP implementations already
normalize host case and default ports, WebDAV adds the trailing slash.

## Registering another protocol

Register before the connection editor opens:

```java
NetworkProtocolRegistry.register(new MyProtocol());
```

Rules:

- the id must be non-empty and unique; a duplicate throws instead of shadowing
  a built-in;
- `null` registration throws;
- `ids()` and `all()` return snapshots, so iterating while a plugin registers is
  safe;
- the generic editor form supplies name, address, username and password. A
  protocol that needs extra inputs (bucket, region, tunnel target) still needs
  editor work; validation, dispatch and storage already accept it.

## Tests

`NetworkProtocolRegistryTest` (16 tests) covers built-in order, labels/hints/help,
pin support flags, unknown ids, WebDAV credential rejection and canonical slash,
SMB share validation and port normalization, SFTP username/password/key rules
plus canonical host lowering, custom registration dispatch, duplicate rejection,
blank ids, and the unchanged unknown-protocol error.
