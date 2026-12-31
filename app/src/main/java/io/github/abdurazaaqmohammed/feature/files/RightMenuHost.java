package io.github.abdurazaaqmohammed.feature.files;
import android.content.Context;
import android.content.res.Resources;
import android.view.View;
import androidx.recyclerview.widget.RecyclerView;
import java.io.File;


/** UI surface the right-menu controller needs from the host screen. */
public interface RightMenuHost {
        Context hostContext();
        boolean uiAlive();
        Resources rss();
        void feedback(CharSequence message);
        <T extends View> T findViewById(int id);
        RecyclerView getCurrentPane();
        int shownPane();
        File paneFolder(boolean pane1);
        void runFromDrawer(int drawerGravity, Runnable action);
        void refreshMinimizedProcessesUi();
        void showMiniPlayer();
        void showSettingsDialog();
        void reloadPane(boolean pane1, boolean preserveScroll);
        void reloadCurrentFolder();
        void openRightMenuDrawer();
        void closeRightMenuDrawer();
        void showSearchDialog();
        void clearSearchResults(boolean pane1);
        void showSortDialog();
        void performFolderCompare();
        void addBookmark(File file);
        void setHomeDir1(File homeDir1);
        void setHomeDir2(File homeDir2);
        void setPaneResizeMode(boolean enabled);
        void loadFolderInPane(File folder, boolean pane1);
        void exitApp();
        boolean isSameLocationInPanes();
        void swapPaneFolders();
        void showBatchReplaceDialog();
        void showAxmlBulkReplaceDialog();
}
