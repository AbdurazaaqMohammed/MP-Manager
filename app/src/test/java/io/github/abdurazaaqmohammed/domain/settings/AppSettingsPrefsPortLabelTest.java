package io.github.abdurazaaqmohammed.domain.settings;

import static org.junit.Assert.assertEquals;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;

/** The port default method maps each legacy mode key to the crash-log label. */
public class AppSettingsPrefsPortLabelTest {

    private static final MethodHandles.Lookup LOOKUP;

    static {
        try {
            LOOKUP = MethodHandles.privateLookupIn(AppSettingsPrefsPort.class, MethodHandles.lookup());
        } catch (IllegalAccessException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** Builds a proxy port that returns {@code mode} from workingMode(). */
    private static AppSettingsPrefsPort portReturning(final String mode) {
        InvocationHandler handler = (proxy, method, args) -> {
            if ("workingMode".equals(method.getName())) return mode;
            if (method.isDefault()) {
                return LOOKUP.unreflectSpecial(method, AppSettingsPrefsPort.class)
                        .bindTo(proxy)
                        .invokeWithArguments(args != null ? args : new Object[0]);
            }
            return null;
        };
        return (AppSettingsPrefsPort) Proxy.newProxyInstance(
                AppSettingsPrefsPort.class.getClassLoader(),
                new Class<?>[] { AppSettingsPrefsPort.class }, handler);
    }

    @Test
    public void rootKeyMapsToRootLabel() {
        assertEquals("Root", portReturning("root").workingModeLabel());
    }

    @Test
    public void shizukuKeyMapsToShizukuLabel() {
        assertEquals("Shizuku", portReturning("shizuku").workingModeLabel());
    }

    @Test
    public void nonRootKeyMapsToNonRootLabel() {
        assertEquals("Non-root", portReturning("non_root").workingModeLabel());
    }

    @Test
    public void unknownKeyMapsToNonRootLabel() {
        assertEquals("Non-root", portReturning("unknown").workingModeLabel());
    }
}