package io.github.abdurazaaqmohammed.domain.editor.arsc;

import com.reandroid.arsc.chunk.PackageBlock;
import com.reandroid.arsc.chunk.TableBlock;
import com.reandroid.arsc.chunk.TypeBlock;
import com.reandroid.arsc.container.SpecTypePair;
import com.reandroid.arsc.model.ResourceEntry;
import com.reandroid.arsc.value.Entry;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Domain-facing port for the ARSC data session engine. */
public interface ArscDataPort {

    TableBlock table();

    TextApplyResult applyTypeInfoText(SpecTypePair spec, String text) throws Exception;

    TextApplyResult applyTypeBlockText(TypeBlock tb, String text) throws Exception;

    File arscFile();

    File apkFile();

    String zipEntryPath();

    List<HistoryEntry> history();

    List<Node> buildTree();

    String entryDisplay(ResourceEntry re);

    String entryXml(ResourceEntry re);

    Entry defaultEntry(ResourceEntry re);

    List<ConfigValue> configValues(ResourceEntry re);

    boolean setEntryValue(Entry e, String newText);

    ResourceEntry addEntry(String pkgName, String type, String name);

    boolean deleteEntry(ResourceEntry re);

    int deleteType(String pkgName, String type);

    void pushHistory(String desc, Runnable revert);

    List<SearchHit> search(String query, String searchType, String pathFilter,
                           boolean searchSubfolders, boolean matchCase, boolean regex,
                           String[] SEARCH_TYPES);

    List<SimpleHit> searchSimple(String query, int kind);

    List<PoolString> poolStrings(String filter);

    boolean setPoolString(int index, String text);

    List<ResourceEntry> stringEntries(String query);

    File exportStringsXml(File dir) throws IOException;

    int importStringsXml(File xml) throws Exception;

    PackageBlock packageByName(String name);

    /** All packages of the loaded table, in file order. */
    Iterable<PackageBlock> packages();

    List<TypeBlock> configsOf(String pkgName, String typeName);

    ArscConfigOpResult copyTypeBlock(TypeBlock src, String rawTarget, boolean allowMerge);

    ArscConfigOpResult renameTypeBlock(TypeBlock tb, String rawTarget, boolean allowMerge);

    ArscConfigOpResult removeTypeBlock(TypeBlock tb);

    void save() throws IOException;

    File backup() throws IOException;

    void exportEntries(List<ResourceEntry> entries, File dir, String baseName) throws IOException;

    int importFromArsc(File other, String pkgName, String typeName) throws IOException;

    ResourceEntry findByHexId(String hex);

    class Node {
        public String label;
        public String key;
        public int depth;
        public boolean dir;
        public boolean expanded;
        public boolean checked;
        public Object tag;
        public Node parent;
        public final List<Node> children = new ArrayList<>();
    }

    class HistoryEntry {
        public final long time = System.currentTimeMillis();
        public final String desc;
        public final Runnable revert;

        public HistoryEntry(String desc, Runnable revert) {
            this.desc = desc;
            this.revert = revert;
        }
    }

    class ConfigValue {
        public final String qualifiers;
        public final Entry entry;
        public final String value;

        public ConfigValue(String qualifiers, Entry entry, String value) {
            this.qualifiers = qualifiers;
            this.entry = entry;
            this.value = value;
        }
    }

    class SearchHit {
        public ResourceEntry entry;
        public String line;
        public String detail;
        public Entry sample;
    }

    class SimpleHit {
        public ResourceEntry re;
        public Entry entry;
        public String value;
        public int resId;
    }

    class PoolString {
        public final int index;
        public final String text;

        public PoolString(int index, String text) {
            this.index = index;
            this.text = text;
        }
    }


    class TextApplyResult{
            public int updated;
            public int created;
            public int skippedComplex;
            public int invalid;
            public final List<String> badNames = new ArrayList<>();
        }

}
