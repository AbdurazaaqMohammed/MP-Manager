package io.github.abdurazaaqmohammed.domain.editor;
import io.github.abdurazaaqmohammed.domain.editor.EditorModeRules;

import org.junit.Assert;
import org.junit.Test;

/**
 * Tests for {@link EditorModeRules} covering every switch-case branch
 * in {@code detectScope} and both branches of {@code usesHashComment}.
 */
public class EditorModeRulesTest {

    // ====== detectScope — one test per switch case ======

    @Test public void xml() {
        Assert.assertEquals("text.xml", EditorModeRules.detectScope("res/layout/main.xml"));
    }
    @Test public void axml() {
        Assert.assertEquals("text.xml", EditorModeRules.detectScope("AndroidManifest.axml"));
    }
    @Test public void apkManifest() {
        Assert.assertEquals("text.xml", EditorModeRules.detectScope("AndroidManifest.apk_manifest"));
    }
    @Test public void java() {
        Assert.assertEquals("source.java", EditorModeRules.detectScope("MainActivity.java"));
    }
    @Test public void classFile() {
        Assert.assertEquals("source.java", EditorModeRules.detectScope("R.class"));
    }
    @Test public void kotlin() {
        Assert.assertEquals("source.java", EditorModeRules.detectScope("Main.kt"));
    }
    @Test public void kotlinScript() {
        Assert.assertEquals("source.java", EditorModeRules.detectScope("build.gradle.kts"));
    }
    @Test public void groovy() {
        Assert.assertEquals("source.java", EditorModeRules.detectScope("App.groovy"));
        Assert.assertEquals(null, EditorModeRules.detectScope("build.gradle"));
    }
    @Test public void scala() {
        Assert.assertEquals("source.java", EditorModeRules.detectScope("App.scala"));
    }
    @Test public void smali() {
        Assert.assertEquals("source.smali", EditorModeRules.detectScope("MainActivity.smali"));
    }
    @Test public void c() {
        Assert.assertEquals("source.c", EditorModeRules.detectScope("main.c"));
    }
    @Test public void header() {
        Assert.assertEquals("source.c", EditorModeRules.detectScope("config.h"));
    }
    @Test public void cpp() {
        Assert.assertEquals("source.cpp", EditorModeRules.detectScope("Engine.cpp"));
    }
    @Test public void cc() {
        Assert.assertEquals("source.cpp", EditorModeRules.detectScope("main.cc"));
    }
    @Test public void cxx() {
        Assert.assertEquals("source.cpp", EditorModeRules.detectScope("app.cxx"));
    }
    @Test public void hpp() {
        Assert.assertEquals("source.cpp", EditorModeRules.detectScope("util.hpp"));
    }
    @Test public void py() {
        Assert.assertEquals("source.python", EditorModeRules.detectScope("script.py"));
    }
    @Test public void pyw() {
        Assert.assertEquals("source.python", EditorModeRules.detectScope("gui.pyw"));
    }
    @Test public void lua() {
        Assert.assertEquals("source.lua", EditorModeRules.detectScope("init.lua"));
    }
    @Test public void js() {
        Assert.assertEquals("source.js", EditorModeRules.detectScope("app.js"));
    }
    @Test public void mjs() {
        Assert.assertEquals("source.js", EditorModeRules.detectScope("mod.mjs"));
    }
    @Test public void cjs() {
        Assert.assertEquals("source.js", EditorModeRules.detectScope("index.cjs"));
    }
    @Test public void jsx() {
        Assert.assertEquals("source.js", EditorModeRules.detectScope("App.jsx"));
    }
    @Test public void ts() {
        Assert.assertEquals("source.js", EditorModeRules.detectScope("app.ts"));
    }
    @Test public void tsx() {
        Assert.assertEquals("source.js", EditorModeRules.detectScope("page.tsx"));
    }
    @Test public void html() {
        Assert.assertEquals("text.html.basic", EditorModeRules.detectScope("index.html"));
    }
    @Test public void htm() {
        Assert.assertEquals("text.html.basic", EditorModeRules.detectScope("about.htm"));
    }
    @Test public void xhtml() {
        Assert.assertEquals("text.html.basic", EditorModeRules.detectScope("page.xhtml"));
    }
    @Test public void vue() {
        Assert.assertEquals("text.html.basic", EditorModeRules.detectScope("App.vue"));
    }
    @Test public void svelte() {
        Assert.assertEquals("text.html.basic", EditorModeRules.detectScope("Home.svelte"));
    }
    @Test public void css() {
        Assert.assertEquals("source.css", EditorModeRules.detectScope("styles.css"));
    }
    @Test public void scss() {
        Assert.assertEquals("source.css", EditorModeRules.detectScope("theme.scss"));
    }
    @Test public void sass() {
        Assert.assertEquals("source.css", EditorModeRules.detectScope("layout.sass"));
    }
    @Test public void less() {
        Assert.assertEquals("source.css", EditorModeRules.detectScope("vars.less"));
    }
    @Test public void md() {
        Assert.assertEquals("text.html.markdown", EditorModeRules.detectScope("README.md"));
    }
    @Test public void markdown() {
        Assert.assertEquals("text.html.markdown", EditorModeRules.detectScope("notes.markdown"));
    }
    @Test public void json() {
        Assert.assertEquals("source.json", EditorModeRules.detectScope("package.json"));
    }
    @Test public void har() {
        Assert.assertEquals("source.json", EditorModeRules.detectScope("trace.har"));
    }
    @Test public void geojson() {
        Assert.assertEquals("source.json", EditorModeRules.detectScope("map.geojson"));
    }
    @Test public void rust() {
        Assert.assertEquals("source.rust", EditorModeRules.detectScope("lib.rs"));
    }
    @Test public void shell() {
        Assert.assertEquals("source.shell", EditorModeRules.detectScope("deploy.sh"));
    }
    @Test public void bash() {
        Assert.assertEquals("source.shell", EditorModeRules.detectScope("build.bash"));
    }
    @Test public void zsh() {
        Assert.assertEquals("source.shell", EditorModeRules.detectScope("zshrc.zsh"));
    }
    @Test public void properties() {
        Assert.assertEquals("source.prop", EditorModeRules.detectScope("app.properties"));
    }
    @Test public void ini() {
        Assert.assertEquals("source.prop", EditorModeRules.detectScope("config.ini"));
    }
    @Test public void conf() {
        Assert.assertEquals("source.prop", EditorModeRules.detectScope("nginx.conf"));
    }
    @Test public void env() {
        Assert.assertEquals("source.prop", EditorModeRules.detectScope(".env"));
    }
    @Test public void toml() {
        Assert.assertEquals("source.prop", EditorModeRules.detectScope("Cargo.toml"));
    }

    // ====== detectScope — null, missing ext, path edge cases ======

    @Test public void nullName() {
        Assert.assertNull(EditorModeRules.detectScope(null));
    }
    @Test public void noDot() {
        Assert.assertNull(EditorModeRules.detectScope("Makefile"));
    }
    @Test public void trailingDot() {
        Assert.assertNull(EditorModeRules.detectScope("file."));
    }
    @Test public void parenthesesStripped() {
        // L3130-3133: strip trailing (… pairs
        Assert.assertEquals("source.java", EditorModeRules.detectScope("Main.java(1)"));
    }
    @Test public void queryStipped() {
        Assert.assertEquals("text.html.basic", EditorModeRules.detectScope("page.html?v=2"));
    }
    @Test public void defaultFallsThrough() {
        Assert.assertNull(EditorModeRules.detectScope("unknown.xyz"));
    }

    // ====== usesHashComment ======

    @Test public void hashComment_py() {
        Assert.assertTrue(EditorModeRules.usesHashComment("script.py"));
    }
    @Test public void hashComment_sh() {
        Assert.assertTrue(EditorModeRules.usesHashComment("deploy.sh"));
    }
    @Test public void hashComment_smali() {
        Assert.assertTrue(EditorModeRules.usesHashComment("Main.smali"));
    }
    @Test public void hashComment_properties() {
        Assert.assertTrue(EditorModeRules.usesHashComment("app.properties"));
    }
    @Test public void hashComment_prop() {
        Assert.assertTrue(EditorModeRules.usesHashComment("config.prop"));
    }
    @Test public void hashComment_conf() {
        Assert.assertTrue(EditorModeRules.usesHashComment("nginx.conf"));
    }
    @Test public void hashComment_ini() {
        Assert.assertTrue(EditorModeRules.usesHashComment("setup.ini"));
    }
    @Test public void hashComment_yaml() {
        Assert.assertTrue(EditorModeRules.usesHashComment("ci.yaml"));
    }
    @Test public void hashComment_yml() {
        Assert.assertTrue(EditorModeRules.usesHashComment("docker-compose.yml"));
    }
    @Test public void noHashComment_java() {
        Assert.assertFalse(EditorModeRules.usesHashComment("Main.java"));
    }
    @Test public void noHashComment_js() {
        Assert.assertFalse(EditorModeRules.usesHashComment("app.js"));
    }
    @Test public void nullFileName() {
        Assert.assertFalse(EditorModeRules.usesHashComment(null));
    }
}
