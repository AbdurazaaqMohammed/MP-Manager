package io.github.abdurazaaqmohammed.feature.files.network.s3;

import java.io.IOException;

import io.github.abdurazaaqmohammed.feature.api.FeaturePortsHolder;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProtocol;
import io.github.abdurazaaqmohammed.domain.network.common.RemoteClient;
import io.github.abdurazaaqmohammed.domain.network.common.RemotePath;
import okhttp3.HttpUrl;
import io.github.abdurazaaqmohammed.feature.api.ResIds;

/**
 * S3-compatible object storage (AWS S3, Cloudflare R2, MinIO) using
 * path-style addressing: address {@code https://endpoint/bucket[/prefix]},
 * username = access key, password = secret key, domain = region
 * ({@code auto} for R2).
 */
public final class S3NetworkProtocol implements NetworkProtocol {

    public static final String ID = "s3";

    /** Parsed profile address: endpoint origin plus bucket and optional prefix. */
    public record Target(String endpoint, String bucket, String prefix) {
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String labelResName() {
        return "network_s3";
    }

    @Override
    public int labelRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", labelResName());
    }

    @Override
    public String addressHintResName() {
        return "network_s3_address";
    }

    @Override
    public int addressHintRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", addressHintResName());
    }

    @Override
    public String helpResName() {
        return "network_s3_help";
    }

    @Override
    public int helpRes() {
        return ResIds.id(FeaturePortsHolder.get().appContext(), "string", helpResName());
    }

    @Override
    public void validate(NetworkProfile profile) {
        parse(profile.address);
        if (profile.username == null || profile.username.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter the access key as the username");
        }
        if (profile.password == null || profile.password.isEmpty()) {
            throw new IllegalArgumentException("Enter the secret key as the password");
        }
    }

    @Override
    public RemoteClient connect(NetworkProfile profile) throws IOException {
        Target target = parse(profile.address);
        return FeaturePortsHolder.get().netRemoteClientPort().s3(target.endpoint(), target.bucket(),
                target.prefix(), profile.domain, profile.username, profile.password);
    }

    @Override
    public String canonicalAddress(NetworkProfile profile) {
        Target target = parse(profile.address);
        StringBuilder address = new StringBuilder(target.endpoint())
                .append('/').append(target.bucket());
        if (!target.prefix().isEmpty()) address.append('/').append(target.prefix());
        return address.toString();
    }

    /**
     * Splits {@code address} into origin, bucket and prefix. Credentials, query
     * strings and fragments are rejected so they cannot leak into signed paths.
     */
    public static Target parse(String address) {
        if (address == null || address.trim().isEmpty()) {
            throw new IllegalArgumentException("Enter the S3 endpoint and bucket");
        }
        HttpUrl url;
        try {
            url = HttpUrl.get(address.trim());
        } catch (Exception e) {
            throw new IllegalArgumentException("Enter a valid HTTP(S) endpoint");
        }
        if (!url.username().isEmpty() || !url.password().isEmpty()) {
            throw new IllegalArgumentException(
                    "Enter the access key in the username field, not in the address");
        }
        if (url.query() != null || url.fragment() != null) {
            throw new IllegalArgumentException("The endpoint must not have a query or fragment");
        }
        if (url.pathSegments().isEmpty()) {
            throw new IllegalArgumentException(
                    "Include the bucket: https://endpoint/bucket[/prefix]");
        }
        String bucket = url.pathSegments().get(0);
        if (bucket.isEmpty()) {
            throw new IllegalArgumentException(
                    "Include the bucket: https://endpoint/bucket[/prefix]");
        }
        StringBuilder prefix = new StringBuilder();
        for (int index = 1; index < url.pathSegments().size(); index++) {
            String segment = url.pathSegments().get(index);
            if (segment.isEmpty()) continue;
            if (prefix.length() > 0) prefix.append('/');
            prefix.append(segment);
        }
        String endpoint = url.newBuilder().encodedPath("/").encodedQuery(null)
                .fragment(null).build().toString();
        if (endpoint.endsWith("/")) endpoint = endpoint.substring(0, endpoint.length() - 1);
        String normalizedPrefix = prefix.length() == 0 ? ""
                : RemotePath.normalize(prefix.toString());
        return new Target(endpoint, bucket, normalizedPrefix);
    }
}
