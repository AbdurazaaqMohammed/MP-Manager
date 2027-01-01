package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.text.TextUtils;
import android.view.View;
import androidx.fragment.app.Fragment;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.dex.Smali2Java;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchUsageEntries;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliMethodBody;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.Objects;
import java.util.concurrent.Future;

class DexSearchLauncher {
    private final DexEditorActivity activity;

    DexSearchLauncher(DexEditorActivity activity) {
        this.activity = activity;
    }

    /** Switches to the Search tab and runs a "String" type search for the given exact text. */
    public void searchStringInClasses(String query) {
        activity.captureSearchOrigin();
        activity.pendingStringSearchQuery = query;
        showSearchTab();
        Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
        if (f instanceof SearchFragment search && f.isAdded() && f.getView() != null) {
            activity.pendingStringSearchQuery = null;
            search.runStringSearch(query);
        }
        // A retained Search fragment can exist without its view/activity during
        // pager changes. onResume consumes the pending query once it is ready.
    }

    private void runUsageOnSearchTab(Runnable search) {
        activity.captureSearchOrigin();
        showSearchTab();
        Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
        if (f instanceof SearchFragment && f.isAdded()) {
            search.run();
        } else {
            activity.pendingUsageSearch = search;
        }
    }

    public void showSearchTab() {
        try {
            if (activity.viewPager != null && activity.viewPager.getVisibility() == View.VISIBLE) activity.hideEditor();
        } catch (Exception ignored) {
        }
        try {
            if (activity.explorerViewPager != null) activity.explorerViewPager.setCurrentItem(2, true);
        } catch (Exception ignored) {
        }
    }

    /** Reveals search results without closing an editor the user returned to. */
    public void revealSearchResultsTab() {
        if (activity.viewPager != null && activity.viewPager.getVisibility() == View.VISIBLE) return;
        showSearchTab();
    }

    public void searchMethodUsages(String slashClass, String methodName, String proto, boolean includeOverrides) {
        runUsageOnSearchTab(() -> {
            Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                new SearchUsageEntries((SearchFragment) f).runMethodUsageSearch(slashClass, methodName, proto, includeOverrides);
            }
        });
    }

    public void traceMethodCallers(String slashClass, String enclosingMethodSig) {
        if (slashClass == null || enclosingMethodSig == null) return;
        int pIndex = enclosingMethodSig.indexOf('(');
        if (pIndex == -1) {
            searchMethodUsages(slashClass, enclosingMethodSig, "()V", false);
            return;
        }
        String methodName = enclosingMethodSig.substring(0, pIndex);
        String proto = enclosingMethodSig.substring(pIndex);
        searchMethodUsages(slashClass, methodName, proto, false);
    }

    public void decompileMethodToJava(String className, String methodName) {
        String code = null;
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab tab = activity.tabs.get(i);
            if (tab.className.equals(className) && tab.type == 0) {
                UnifiedEditorFragment frag = activity.getFragmentAtIndex(i);
                code = (frag != null && frag.getEditor() != null) ? frag.getCode() : tab.content;
                break;
            }
        }
        if (code == null) {
            try {
                code = activity.readClassSmaliFromTree(className);
            } catch (Exception ignored) {}
        }
        if (code == null) {
            MpFeedback.show(activity, "Class not found", null);
            return;
        }

        String methodSmali = !TextUtils.isEmpty(methodName)
                ? SmaliMethodBody.extractMethodSmali(code, methodName) : "";
        final boolean hasMethod = !methodSmali.isEmpty();
        final String resolvedMethodName = hasMethod ? methodName : null;
        final String title = hasMethod
                ? SmaliHelper.extractSimpleName(className) + "." + methodName + ".java"
                : SmaliHelper.extractSimpleName(className) + ".java";
        for (int i = 0; i < activity.tabs.size(); i++) {
            DexEditorActivity.EditorTab existing = activity.tabs.get(i);
            if (existing.className.equals(className) && existing.type == 1
                    && existing.title.equals(title)
                    && Objects.equals(existing.javaMethodName, resolvedMethodName)) {
                activity.showEditor(i);
                return;
            }
        }

        final String smaliCode = hasMethod ? methodSmali : code;
        final ProgressManager pd = new ProgressManager(activity, true)
                .setOperation(R.string.decompiling)
                .setText(activity.getString(R.string.decompiling))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> task = AppExecutors.io().submit(() -> {
            try {
                int ver = activity.dexVersion;
                try {
                    if (activity.classTree != null) ver = activity.classTree.getOpenedDexVersion();
                } catch (Exception ignored) {}
                final String java = Smali2Java.translate(smaliCode, ver);
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()) return;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (pd.isCancelling()) return;
                    if (resolvedMethodName != null) {
                        activity.addMethodJavaTab(className, title, resolvedMethodName, java);
                    } else {
                        activity.addTab(className, title, java, 1);
                    }
                });
            } catch (final Exception e) {
                if (pd.isCancelling() || Thread.currentThread().isInterrupted()
                        || TransferCancelledException.isCancellation(e)) return;
                AppExecutors.runOnUiIfAlive(activity, () ->
                        Notify_MT.Notify(activity, activity.getString(R.string.error), e.toString(), activity.getString(R.string.close)));
            } finally {
                pd.onFinished();
                pd.dismiss();
            }
        });
        pd.bindFuture(task);
    }

    public void searchMethodOverrides(String slashClass, String methodName, String proto) {
        runUsageOnSearchTab(() -> {
            Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                new SearchUsageEntries((SearchFragment) f).runOverrideSearch(slashClass, methodName, proto);
            }
        });
    }

    public void searchFieldUsages(String slashClass, String fieldName, String fieldType, int mode) {
        runUsageOnSearchTab(() -> {
            Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                new SearchUsageEntries((SearchFragment) f).runFieldUsageSearch(slashClass, fieldName, fieldType, mode);
            }
        });
    }

    public void searchClassUsages(String slashClass) {
        runUsageOnSearchTab(() -> {
            Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                new SearchUsageEntries((SearchFragment) f).runClassUsageSearch(slashClass);
            }
        });
    }

    public void searchSubclasses(String slashClass) {
        runUsageOnSearchTab(() -> {
            Fragment f = activity.getSupportFragmentManager().findFragmentByTag("f2002");
            if (f instanceof SearchFragment) {
                new SearchUsageEntries((SearchFragment) f).runSubclassSearch(slashClass);
            }
        });
    }
}
