package io.github.abdurazaaqmohammed.domain.reader.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory;

/**
 * Pure-JVM contract checks for {@link ReaderEngineFactory} and its data-layer
 * implementation class metadata. Never instantiates Android Context or calls
 * Android methods; runtime engine opening belongs to instrumentation tests.
 */
public class ReaderEngineFactoryContractTest {

    private static final String IMPL_CLASS_NAME =
            "io.github.abdurazaaqmohammed.feature.reader.engine.ReaderEngineFactoryImpl";

    @Test
    public void factoryInterfaceHasExactExpectedSignatures() throws Exception {
        assertTrue(ReaderEngineFactory.class.isInterface());
        assertEquals(8, ReaderEngineFactory.class.getDeclaredMethods().length);
        assertEquals(0, ReaderEngineFactory.class.getDeclaredFields().length);

        assertOpenMethod("openPdf", new Class<?>[]{File.class});
        assertOpenMethod("openEpub", new Class<?>[]{File.class, File.class});
        assertOpenMethod("openText", new Class<?>[]{File.class, File.class});
        assertOpenMethod("openImagePages", new Class<?>[]{File.class, File.class});
        assertOpenMethod("openOffice", new Class<?>[]{File.class, File.class});
        assertOpenMethod("openDjvu", new Class<?>[]{File.class});
        assertOpenMethod("open", new Class<?>[]{ReaderFormat.class, File.class, File.class});

        Method logMethod = ReaderEngineFactory.class.getMethod("logOfficeDiagnostic", String.class);
        assertEquals(void.class, logMethod.getReturnType());
        assertEquals(0, logMethod.getExceptionTypes().length);
    }

    @Test
    public void factoryInterfaceParametersAndReturnsExposeOnlyDomainAndJavaTypes() {
        for (Method method : ReaderEngineFactory.class.getDeclaredMethods()) {
            assertPureType(method.getReturnType(), method.toString());
            for (Class<?> param : method.getParameterTypes()) {
                assertPureType(param, method.toString());
            }
            assertFalse("Return type must not be an Impl class",
                    method.getReturnType().getSimpleName().endsWith("Impl"));
        }
    }

    @Test
    public void implClassLoadsImplementsEveryMethodAndDeclaresNoStaticState() throws Exception {
        ClassLoader loader = ReaderEngineFactoryContractTest.class.getClassLoader();
        Class<?> implClass = Class.forName(IMPL_CLASS_NAME, false, loader);
        assertTrue(ReaderEngineFactory.class.isAssignableFrom(implClass));
        assertTrue(Modifier.isPublic(implClass.getModifiers()));
        assertTrue(Modifier.isFinal(implClass.getModifiers()));
        assertFalse(implClass.isInterface());

        // Constructor takes platform Context; inspected reflectively only, never invoked here.
        Constructor<?> constructor = implClass.getConstructor(android.content.Context.class);
        assertNotNull(constructor);
        assertTrue(Modifier.isPublic(constructor.getModifiers()));

        for (Method expected : ReaderEngineFactory.class.getDeclaredMethods()) {
            Method actual = implClass.getDeclaredMethod(expected.getName(), expected.getParameterTypes());
            assertTrue(Modifier.isPublic(actual.getModifiers()));
            assertFalse(Modifier.isAbstract(actual.getModifiers()));
            assertEquals(expected.getReturnType(), actual.getReturnType());
            assertEquals(java.util.Arrays.asList(expected.getExceptionTypes()),
                    java.util.Arrays.asList(actual.getExceptionTypes()));
        }

        // Instance state is limited to the single final context field; zero static fields.
        for (Field field : implClass.getDeclaredFields()) {
            assertFalse("No static state on ReaderEngineFactoryImpl: " + field,
                    Modifier.isStatic(field.getModifiers()));
        }
        assertEquals(1, implClass.getDeclaredFields().length);
        Field contextField = implClass.getDeclaredFields()[0];
        assertTrue(Modifier.isPrivate(contextField.getModifiers()));
        assertTrue(Modifier.isFinal(contextField.getModifiers()));
    }

    private static void assertOpenMethod(String name, Class<?>[] params) throws Exception {
        Method method = ReaderEngineFactory.class.getMethod(name, params);
        assertEquals(ReaderEngine.class, method.getReturnType());
        assertEquals(java.util.Arrays.asList(Exception.class),
                java.util.Arrays.asList(method.getExceptionTypes()));
    }

    private static void assertPureType(Class<?> type, String where) {
        if (type == void.class) return;
        Package pkg = type.getPackage();
        String pkgName = pkg == null ? "" : pkg.getName();
        assertTrue("Type must come from java.* or domain.* in " + where + ": " + type.getName(),
                pkgName.startsWith("java.") || pkgName.startsWith("io.github.abdurazaaqmohammed.domain."));
        assertFalse(type.getName().contains("Context"));
        assertFalse(type.getName().contains("Activity"));
        assertFalse(type.getName().contains("View"));
    }
}
