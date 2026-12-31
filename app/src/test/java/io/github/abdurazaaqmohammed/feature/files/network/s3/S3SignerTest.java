package io.github.abdurazaaqmohammed.feature.files.network.s3;

import io.github.abdurazaaqmohammed.data.network.s3.S3Signer;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * SigV4 vectors published by AWS in "Authenticating Requests: Using the
 * Authorization Header", checked against the reference implementation inputs.
 */
public class S3SignerTest {

    private static final String EMPTY_HASH =
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855";
    private static final String ACCESS_KEY = "AKIAIOSFODNN7EXAMPLE";
    private static final String SECRET_KEY = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY";

    @Test
    public void emptyPayloadHashMatchesThePublishedConstant() {
        assertEquals(EMPTY_HASH, S3Signer.emptyPayloadHash());
    }

    @Test
    public void getObjectExampleMatchesThePublishedSignature() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Host", "examplebucket.s3.amazonaws.com");
        headers.put("Range", "bytes=0-9");
        headers.put("x-amz-content-sha256", EMPTY_HASH);
        headers.put("x-amz-date", "20130524T000000Z");

        S3Signer.Signed signed = S3Signer.sign("GET", "/test.txt", null, headers,
                EMPTY_HASH, "us-east-1", ACCESS_KEY, SECRET_KEY, "20130524T000000Z");

        assertEquals("f0e8bdb87c964420e857bd35b5d6ed310bd44f0170aba48dd91039c6036bdb41",
                signed.signature());
        assertTrue("host is the first signed header",
                signed.authorization().contains(
                        "SignedHeaders=host;range;x-amz-content-sha256;x-amz-date"));
        assertTrue(signed.stringToSign().startsWith("AWS4-HMAC-SHA256\n20130524T000000Z\n"
                + "20130524/us-east-1/s3/aws4_request\n"));
    }

    @Test
    public void uriEncodingFollowsRfc3986AndKeepsSlashesInKeys() {
        assertEquals("a%20b", S3Signer.uriEncode("a b", true));
        assertEquals("dir/sub/file.txt", S3Signer.uriEncode("dir/sub/file.txt", false));
        assertEquals("a%2Fb", S3Signer.uriEncode("a/b", true));
        assertEquals("%C3%BC", S3Signer.uriEncode("ü", true));
        assertEquals("~-._", S3Signer.uriEncode("~-._", true));
    }

    @Test
    public void canonicalQuerySortsEncodedNamesAndValues() {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("list-type", "2");
        query.put("prefix", "a b/");
        query.put("delimiter", "/");

        assertEquals("delimiter=%2F&list-type=2&prefix=a%20b%2F",
                S3Signer.canonicalQuery(query));
    }

    @Test
    public void headerOrderAndSpaceCollapsingAreStable() {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-amz-date", "20130524T000000Z");
        headers.put("Host", "examplebucket.s3.amazonaws.com");
        headers.put("x-amz-content-sha256", EMPTY_HASH);

        S3Signer.Signed signed = S3Signer.sign("HEAD", "/test.txt", null, headers,
                EMPTY_HASH, "us-east-1", ACCESS_KEY, SECRET_KEY, "20130524T000000Z");

        assertTrue(signed.canonicalRequest().contains(
                "host:examplebucket.s3.amazonaws.com\n"
                        + "x-amz-content-sha256:" + EMPTY_HASH + "\n"
                        + "x-amz-date:20130524T000000Z\n\n"
                        + "host;x-amz-content-sha256;x-amz-date"));
    }
}
