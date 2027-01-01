package io.github.abdurazaaqmohammed.domain.reader.purity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.abdurazaaqmohammed.domain.reader.core.BookMetadataParseOps;
import io.github.abdurazaaqmohammed.domain.reader.core.BookMetadataParser;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;
import io.github.abdurazaaqmohammed.domain.reader.core.ReaderFormat;
import io.github.abdurazaaqmohammed.domain.reader.engine.ReaderEngineFactory;
import io.github.abdurazaaqmohammed.domain.reader.epub.BookTextRules;
import io.github.abdurazaaqmohammed.domain.reader.epub.BookZipXml;
import io.github.abdurazaaqmohammed.domain.reader.epub.DocxDocument;
import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPort;
import io.github.abdurazaaqmohammed.domain.reader.epub.EpubBookPortFactory;
import io.github.abdurazaaqmohammed.domain.reader.epub.Fb2Document;
import io.github.abdurazaaqmohammed.domain.reader.epub.MobiDocument;
import io.github.abdurazaaqmohammed.domain.reader.epub.OdtDocument;
import io.github.abdurazaaqmohammed.domain.reader.epub.RtfDocument;
import io.github.abdurazaaqmohammed.domain.reader.library.BookInfo;
import io.github.abdurazaaqmohammed.domain.reader.library.BookState;
import io.github.abdurazaaqmohammed.domain.reader.library.Bookmark;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryEntry;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryGroupBy;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryRow;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryScanResult;
import io.github.abdurazaaqmohammed.domain.reader.library.LibraryShelfFilter;
import io.github.abdurazaaqmohammed.domain.reader.library.LibrarySort;
import io.github.abdurazaaqmohammed.domain.reader.library.Quote;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderLibraryRepository;
import io.github.abdurazaaqmohammed.domain.reader.library.ReaderStoreRepository;
import io.github.abdurazaaqmohammed.domain.reader.pack.ProgressListener;
import io.github.abdurazaaqmohammed.domain.reader.pack.ReaderPackPort;
import io.github.abdurazaaqmohammed.domain.reader.pack.TextCacheRepository;
import io.github.abdurazaaqmohammed.domain.reader.pack.WordHitInfo;
import io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSession;
import io.github.abdurazaaqmohammed.domain.reader.pdf.PdfRenderSessionFactory;
import io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules;
import io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs;
import io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository;
import io.github.abdurazaaqmohammed.domain.reader.tts.ReadAloudPort;

/**
 * Pure-JVM reflection contract for reader domain ports and value types.
 * Runs without Android runtime, Robolectric, Mockito, or service initialization.
 */
public class ReaderDomainPortPurityTest {

    private static final String DOMAIN_PACKAGE =
            "io.github.abdurazaaqmohammed.domain.reader";

    private static final List<String> FORBIDDEN_PROJECT_PACKAGE_PREFIXES = List.of(
            "io.github.abdurazaaqmohammed.ui.",
            "io.github.abdurazaaqmohammed.data.",
            "io.github.abdurazaaqmohammed.feature."
    );

    private static final Set<String> FORBIDDEN_ANDROID_TYPE_NAMES = Set.of(
            "android.content.Context",
            "android.content.SharedPreferences",
            "android.view.View",
            "android.app.Activity"
    );

    private static final List<String> FORBIDDEN_ANDROID_PACKAGE_PREFIXES = List.of(
            "android.app.",
            "android.view.",
            "android.widget.",
            "android.speech."
    );

    // Rendered page bitmaps (android.graphics.Bitmap) are intentionally allowed in
    // page-rendering parameters and return values. java.io.File and java.io.InputStream
    // are ordinary java.* value/stream types and are allowed as well.
    private static final String ALLOWED_PAGE_BITMAP_NAME = "android.graphics.Bitmap";

    /** All current reader domain interfaces, including nested port callbacks. */
    private static final Class<?>[] KNOWN_PORT_INTERFACES = {
            ReaderEngine.class,
            ReaderEngineFactory.class,
            QuoteMarkupRules.class,
            ReaderStoreRepository.class,
            ReaderLibraryRepository.class,
            ReaderSettingsRepository.class,
            ReaderDisplayRules.class,
            KeyValuePrefs.class,
            ReaderPackPort.class,
            TextCacheRepository.class,
            ProgressListener.class,
            ReadAloudPort.class,
            ReadAloudPort.Callback.class,
            PdfRenderSession.class,
            PdfRenderSessionFactory.class,
            EpubBookPort.class,
            EpubBookPortFactory.class
    };

    /**
     * Non-interface domain types that share the boundary. ReaderFormat is listed here
     * because it is an enum (a domain value type), not an interface.
     */
    private static final Class<?>[] KNOWN_VALUE_TYPES = {
            ReaderFormat.class,
            ReaderEngine.TocEntry.class,
            ReaderEngine.SearchHit.class,
            BookInfo.class,
            BookState.class,
            Bookmark.class,
            LibraryEntry.class,
            LibraryGroupBy.class,
            LibraryRow.class,
            LibraryScanResult.class,
            LibraryShelfFilter.class,
            LibrarySort.class,
            Quote.class,
            WordHitInfo.class,
            PaletteColors.class,
            ReaderPrefs.class,
            ReaderPrefs.ThemeMode.class,
            ReaderPrefs.FontFamily.class,
            ReaderPrefs.Alignment.class,
            ReaderPrefs.PageMode.class,
            ReaderPrefs.FitMode.class,
            ReaderPrefs.Orientation.class,
            // Wave U reader move: document parsers and helpers catalogued as domain value types.
            BookMetadataParser.class,
            BookMetadataParser.Info.class,
            BookMetadataParseOps.class,
            BookTextRules.class,
            BookZipXml.class,
            DocxDocument.class,
            Fb2Document.class,
            MobiDocument.class,
            MobiDocument.HuffCdicReader.class,
            MobiDocument.Kf8Rewriter.class,
            OdtDocument.class,
            RtfDocument.class
    };

    private static final class DomainScan {
        final Map<String, Class<?>> sourceTopLevel = new TreeMap<>();
        final Map<String, Class<?>> allTypes = new TreeMap<>();
    }

    @Test
    public void sourceScanAccountsForEveryCataloguedInterfaceAndDomainType() throws Exception {
        DomainScan scan = scanDomainSources();
        assertFalse("domain/reader source scan found no Java files", scan.sourceTopLevel.isEmpty());

        Set<Class<?>> explicitInterfaces = uniqueClassSet(KNOWN_PORT_INTERFACES, "interface");
        Set<Class<?>> explicitValues = uniqueClassSet(KNOWN_VALUE_TYPES, "value type");
        assertEquals("A domain class cannot be listed as both an interface and a value type",
                0, intersectionSize(explicitInterfaces, explicitValues));

        Set<Class<?>> discoveredInterfaces = new TreeSet<>(Comparator.comparing(Class::getName));
        Set<Class<?>> discoveredValues = new TreeSet<>(Comparator.comparing(Class::getName));
        for (Class<?> type : scan.allTypes.values()) {
            if (type.isInterface()) {
                discoveredInterfaces.add(type);
            } else if (!isImplementationType(type)) {
                discoveredValues.add(type);
            }
        }

        assertClassSetEquals("Explicit interface catalog vs domain/reader source scan",
                KNOWN_PORT_INTERFACES, discoveredInterfaces);
        assertClassSetEquals("Explicit non-interface domain type catalog vs source scan",
                KNOWN_VALUE_TYPES, discoveredValues);

        Set<String> explicitTopLevelNames = new TreeSet<>();
        for (Class<?> type : KNOWN_PORT_INTERFACES) {
            if (type.getEnclosingClass() == null) explicitTopLevelNames.add(type.getName());
        }
        for (Class<?> type : KNOWN_VALUE_TYPES) {
            if (type.getEnclosingClass() == null) explicitTopLevelNames.add(type.getName());
        }

        Set<String> nonImplSourceTopLevelNames = new TreeSet<>();
        for (Map.Entry<String, Class<?>> entry : scan.sourceTopLevel.entrySet()) {
            if (!isImplementationType(entry.getValue())) {
                nonImplSourceTopLevelNames.add(entry.getKey());
            }
        }
        assertEquals("Every non-implementation domain/reader source file must map to a catalogued type",
                nonImplSourceTopLevelNames, explicitTopLevelNames);

        // Explicitly pin the prompt's ReaderFormat entry to its real domain kind.
        assertTrue("ReaderFormat is expected in the scanned domain types",
                discoveredValues.contains(ReaderFormat.class) || discoveredInterfaces.contains(ReaderFormat.class));
    }

    @Test
    public void everyReaderDomainInterfaceIsPureInterfaceWithOnlyStaticFinalFields() throws Exception {
        List<Class<?>> interfaces = interfaceCandidates();
        assertFalse(interfaces.isEmpty());

        List<String> violations = new ArrayList<>();
        for (Class<?> iface : interfaces) {
            String owner = iface.getName();
            assertTrue(owner + " must be declared with the interface keyword", iface.isInterface());
            collectTypeViolations(iface.getGenericSuperclass(), owner + " superclass", violations, new HashSet<Type>());
            for (Type superInterface : iface.getGenericInterfaces()) {
                collectTypeViolations(superInterface, owner + " super-interface", violations, new HashSet<Type>());
            }

            for (Field field : iface.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                String label = owner + "." + field.getName();
                if (!Modifier.isStatic(modifiers) || !Modifier.isFinal(modifiers)) {
                    violations.add(label + " is not a static final interface constant: " + field);
                    continue;
                }
                collectTypeViolations(field.getGenericType(), label + " field type", violations, new HashSet<Type>());
            }
        }
        assertNoViolations("Interface kind / field purity", violations);
    }

    @Test
    public void readerDomainInterfaceConstantsHoldNoMutableCollections() throws Exception {
        List<String> violations = new ArrayList<>();
        int collectionConstants = 0;

        for (Class<?> iface : interfaceCandidates()) {
            if (!iface.isInterface()) continue;
            for (Field field : iface.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) continue;
                String label = iface.getName() + "." + field.getName();
                Object value;
                try {
                    field.setAccessible(true);
                    value = field.get(null);
                } catch (IllegalAccessException | RuntimeException e) {
                    violations.add(label + " constant could not be inspected: " + e);
                    continue;
                }
                // List and Set are Collection subtypes; both Map and Collection are rejected
                // so an interface constant can never act as shared mutable global state.
                if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
                    collectionConstants++;
                    violations.add(label + " holds a mutable-capable collection constant of type "
                            + value.getClass().getName());
                }
            }
        }

        assertEquals("Mutable collection constants must be zero", 0, collectionConstants);
        assertNoViolations("Interface mutable collection constants", violations);
    }

    @Test
    public void readerDomainInterfaceMethodSignaturesStayInsideDomainBoundary() throws Exception {
        List<String> violations = new ArrayList<>();
        for (Class<?> iface : interfaceCandidates()) {
            if (!iface.isInterface()) continue;
            for (TypeVariable<?> variable : iface.getTypeParameters()) {
                collectTypeViolations(variable, iface.getName() + " type parameter " + variable.getName(),
                        violations, new HashSet<Type>());
            }

            Method[] methods = iface.getDeclaredMethods();
            Arrays.sort(methods, Comparator.comparing(Method::getName).thenComparing(Method::toGenericString));
            for (Method method : methods) {
                checkExecutableSignature(iface.getName() + "#" + method.getName(), method.getGenericReturnType(),
                        method.getGenericParameterTypes(), method.getGenericExceptionTypes(),
                        method.getTypeParameters(), violations);
            }
        }
        assertNoViolations("Interface method signature boundary", violations);
    }

    @Test
    public void readerDomainValueTypesExposeOnlyBoundarySafePublicTypes() throws Exception {
        List<Class<?>> valueTypes = new ArrayList<>();
        for (Class<?> type : scanDomainSources().allTypes.values()) {
            if (!type.isInterface() && !isImplementationType(type)) valueTypes.add(type);
        }
        assertFalse(valueTypes.isEmpty());

        List<String> violations = new ArrayList<>();
        for (Class<?> type : valueTypes) {
            String owner = type.getName();
            collectTypeViolations(type.getGenericSuperclass(), owner + " superclass",
                    violations, new HashSet<Type>());
            for (Type superInterface : type.getGenericInterfaces()) {
                collectTypeViolations(superInterface, owner + " super-interface",
                        violations, new HashSet<Type>());
            }
            for (TypeVariable<?> variable : type.getTypeParameters()) {
                collectTypeViolations(variable, owner + " type parameter " + variable.getName(),
                        violations, new HashSet<Type>());
            }

            for (Field field : type.getDeclaredFields()) {
                if (field.isSynthetic() || !Modifier.isPublic(field.getModifiers())) continue;
                collectTypeViolations(field.getGenericType(), owner + "." + field.getName() + " public field",
                        violations, new HashSet<Type>());
            }

            Constructor<?>[] constructors = type.getConstructors();
            Arrays.sort(constructors, Comparator.comparing(Constructor::toGenericString));
            for (Constructor<?> constructor : constructors) {
                checkExecutableSignature(owner + " constructor", Void.TYPE,
                        constructor.getGenericParameterTypes(), constructor.getGenericExceptionTypes(),
                        constructor.getTypeParameters(), violations);
            }

            Method[] methods = type.getDeclaredMethods();
            Arrays.sort(methods, Comparator.comparing(Method::getName).thenComparing(Method::toGenericString));
            for (Method method : methods) {
                if (method.isSynthetic() || !Modifier.isPublic(method.getModifiers())) continue;
                checkExecutableSignature(owner + "#" + method.getName(), method.getGenericReturnType(),
                        method.getGenericParameterTypes(), method.getGenericExceptionTypes(),
                        method.getTypeParameters(), violations);
            }
        }
        assertNoViolations("Domain value type public API boundary", violations);
    }

    private static void checkExecutableSignature(
            String label,
            Type returnType,
            Type[] parameterTypes,
            Type[] exceptionTypes,
            TypeVariable<?>[] typeParameters,
            List<String> violations) {
        collectTypeViolations(returnType, label + " return type", violations, new HashSet<Type>());
        for (int i = 0; i < parameterTypes.length; i++) {
            collectTypeViolations(parameterTypes[i], label + " parameter[" + i + "]",
                    violations, new HashSet<Type>());
        }
        for (int i = 0; i < exceptionTypes.length; i++) {
            collectTypeViolations(exceptionTypes[i], label + " exception[" + i + "]",
                    violations, new HashSet<Type>());
        }
        for (TypeVariable<?> variable : typeParameters) {
            collectTypeViolations(variable, label + " type parameter " + variable.getName(),
                    violations, new HashSet<Type>());
        }
    }

    private static void collectTypeViolations(
            Type type, String location, List<String> violations, Set<Type> recursionStack) {
        if (type == null || !recursionStack.add(type)) return;
        try {
            if (type instanceof Class<?>) {
                Class<?> clazz = (Class<?>) type;
                if (clazz.isArray()) {
                    collectTypeViolations(clazz.getComponentType(), location + " array element",
                            violations, recursionStack);
                    return;
                }
                if (clazz.isPrimitive()) return;

                String name = clazz.getName();
                String simpleName = clazz.getSimpleName();
                if (simpleName.endsWith("Impl")) {
                    violations.add(location + " exposes concrete *Impl type " + name);
                }
                if (isForbiddenClassName(name)) {
                    violations.add(location + " uses forbidden type " + name);
                }
                return;
            }

            if (type instanceof ParameterizedType) {
                ParameterizedType parameterized = (ParameterizedType) type;
                collectTypeViolations(parameterized.getOwnerType(), location + " owner type",
                        violations, recursionStack);
                collectTypeViolations(parameterized.getRawType(), location + " raw type",
                        violations, recursionStack);
                Type[] arguments = parameterized.getActualTypeArguments();
                for (int i = 0; i < arguments.length; i++) {
                    collectTypeViolations(arguments[i], location + " generic argument[" + i + "]",
                            violations, recursionStack);
                }
                return;
            }

            if (type instanceof GenericArrayType) {
                collectTypeViolations(((GenericArrayType) type).getGenericComponentType(),
                        location + " generic array element", violations, recursionStack);
                return;
            }

            if (type instanceof TypeVariable<?>) {
                for (Type bound : ((TypeVariable<?>) type).getBounds()) {
                    collectTypeViolations(bound, location + " type-variable bound",
                            violations, recursionStack);
                }
                return;
            }

            if (type instanceof WildcardType) {
                WildcardType wildcard = (WildcardType) type;
                for (Type bound : wildcard.getUpperBounds()) {
                    collectTypeViolations(bound, location + " wildcard upper bound",
                            violations, recursionStack);
                }
                for (Type bound : wildcard.getLowerBounds()) {
                    collectTypeViolations(bound, location + " wildcard lower bound",
                            violations, recursionStack);
                }
            }
        } finally {
            recursionStack.remove(type);
        }
    }

    private static boolean isForbiddenClassName(String name) {
        if (ALLOWED_PAGE_BITMAP_NAME.equals(name)) return false;
        if (FORBIDDEN_ANDROID_TYPE_NAMES.contains(name)) return true;
        for (String prefix : FORBIDDEN_PROJECT_PACKAGE_PREFIXES) {
            if (name.startsWith(prefix)) return true;
        }
        for (String prefix : FORBIDDEN_ANDROID_PACKAGE_PREFIXES) {
            if (name.startsWith(prefix)) return true;
        }
        return false;
    }

    private static DomainScan scanDomainSources() throws Exception {
        Path sourceRoot = findReaderSourceDir();
        Path javaRoot = findJavaSourceRoot();
        ClassLoader loader = ReaderDomainPortPurityTest.class.getClassLoader();

        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(sourceRoot)) {
            javaFiles = walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".java"))
                    .sorted(Comparator.comparing(Path::toString))
                    .collect(Collectors.toList());
        }

        DomainScan scan = new DomainScan();
        for (Path javaFile : javaFiles) {
            Path relative = javaRoot.relativize(javaFile);
            String relativeName = relative.toString()
                    .replace(File.separatorChar, '.')
                    .replace('/', '.');
            String fqcn = relativeName.substring(0, relativeName.length() - ".java".length());
            Class<?> topLevel = Class.forName(fqcn, false, loader);
            assertEquals("Source package does not match domain/reader package for " + javaFile,
                    fqcn, topLevel.getName());
            scan.sourceTopLevel.put(fqcn, topLevel);
            addTypeAndNestedTypes(topLevel, scan.allTypes);
        }
        return scan;
    }

    private static void addTypeAndNestedTypes(Class<?> type, Map<String, Class<?>> into) {
        if (type.isSynthetic() || type.isAnonymousClass() || type.isLocalClass()) return;
        Package pkg = type.getPackage();
        if (pkg == null || (!pkg.getName().equals(DOMAIN_PACKAGE)
                && !pkg.getName().startsWith(DOMAIN_PACKAGE + "."))) {
            return;
        }
        into.put(type.getName(), type);
        Class<?>[] declared = type.getDeclaredClasses();
        Arrays.sort(declared, Comparator.comparing(Class::getName));
        for (Class<?> nested : declared) {
            addTypeAndNestedTypes(nested, into);
        }
    }

    private static List<Class<?>> discoveredInterfaces() throws Exception {
        List<Class<?>> interfaces = new ArrayList<>();
        for (Class<?> type : scanDomainSources().allTypes.values()) {
            if (type.isInterface()) interfaces.add(type);
        }
        interfaces.sort(Comparator.comparing(Class::getName));
        return interfaces;
    }

    private static List<Class<?>> interfaceCandidates() throws Exception {
        Set<Class<?>> candidates = new TreeSet<>(Comparator.comparing(Class::getName));
        candidates.addAll(Arrays.asList(KNOWN_PORT_INTERFACES));
        candidates.addAll(discoveredInterfaces());
        return new ArrayList<>(candidates);
    }

    private static boolean isImplementationType(Class<?> type) {
        for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
            if (current.getSimpleName().endsWith("Impl")) return true;
        }
        return false;
    }

    private static Path findReaderSourceDir() {
        return findJavaSourceRoot().resolve(DOMAIN_PACKAGE.replace('.', '/'));
    }

    private static Path findJavaSourceRoot() {
        Path start = Paths.get(System.getProperty("user.dir")).toAbsolutePath();
        for (Path dir = start; dir != null; dir = dir.getParent()) {
            for (String relative : List.of("src/main/java", "app/src/main/java", "mp-core/src/main/java")) {
                Path candidate = dir.resolve(relative);
                if (Files.isDirectory(candidate.resolve(DOMAIN_PACKAGE.replace('.', '/')))) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("Cannot locate app/src/main/java from working directory "
                + start);
    }

    private static Set<Class<?>> uniqueClassSet(Class<?>[] types, String label) {
        Set<Class<?>> set = new LinkedHashSet<>(Arrays.asList(types));
        assertEquals("Duplicate entries in explicit " + label + " array", types.length, set.size());
        return set;
    }

    private static int intersectionSize(Set<Class<?>> left, Set<Class<?>> right) {
        Set<Class<?>> copy = new HashSet<>(left);
        copy.retainAll(right);
        return copy.size();
    }

    private static void assertClassSetEquals(
            String message, Class<?>[] expected, Set<Class<?>> actual) {
        Set<String> expectedNames = new TreeSet<>();
        for (Class<?> type : expected) expectedNames.add(type.getName());
        Set<String> actualNames = new TreeSet<>();
        for (Class<?> type : actual) actualNames.add(type.getName());

        Set<String> omitted = new TreeSet<>(actualNames);
        omitted.removeAll(expectedNames);
        Set<String> stale = new TreeSet<>(expectedNames);
        stale.removeAll(actualNames);
        assertTrue(message + "\n  Omitted from explicit catalog: " + omitted
                + "\n  Listed explicitly but not found in scan: " + stale,
                omitted.isEmpty() && stale.isEmpty());
    }

    private static void assertNoViolations(String heading, List<String> violations) {
        assertTrue(heading + " failed with " + violations.size() + " violation(s):\n  "
                + String.join("\n  ", violations), violations.isEmpty());
    }
}
