package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure name and package checks used by the smali import flow.
 * Every rule copies one check from DexEditorActivity. Line notes cite
 * that class. This class holds zero imports and no platform types.
 */
public final class SmaliImportRules {

    public static final SmaliImportRules defaultInstance = new SmaliImportRules();


    private SmaliImportRules() {
    }






    /**
     * Check that a type string looks like a descriptor.
     * Source: DexEditorActivity L5089.
     */
    public boolean isDexTypeDescriptor(String type) {
        return type != null && type.startsWith("L") && type.endsWith(";");
    }

}
