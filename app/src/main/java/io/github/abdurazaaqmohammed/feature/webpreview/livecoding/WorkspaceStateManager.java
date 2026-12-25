package io.github.abdurazaaqmohammed.feature.webpreview.livecoding;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

/**
 * Holds reactive workspace state for the Mobile Live Coding Workspace:
 * active project, open editor tabs, unsaved in-memory buffers, split ratio,
 * panel expansion mode, live sync toggle, and code tracking toggle.
 */
public final class WorkspaceStateManager {

    public enum PanelMode {
        SPLIT,
        PREVIEW_EXPANDED,
        EXPLORER_EXPANDED,
        EDITOR_EXPANDED
    }

    public enum LangType {
        HTML("HTML", "text.html.basic"),
        CSS("CSS", "source.css"),
        JS("JS", "source.js"),
        JSON("JSON", "source.json"),
        SVG("SVG", "text.html.basic"),
        TEXT("TEXT", null);

        public final String badge;
        public final String textMateScope;

        LangType(String badge, String textMateScope) {
            this.badge = badge;
            this.textMateScope = textMateScope;
        }
    }

    public static final class FileBufferState implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        public final String relativePath;
        public final String displayName;
        public String content;
        public String savedContent;
        public boolean dirty;
        public int cursorLine;        // 0-based selection left line
        public int cursorColumn;      // 0-based selection left column
        public int cursorRightLine;   // 0-based selection right line
        public int cursorRightColumn; // 0-based selection right column
        public int scrollX;
        public int scrollY;
        public boolean hasSavedViewportState;

        public FileBufferState(String relativePath, String initialContent) {
            this.relativePath = relativePath;
            int slash = relativePath.lastIndexOf('/');
            this.displayName = slash >= 0 ? relativePath.substring(slash + 1) : relativePath;
            this.content = initialContent != null ? initialContent : "";
            this.savedContent = this.content;
            this.dirty = false;
        }
    }

    private WebProject project;
    private File diskRoot;
    private boolean readOnlyProject;

    private final List<String> openTabs = new ArrayList<>();
    private final Map<String, FileBufferState> buffers = new LinkedHashMap<>();
    private String activeFilePath;

    private PanelMode panelMode = PanelMode.SPLIT;
    private float splitRatio = 0.50f;
    private boolean liveSyncEnabled = true;
    private boolean codeTrackingEnabled = true;
    private boolean inspectTapActive = false;
    private boolean immersivePreview = false;
    private boolean wordWrapEnabled = false;

    public void resetForProject(WebProject project, File diskRoot) {
        this.project = project;
        this.diskRoot = diskRoot;
        this.readOnlyProject = project == null
                || project.type == WebProjectType.SAF_TREE
                || diskRoot == null
                || !diskRoot.isDirectory()
                || !diskRoot.canWrite();
        this.openTabs.clear();
        this.buffers.clear();
        this.activeFilePath = null;
        this.inspectTapActive = false;
        this.immersivePreview = false;
    }

    public WebProject getProject() {
        return project;
    }

    public File getDiskRoot() {
        return diskRoot;
    }

    public boolean isReadOnlyProject() {
        return readOnlyProject;
    }

    public PanelMode getPanelMode() {
        return panelMode;
    }

    public void setPanelMode(PanelMode mode) {
        this.panelMode = mode != null ? mode : PanelMode.SPLIT;
        if (this.panelMode != PanelMode.PREVIEW_EXPANDED) {
            this.immersivePreview = false;
        }
    }

    public float getSplitRatio() {
        return splitRatio;
    }

    public void setSplitRatio(float ratio) {
        this.splitRatio = Math.max(0.22f, Math.min(0.78f, ratio));
    }

    public boolean isLiveSyncEnabled() {
        return liveSyncEnabled;
    }

    public void setLiveSyncEnabled(boolean enabled) {
        this.liveSyncEnabled = enabled;
    }

    public boolean isCodeTrackingEnabled() {
        return codeTrackingEnabled;
    }

    public void setCodeTrackingEnabled(boolean enabled) {
        this.codeTrackingEnabled = enabled;
    }

    public boolean isInspectTapActive() {
        return inspectTapActive;
    }

    public void setInspectTapActive(boolean active) {
        this.inspectTapActive = active;
    }

    public boolean isImmersivePreview() {
        return immersivePreview;
    }

    public void setImmersivePreview(boolean immersive) {
        this.immersivePreview = immersive;
    }

    public boolean isWordWrapEnabled() {
        return wordWrapEnabled;
    }

    public void setWordWrapEnabled(boolean wrap) {
        this.wordWrapEnabled = wrap;
    }

    public FileBufferState openTab(String rawRelPath, String diskContent, boolean activate) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        if (relPath.isEmpty()) return null;
        FileBufferState state = buffers.get(relPath);
        if (state == null) {
            state = new FileBufferState(relPath, diskContent);
            buffers.put(relPath, state);
        }
        if (!openTabs.contains(relPath)) {
            openTabs.add(relPath);
        }
        if (activate || activeFilePath == null) {
            activeFilePath = relPath;
        }
        return state;
    }

    public void setActiveFilePath(String rawRelPath) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        if (openTabs.contains(relPath)) {
            this.activeFilePath = relPath;
        }
    }

    public String getActiveFilePath() {
        return activeFilePath;
    }

    public FileBufferState getActiveBuffer() {
        return activeFilePath == null ? null : buffers.get(activeFilePath);
    }

    public FileBufferState getBuffer(String rawRelPath) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        return buffers.get(relPath);
    }

    public List<String> getOpenTabs() {
        return Collections.unmodifiableList(openTabs);
    }

    public Map<String, FileBufferState> getAllBuffers() {
        return Collections.unmodifiableMap(buffers);
    }

    public void updateBufferContent(String rawRelPath, String newContent) {
        FileBufferState state = getBuffer(rawRelPath);
        if (state == null) return;
        String safe = newContent != null ? newContent : "";
        state.content = safe;
        state.dirty = !safe.equals(state.savedContent);
    }

    public void replaceCleanBufferFromDisk(String rawRelPath, String diskContent) {
        FileBufferState state = getBuffer(rawRelPath);
        if (state == null || state.dirty) return;
        String safe = diskContent != null ? diskContent : "";
        state.content = safe;
        state.savedContent = safe;
        state.dirty = false;
    }

    public void markSaved(String rawRelPath, String persistedContent) {
        FileBufferState state = getBuffer(rawRelPath);
        if (state == null) return;
        String safe = persistedContent != null ? persistedContent : state.content;
        state.content = safe;
        state.savedContent = safe;
        state.dirty = false;
    }

    public void updateCursor(String rawRelPath, int line0Based, int column0Based) {
        FileBufferState state = getBuffer(rawRelPath);
        if (state == null) return;
        state.cursorLine = Math.max(0, line0Based);
        state.cursorColumn = Math.max(0, column0Based);
        state.cursorRightLine = state.cursorLine;
        state.cursorRightColumn = state.cursorColumn;
    }

    public void updateViewportState(String rawRelPath,
                                    int leftLine0Based, int leftColumn0Based,
                                    int rightLine0Based, int rightColumn0Based,
                                    int scrollX, int scrollY) {
        FileBufferState state = getBuffer(rawRelPath);
        if (state == null) return;
        state.cursorLine = Math.max(0, leftLine0Based);
        state.cursorColumn = Math.max(0, leftColumn0Based);
        state.cursorRightLine = Math.max(0, rightLine0Based);
        state.cursorRightColumn = Math.max(0, rightColumn0Based);
        state.scrollX = Math.max(0, scrollX);
        state.scrollY = Math.max(0, scrollY);
        state.hasSavedViewportState = true;
    }

    public void updateScroll(String rawRelPath, int scrollX, int scrollY) {
        FileBufferState state = getBuffer(rawRelPath);
        if (state == null) return;
        state.scrollX = Math.max(0, scrollX);
        state.scrollY = Math.max(0, scrollY);
        state.hasSavedViewportState = true;
    }

    public String closeTab(String rawRelPath) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        int idx = openTabs.indexOf(relPath);
        if (idx < 0) return activeFilePath;
        openTabs.remove(idx);
        FileBufferState removed = buffers.get(relPath);
        if (removed != null && !removed.dirty) {
            buffers.remove(relPath);
        }
        if (relPath.equals(activeFilePath)) {
            if (openTabs.isEmpty()) {
                activeFilePath = null;
            } else {
                int nextIdx = Math.min(idx, openTabs.size() - 1);
                activeFilePath = openTabs.get(nextIdx);
            }
        }
        return activeFilePath;
    }

    public void discardBuffer(String rawRelPath) {
        String relPath = HtmlEntryPointResolver.normalizeRelativePath(rawRelPath);
        FileBufferState b = buffers.get(relPath);
        if (b != null) {
            b.content = b.savedContent;
            b.dirty = false;
        }
    }

    public List<FileBufferState> getDirtyBuffers() {
        List<FileBufferState> dirtyList = new ArrayList<>();
        for (FileBufferState b : buffers.values()) {
            if (b.dirty) dirtyList.add(b);
        }
        return dirtyList;
    }

    public boolean hasUnsavedChanges() {
        for (FileBufferState b : buffers.values()) {
            if (b.dirty) return true;
        }
        return false;
    }

    public int getUnsavedCount() {
        int c = 0;
        for (FileBufferState b : buffers.values()) {
            if (b.dirty) c++;
        }
        return c;
    }

    /**
     * Lightweight, serializable snapshot of the in-memory workspace. Only this
     * object goes to a private cache file; the Bundle carries just a small id,
     * so large source buffers never risk TransactionTooLargeException.
     */
    public static final class Snapshot implements java.io.Serializable {
        private static final long serialVersionUID = 1L;

        final List<String> openTabs = new ArrayList<>();
        final Map<String, FileBufferState> buffers = new LinkedHashMap<>();
        String activeFilePath;
        PanelMode panelMode = PanelMode.SPLIT;
        float splitRatio = 0.50f;
        boolean liveSyncEnabled = true;
        boolean codeTrackingEnabled = true;
        boolean inspectTapActive;
        boolean immersivePreview;
        boolean wordWrapEnabled;
    }

    public Snapshot captureSnapshot() {
        Snapshot s = new Snapshot();
        s.openTabs.addAll(openTabs);
        s.buffers.putAll(buffers);
        s.activeFilePath = activeFilePath;
        s.panelMode = panelMode;
        s.splitRatio = splitRatio;
        s.liveSyncEnabled = liveSyncEnabled;
        s.codeTrackingEnabled = codeTrackingEnabled;
        s.inspectTapActive = inspectTapActive;
        s.immersivePreview = immersivePreview;
        s.wordWrapEnabled = wordWrapEnabled;
        return s;
    }

    /** Applied after a project reset so restored dirty buffers win over disk content. */
    public void applySnapshot(Snapshot s) {
        if (s == null) return;
        openTabs.clear();
        openTabs.addAll(s.openTabs);
        buffers.clear();
        buffers.putAll(s.buffers);
        activeFilePath = s.activeFilePath;
        if (activeFilePath == null || !buffers.containsKey(activeFilePath)) {
            activeFilePath = openTabs.isEmpty() ? null : openTabs.get(openTabs.size() - 1);
        }
        panelMode = s.panelMode;
        splitRatio = s.splitRatio;
        liveSyncEnabled = s.liveSyncEnabled;
        codeTrackingEnabled = s.codeTrackingEnabled;
        inspectTapActive = s.inspectTapActive;
        immersivePreview = s.immersivePreview;
        wordWrapEnabled = s.wordWrapEnabled;
    }

    public static LangType detectLanguage(String path) {
        if (path == null) return LangType.TEXT;
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".xhtml")) {
            return LangType.HTML;
        }
        if (lower.endsWith(".css")) {
            return LangType.CSS;
        }
        if (lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".cjs")) {
            return LangType.JS;
        }
        if (lower.endsWith(".json") || lower.endsWith(".map")) {
            return LangType.JSON;
        }
        if (lower.endsWith(".svg")) {
            return LangType.SVG;
        }
        return LangType.TEXT;
    }

    public static boolean isEditableCodeFile(String path) {
        if (path == null) return false;
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".html")
                || lower.endsWith(".htm")
                || lower.endsWith(".xhtml")
                || lower.endsWith(".css")
                || lower.endsWith(".js")
                || lower.endsWith(".mjs")
                || lower.endsWith(".cjs")
                || lower.endsWith(".json")
                || lower.endsWith(".svg")
                || lower.endsWith(".xml")
                || lower.endsWith(".txt")
                || io.github.abdurazaaqmohammed.util.text.MarkdownHtmlRenderer.isMarkdownName(lower)
                || lower.endsWith(".webmanifest");
    }
}
