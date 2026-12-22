package io.github.abdurazaaqmohammed.re.dart;

/**
 * One resolved function entry from a Dart AOT snapshot.
 */
public final class DartFunctionInfo {
    public String scope;              // "iso" or "vm"
    public long va;                   // virtual address in libapp.so
    public long size;                 // instruction size in bytes
    public int codeRef;
    public int funcRef;
    public int codeIndex;             // 1-based instructions table code index, or -1
    public int kind;                  // Dart Function::Kind, or -1 for stubs/non-functions
    public String rawName;            // raw leaf name
    public String ownerName;          // raw owner class name
    public String displayName;        // normalized display name (or sub_<hex> when unnamed)
    public String libraryUri;         // library URI (e.g. dart:core), or "" when unnamed
    public boolean isAnonymous;       // true for Unnamed bucket (empty name/library)
    public boolean isAnonymousClosure;// true for Anonymous closures filter predicate
    public boolean isClosure;
}
