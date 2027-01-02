package io.github.abdu.domain.viewer.web;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import io.github.abdu.domain.viewer.web.CodePreviewMapping.MappingResult;

import org.junit.Test;
import io.github.abdu.domain.viewer.web.CodePreviewMapping;
import io.github.abdu.domain.viewer.web.JsCursorMapper;

public class JsCursorMapperTest {

    @Test
    public void get_by_id_and_query_selector_all() {
        String js = "document.getElementById('main-btn')\n"
                + "document.querySelectorAll('.item, .card')";
        MappingResult id = JsCursorMapper.mapJsCursor(js, 10, 1);
        assertEquals(true, id.visualMappable);
        assertEquals(false, id.matchMultiple);
        assertEquals("#main-btn", id.cssSelector);
        assertEquals("#main-btn", id.displayLabel);
        assertEquals(CodePreviewMapping.SourceKind.JS, id.sourceKind);
        assertEquals(1, id.sourceLine1Based);
        MappingResult all = JsCursorMapper.mapJsCursor(js, 40, 2);
        assertEquals(true, all.visualMappable);
        assertEquals(true, all.matchMultiple);
        assertEquals(".item, .card", all.cssSelector);
        assertEquals(2, all.sourceLine1Based);
    }

    @Test
    public void class_list_and_function_fallback() {
        String js = "document.getElementsByClassName('a b')\n"
                + "function doWork() {\n  console.log('x');\n}";
        MappingResult cls = JsCursorMapper.mapJsCursor(js, 30, 1);
        assertEquals(".a.b", cls.cssSelector);
        assertEquals(true, cls.matchMultiple);
        MappingResult fb = JsCursorMapper.mapJsCursor(js, 60, 3);
        assertFalse(fb.visualMappable);
        assertEquals("", fb.cssSelector);
        assertEquals("doWork()", fb.displayLabel);
        assertEquals(3, fb.sourceLine1Based);
    }
}