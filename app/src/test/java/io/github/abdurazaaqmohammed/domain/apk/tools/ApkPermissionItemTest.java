package io.github.abdurazaaqmohammed.domain.apk.tools;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.tools.ApkPermissionRisk;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;
import io.github.abdu.domain.apk.tools.ApkPermissionItem;

public class ApkPermissionItemTest {

    @Test
    public void defaults_null_normalization() {
        ApkPermissionItem bare = new ApkPermissionItem(null, null, null, null, null, null, false);
        assertEquals("", bare.fullName());
        assertEquals("", bare.shortName());
        assertEquals("", bare.title());
        assertEquals("", bare.description());
        assertEquals("", bare.protectionSummary());
        assertEquals(ApkPermissionRisk.NORMAL, bare.risk());
        assertEquals(false, bare.declaredByApk());
        ApkPermissionItem full = new ApkPermissionItem("p", "s", "t", "d", "prot", ApkPermissionRisk.HIGH, true);
        assertEquals(ApkPermissionRisk.HIGH, full.risk());
        assertEquals(true, full.declaredByApk());
    }

    @Test
    public void matches_query_fields_and_empty() {
        ApkPermissionItem item = new ApkPermissionItem(
                "android.permission.camera", "camera", "Camera", "takes photos", "", ApkPermissionRisk.NORMAL, true);
        assertEquals(true, item.matchesQuery(null));
        assertEquals(true, item.matchesQuery(""));
        assertEquals(true, item.matchesQuery("permission"));
        assertEquals(true, item.matchesQuery("camera"));
        assertEquals(true, item.matchesQuery("takes pho"));
        assertFalse(item.matchesQuery("sms"));
    }
}