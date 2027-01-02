package io.github.abdurazaaqmohammed.domain.editor;
import io.github.abdu.domain.editor.EditorModeRules;

import org.junit.Assert;
import org.junit.Test;
import io.github.abdu.ui.main.MainActivity;

/**
 * Tests for {@link EditorModeRules} covering every switch-case branch
 * in {@code detectScope} and both branches of {@code usesHashComment}.
 */
public class EditorModeRulesTest {

    // ====== detectScope — one test per switch case ======

    @Test public void xml() {
        Assert.assertEquals("text.xml", EditorModeRules.defaultInstance.detectScope("res/layout/main.xml"));
    }
    @Test public void axml() {
        Assert.assertEquals("text.xml", EditorModeRules.defaultInstance.detectScope("AndroidManifest.axml"));
    }
    @Test public void apkManifest() {
        Assert.assertEquals("text.xml", EditorModeRules.defaultInstance.detectScope("AndroidManifest.apk_manifest"));
    }
    @Test public void java() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("MainActivity.java"));
    }
    @Test public void classFile() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("R.class"));
    }
    @Test public void kotlin() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("Main.kt"));
    }
    @Test public void kotlinScript() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("build.gradle.kts"));
    }
    @Test public void groovy() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("App.groovy"));
        Assert.assertEquals(null, EditorModeRules.defaultInstance.detectScope("build.gradle"));
    }
    @Test public void scala() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("App.scala"));
    }
    @Test public void cs() {
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("Program.cs"));
    }
    @Test public void smali() {
        Assert.assertEquals("source.smali", EditorModeRules.defaultInstance.detectScope("MainActivity.smali"));
    }
    @Test public void c() {
        Assert.assertEquals("source.c", EditorModeRules.defaultInstance.detectScope("main.c"));
    }
    @Test public void header() {
        Assert.assertEquals("source.c", EditorModeRules.defaultInstance.detectScope("config.h"));
    }
    @Test public void cpp() {
        Assert.assertEquals("source.cpp", EditorModeRules.defaultInstance.detectScope("Engine.cpp"));
    }
    @Test public void cc() {
        Assert.assertEquals("source.cpp", EditorModeRules.defaultInstance.detectScope("main.cc"));
    }
    @Test public void cxx() {
        Assert.assertEquals("source.cpp", EditorModeRules.defaultInstance.detectScope("app.cxx"));
    }
    @Test public void hpp() {
        Assert.assertEquals("source.cpp", EditorModeRules.defaultInstance.detectScope("util.hpp"));
    }
    @Test public void py() {
        Assert.assertEquals("source.python", EditorModeRules.defaultInstance.detectScope("script.py"));
    }
    @Test public void pyw() {
        Assert.assertEquals("source.python", EditorModeRules.defaultInstance.detectScope("gui.pyw"));
    }
    @Test public void lua() {
        Assert.assertEquals("source.lua", EditorModeRules.defaultInstance.detectScope("init.lua"));
    }
    @Test public void js() {
        Assert.assertEquals("source.js", EditorModeRules.defaultInstance.detectScope("app.js"));
    }
    @Test public void mjs() {
        Assert.assertEquals("source.js", EditorModeRules.defaultInstance.detectScope("mod.mjs"));
    }
    @Test public void cjs() {
        Assert.assertEquals("source.js", EditorModeRules.defaultInstance.detectScope("index.cjs"));
    }
    @Test public void jsx() {
        Assert.assertEquals("source.js", EditorModeRules.defaultInstance.detectScope("App.jsx"));
    }
    @Test public void ts() {
        Assert.assertEquals("source.js", EditorModeRules.defaultInstance.detectScope("app.ts"));
    }
    @Test public void tsx() {
        Assert.assertEquals("source.js", EditorModeRules.defaultInstance.detectScope("page.tsx"));
    }
    @Test public void html() {
        Assert.assertEquals("text.html.basic", EditorModeRules.defaultInstance.detectScope("index.html"));
    }
    @Test public void htm() {
        Assert.assertEquals("text.html.basic", EditorModeRules.defaultInstance.detectScope("about.htm"));
    }
    @Test public void xhtml() {
        Assert.assertEquals("text.html.basic", EditorModeRules.defaultInstance.detectScope("page.xhtml"));
    }
    @Test public void vue() {
        Assert.assertEquals("text.html.basic", EditorModeRules.defaultInstance.detectScope("App.vue"));
    }
    @Test public void svelte() {
        Assert.assertEquals("text.html.basic", EditorModeRules.defaultInstance.detectScope("Home.svelte"));
    }
    @Test public void css() {
        Assert.assertEquals("source.css", EditorModeRules.defaultInstance.detectScope("styles.css"));
    }
    @Test public void scss() {
        Assert.assertEquals("source.css", EditorModeRules.defaultInstance.detectScope("theme.scss"));
    }
    @Test public void sass() {
        Assert.assertEquals("source.css", EditorModeRules.defaultInstance.detectScope("layout.sass"));
    }
    @Test public void less() {
        Assert.assertEquals("source.css", EditorModeRules.defaultInstance.detectScope("vars.less"));
    }
    @Test public void md() {
        Assert.assertEquals("text.html.markdown", EditorModeRules.defaultInstance.detectScope("README.md"));
    }
    @Test public void markdown() {
        Assert.assertEquals("text.html.markdown", EditorModeRules.defaultInstance.detectScope("notes.markdown"));
    }
    @Test public void json() {
        Assert.assertEquals("source.json", EditorModeRules.defaultInstance.detectScope("package.json"));
    }
    @Test public void har() {
        Assert.assertEquals("source.json", EditorModeRules.defaultInstance.detectScope("trace.har"));
    }
    @Test public void geojson() {
        Assert.assertEquals("source.json", EditorModeRules.defaultInstance.detectScope("map.geojson"));
    }
    @Test public void rust() {
        Assert.assertEquals("source.rust", EditorModeRules.defaultInstance.detectScope("lib.rs"));
    }
    @Test public void shell() {
        Assert.assertEquals("source.shell", EditorModeRules.defaultInstance.detectScope("deploy.sh"));
    }
    @Test public void bash() {
        Assert.assertEquals("source.shell", EditorModeRules.defaultInstance.detectScope("build.bash"));
    }
    @Test public void zsh() {
        Assert.assertEquals("source.shell", EditorModeRules.defaultInstance.detectScope("zshrc.zsh"));
    }
    @Test public void properties() {
        Assert.assertEquals("source.prop", EditorModeRules.defaultInstance.detectScope("app.properties"));
    }
    @Test public void ini() {
        Assert.assertEquals("source.prop", EditorModeRules.defaultInstance.detectScope("config.ini"));
    }
    @Test public void conf() {
        Assert.assertEquals("source.prop", EditorModeRules.defaultInstance.detectScope("nginx.conf"));
    }
    @Test public void env() {
        Assert.assertEquals("source.prop", EditorModeRules.defaultInstance.detectScope(".env"));
    }
    @Test public void toml() {
        Assert.assertEquals("source.prop", EditorModeRules.defaultInstance.detectScope("Cargo.toml"));
    }

    // ====== detectScope — null, missing ext, path edge cases ======

    @Test public void nullName() {
        Assert.assertNull(EditorModeRules.defaultInstance.detectScope(null));
    }
    @Test public void noDot() {
        Assert.assertNull(EditorModeRules.defaultInstance.detectScope("Makefile"));
    }
    @Test public void trailingDot() {
        Assert.assertNull(EditorModeRules.defaultInstance.detectScope("file."));
    }
    @Test public void parenthesesStripped() {
        // L3130-3133: strip trailing (… pairs
        Assert.assertEquals("source.java", EditorModeRules.defaultInstance.detectScope("Main.java(1)"));
    }
    @Test public void queryStipped() {
        Assert.assertEquals("text.html.basic", EditorModeRules.defaultInstance.detectScope("page.html?v=2"));
    }
    @Test public void defaultFallsThrough() {
        Assert.assertNull(EditorModeRules.defaultInstance.detectScope("unknown.xyz"));
    }

    // ====== usesHashComment ======

    @Test public void hashComment_py() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("script.py"));
    }
    @Test public void hashComment_sh() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("deploy.sh"));
    }
    @Test public void hashComment_smali() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("Main.smali"));
    }
    @Test public void hashComment_properties() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("app.properties"));
    }
    @Test public void hashComment_prop() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("config.prop"));
    }
    @Test public void hashComment_conf() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("nginx.conf"));
    }
    @Test public void hashComment_ini() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("setup.ini"));
    }
    @Test public void hashComment_yaml() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("ci.yaml"));
    }
    @Test public void hashComment_yml() {
        Assert.assertTrue(EditorModeRules.defaultInstance.usesHashComment("docker-compose.yml"));
    }
    @Test public void noHashComment_java() {
        Assert.assertFalse(EditorModeRules.defaultInstance.usesHashComment("Main.java"));
    }
    @Test public void noHashComment_js() {
        Assert.assertFalse(EditorModeRules.defaultInstance.usesHashComment("app.js"));
    }
    @Test public void nullFileName() {
        Assert.assertFalse(EditorModeRules.defaultInstance.usesHashComment(null));
    }
}
