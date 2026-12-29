package io.github.abdurazaaqmohammed.domain.editor.dex;

/**
 * Pure string conversion rules extracted from ClassTree.java.
 *
 * Each method takes only String (and boolean) parameters and returns String.
 * No android, ui, data, or feature imports. No side effects.
 *
 * Extracted method sources:
 *   descriptorToTypeName     — ClassTree.java lines 588,641,1114,1129
 *   typeNameToDescriptor     — ClassTree.java lines 651,1087,1182,1209,1280
 *   splitPathBySlash         — ClassTree.java lines 1852,1902,2134
 *   getSimpleNameFromPath    — ClassTree.java lines 2156-2157
 */
public final class ClassNameRules {

    public static final ClassNameRules defaultInstance = new ClassNameRules();

    private ClassNameRules() {
        // singleton via defaultInstance
    }

    // -----------------------------------------------------------------
    // descriptorToTypeName (original lines 588, 641, 1114, 1129)
    //
    // ClassTree uses: type.substring(1, type.length() - 1)
    // Strips leading 'L' and trailing ';' from a Dex type descriptor.
    // e.g. "Lcom/foo/Bar;" -> "com/foo/Bar"
    // -----------------------------------------------------------------

    /**
     * Convert a Dex class descriptor to a slash-separated type name.
     * Strips leading 'L' and trailing ';'.
     * Returns null when input is null.
     *
     * @param descriptor a descriptor like "Lcom/foo/Bar;" or a non-class type
     * @return stripped name like "com/foo/Bar", or null if input is null
     */
    public String descriptorToTypeName(String descriptor) {
        if (descriptor == null) {
            return null;
        }
        return descriptor.substring(1, descriptor.length() - 1);
    }

    // -----------------------------------------------------------------
    // typeNameToDescriptor (original lines 651, 1087, 1182, 1209, 1280)
    //
    // ClassTree uses: "L" + type + ";"
    // Wraps a slash-separated type name into a Dex class descriptor.
    // e.g. "com/foo/Bar" -> "Lcom/foo/Bar;"
    // -----------------------------------------------------------------

    /**
     * Convert a slash-separated type name to a Dex class descriptor.
     * Wraps with leading 'L' and trailing ';'.
     * Returns null when input is null.
     *
     * @param typeName a slash-separated name like "com/foo/Bar"
     * @return descriptor like "Lcom/foo/Bar;", or null if input is null
     */
    public String typeNameToDescriptor(String typeName) {
        if (typeName == null) {
            return null;
        }
        return "L" + typeName + ";";
    }

    // -----------------------------------------------------------------
    // splitPathBySlash (original lines 1852, 1902, 2134)
    //
    // ClassTree uses: type.split("/")
    // Splits a slash-separated class path into its components.
    // e.g. "com/foo/Bar" -> ["com", "foo", "Bar"]
    // -----------------------------------------------------------------

    /**
     * Split a slash-separated type name into path components.
     * Returns null when input is null.
     *
     * @param typeName a slash-separated name like "com/foo/Bar"
     * @return array of components, or null if input is null
     */
    public String[] splitPathBySlash(String typeName) {
        if (typeName == null) {
            return null;
        }
        return typeName.split("/");
    }

    // -----------------------------------------------------------------
    // getSimpleNameFromPath (original lines 2156-2157)
    //
    // ClassTree uses:
    //   int index = key.endsWith("/") ? key.lastIndexOf("/", key.length() - 2)
    //                                    : key.lastIndexOf("/");
    //   index != -1 ? key.substring(index + 1) : key
    // Extracts the simple class name from a full slash-separated path.
    // -----------------------------------------------------------------

    /**
     * Extract the simple class name from a slash-separated path.
     * Returns the whole string when no '/' is present.
     * Returns null when input is null.
     *
     * @param path a slash-separated name like "com/foo/Bar$Inner"
     * @return the simple name like "Bar$Inner", or null if input is null
     */
    public String getSimpleNameFromPath(String path) {
        if (path == null) {
            return null;
        }
        int index;
        if (path.endsWith("/")) {
            index = path.lastIndexOf("/", path.length() - 2);
        } else {
            index = path.lastIndexOf("/");
        }
        return index != -1 ? path.substring(index + 1) : path;
    }
}
