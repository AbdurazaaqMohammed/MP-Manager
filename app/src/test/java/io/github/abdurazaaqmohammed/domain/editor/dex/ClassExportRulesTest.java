package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import io.github.abdu.domain.editor.dex.ClassExportRules;

public class ClassExportRulesTest {
    @Test public void descriptorUsesSimpleName() {
        assertEquals("Foo.smali", ClassExportRules.defaultInstance.fileName("Lcom/example/Foo;", null, null, ".smali"));
    }
    @Test public void methodNameCannotEscapeDirectory() {
        assertEquals("Foo.__init_.java", ClassExportRules.defaultInstance.fileName("Foo.java", null, "/<init>", ".java"));
    }
    @Test public void missingNameUsesFallback() {
        assertEquals("class.java", ClassExportRules.defaultInstance.fileName(null, null, null, ".java"));
    }
}
