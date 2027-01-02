package io.github.abdu.re.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.abdu.re.api.ReGateway;
import io.github.abdu.re.apk.Il2CppDumperUtil;

/**
 * Pins the injection-target value semantics that the frida gadget dialog
 * relies on. Constructs targets through the package-private constructor
 * directly. Uses no reflection and no Android runtime.
 */
public class Il2CppDumperUtilTargetTest {

    @Test
    public void targetKeepsClassNameAndKind() {
        Il2CppDumperUtil.Target target = new Il2CppDumperUtil.Target(
                "com.example.App", Il2CppDumperUtil.Target.APPLICATION);
        assertEquals("com.example.App", target.className);
        assertEquals(Il2CppDumperUtil.Target.APPLICATION, target.kind);
        assertEquals("com.example.App", target.toString());
    }

    @Test
    public void kindConstantsStayDistinct() {
        assertEquals(0, Il2CppDumperUtil.Target.APPLICATION);
        assertEquals(1, Il2CppDumperUtil.Target.LAUNCHER);
        assertEquals(2, Il2CppDumperUtil.Target.UNITY);
        assertEquals(3, Il2CppDumperUtil.Target.ACTIVITY);
    }

    @Test
    public void kindValuesMatchDialogContract() {
        // The dialog labels kinds through the ReGateway.Il2CppTarget
        // constants; both sets are compile-time constants, so this test
        // stays free of any Android class at runtime.
        assertEquals(ReGateway.Il2CppTarget.TARGET_APPLICATION,
                Il2CppDumperUtil.Target.APPLICATION);
        assertEquals(ReGateway.Il2CppTarget.TARGET_LAUNCHER,
                Il2CppDumperUtil.Target.LAUNCHER);
        assertEquals(ReGateway.Il2CppTarget.TARGET_UNITY,
                Il2CppDumperUtil.Target.UNITY);
        assertEquals(ReGateway.Il2CppTarget.TARGET_ACTIVITY,
                Il2CppDumperUtil.Target.ACTIVITY);
    }
}