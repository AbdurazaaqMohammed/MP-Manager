package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.util.io.SafFs;


import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/**
 * A Storage Access Framework document presented as a {@link File}, so a
 * provider's tree can be listed in a pane exactly like a directory on disk.
 *
 * <p>This mirrors what {@code ShizukuFile} and {@code FTPFileWrapper} do: the
 * pane, its breadcrumb and its navigation all speak {@code File}, so a remote
 * or provider-backed location only has to answer the questions a {@code File}
 * answers — name, type, size, mtime, children — and navigation works.</p>
 *
 * <p>The path is synthetic but self-describing
 * ({@code saf:<authority>/<tree>/<docId>}), so it survives history entries,
 * scroll-position keys and the last-folder preference, and
 * {@link SafFs#wrap(File)} can rebuild the object from the path alone.</p>
 *
 * <p>What a {@code File} cannot do is open a stream by path, so content
 * operations are explicit: {@link SafFs#openInput}, {@link SafFs#copyTo} and
 * friends. The pane's SAF adapter uses those; the plain on-disk code paths are
 * never handed a {@code SafFile}.</p>
 */
public class SafFile extends File {

    private final String authority;
    /** Tree URI this document was reached through, or null for a bare provider root. */
    private final String treeUri;
    private final String docId;
    private final String name;
    private final String mimeType;
    private final long size;
    private final long modified;
    private final boolean directory;
    private final boolean writable;

    SafFile(String authority, String treeUri, String docId, String name, String mimeType,
            long size, long modified, boolean directory, boolean writable) {
        super(SafFs.pathFor(authority, treeUri, docId));
        this.authority = authority;
        this.treeUri = treeUri;
        this.docId = docId;
        this.name = name;
        this.mimeType = mimeType;
        this.size = size;
        this.modified = modified;
        this.directory = directory;
        this.writable = writable;
    }

    public String getAuthority() {
        return authority;
    }

    public String getDocId() {
        return docId;
    }

    public String getMimeType() {
        return mimeType;
    }

    /**
     * Human-readable location for the pane header: the document id when the
     * provider uses path-shaped ids (the injected one does), otherwise the
     * authority plus id.
     */
    public String getDisplayPath() {
        if (docId != null && docId.startsWith("/")) return docId;
        // Tree-granted providers whose ids are not bare paths (e.g. Termux
        // hands out absolute paths through a tree): show the granted tree's
        // own document path plus the relative id, decoded - never the
        // percent-encoded synthetic path.
        String treePath = treeDisplayPath(treeUri);
        if (docId != null && treePath != null) {
            if (docId.startsWith(treePath + "/") || docId.equals(treePath)) return docId;
            if (docId.startsWith("/")) return docId;
            return treePath + "/" + docId;
        }
        return authority + ":" + (docId == null ? "" : docId);
    }

    /** Absolute path carried by a tree URI whose document id is path-shaped, or null. */
    private static String treeDisplayPath(String treeUri) {
        if (treeUri == null) return null;
        try {
            String treeId = DocumentsContract.getTreeDocumentId(Uri.parse(treeUri));
            return treeId != null && treeId.startsWith("/") ? treeId : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Display form of a file's location for UI text (history rows, search
     * result subtitles, headers): decoded document path for SAF documents,
     * the raw path for everything else. Never show a {@link SafFile}'s
     * synthetic {@code saf:...} path - it is an internal encoding full of
     * percent escapes, not something a user can read or reuse.
     */
    public static String displayPathOf(File file) {
        if (file instanceof SafFile) return ((SafFile) file).getDisplayPath();
        return file == null ? null : file.getPath();
    }

    /** Content URI for this document, usable with {@link android.content.ContentResolver}. */
    public Uri getDocumentUri() {
        return SafFs.documentUri(this);
    }

    @Override
    public String getName() {
        if (name != null && name.length() > 0) return name;
        return super.getName();
    }

    /**
     * The synthetic path is not absolute in {@link File}'s terms (it does not
     * start with "/"), so the default implementation would resolve it against
     * the process working directory and destroy the {@code saf:} prefix every
     * {@link SafFs#isSafPath} check relies on. The path is already exactly what
     * every wrapper-based caller should see, so return it unchanged.
     */
    @Override
    public String getAbsolutePath() {
        return getPath();
    }

    @Override
    public String getCanonicalPath() {
        return getPath();
    }

    @Override
    public boolean isDirectory() {
        return directory;
    }

    @Override
    public boolean isFile() {
        return !directory;
    }

    @Override
    public boolean exists() {
        return true;
    }

    @Override
    public long length() {
        return size;
    }

    @Override
    public long lastModified() {
        return modified;
    }

    @Override
    public boolean canRead() {
        return true;
    }

    @Override
    public boolean canWrite() {
        return writable;
    }

    @Override
    public boolean isHidden() {
        return false;
    }

    @Override
    public File[] listFiles() {
        List<SafFile> children = SafFs.children(this);
        return children == null ? null : children.toArray(new SafFile[0]);
    }

    /**
     * Parent within the same location. SAF has no "parent" query, so a
     * path-shaped document id (what our injected provider uses) is trimmed;
     * anything opaque jumps to the location's root instead of guessing wrong.
     */
    @Override
    public File getParentFile() {
        return SafFs.parentOf(this);
    }

    @Override
    public boolean delete() {
        return SafFs.delete(this);
    }

    @Override
    public boolean renameTo(File dest) {
        if (dest == null || dest.getName() == null || dest.getName().isEmpty()) return false;
        File destParent = dest.getParentFile();
        if (destParent instanceof SafFile safParent
                && getParentFile() != null
                && !destParent.getPath().equals(getParentFile().getPath())) {
            // a provider rename cannot move a document between directories,
            // so this used to rename in place and report success while the
            // document stayed in the source folder; move by streaming a copy
            // into the destination directory and deleting the source
            try {
                SafFs.copySafToSaf(this, safParent, null);
                return SafFs.delete(this);
            } catch (IOException e) {
                return false;
            }
        }
        return SafFs.rename(this, dest.getName());
    }

    @Override
    public boolean mkdir() {
        File parent = getParentFile();
        return parent instanceof SafFile && SafFs.createDirectory((SafFile) parent, getName());
    }

    @Override
    public boolean mkdirs() {
        return mkdir();
    }

    public InputStream openInput() throws IOException {
        return SafFs.openInput(this);
    }

    public OutputStream openOutput() throws IOException {
        return SafFs.openOutput(this);
    }

    @Override
    public String toString() {
        return getName();
    }
}
