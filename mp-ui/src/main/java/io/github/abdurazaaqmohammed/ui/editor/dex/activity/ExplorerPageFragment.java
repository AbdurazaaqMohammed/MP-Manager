package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.HeaderAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.StringAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class ExplorerPageFragment extends Fragment {
        FastScrollerRecyclerView rv;
        private int position;
        private RecyclerView.Adapter<?> currentAdapter;
        private int lastStringsVersion = -1;

        public static ExplorerPageFragment newInstance(int position) {
            ExplorerPageFragment fragment = new ExplorerPageFragment();
            Bundle args = new Bundle();
            args.putInt("position", position);
            fragment.setArguments(args);
            return fragment;
        }

        @Override
        public void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            if (getArguments() != null) position = getArguments().getInt("position");
        }

        @Override
        public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
            rv = new FastScrollerRecyclerView(requireContext());
            rv.setTrackVisible(false);
            rv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            rv.setLayoutManager(new LinearLayoutManager(getContext()));

            if (position == 0) {
                rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
                    @Override
                    public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                        updateSubtitle();
                    }
                });
            }

            updateUI();
            return rv;
        }

        // update the subtitle according the folder opened in the treeview
        private void updateSubtitle() {
            if (rv == null || !(rv.getLayoutManager() instanceof LinearLayoutManager lm) || !(rv.getAdapter() instanceof TreeAdapter adapter))
                return;
            DexEditorActivity activity = (DexEditorActivity) getActivity();
            if (activity == null) return;

            int firstPos = lm.findFirstVisibleItemPosition();
            if (firstPos == RecyclerView.NO_POSITION) return;

            List<TreeNode> nodes = adapter.getVisibleNodes();
            if (firstPos >= nodes.size()) return;

            TreeNode node = nodes.get(firstPos);
            View v = lm.findViewByPosition(firstPos);

            if (v != null) {
                // MT Manager style: Show the path of the current expanded folder level
                TreeNode parent = node.getParent();
                if (parent != null && parent.isExpanded()) {
                    activity.setToolbarSubtitle(parent.getFullName());
                } else if (node.isDirectory() && node.isExpanded() && v.getTop() < 0) {
                    activity.setToolbarSubtitle(node.getFullName().replace("/", "."));
                } else {
                    activity.setToolbarSubtitle(null);
                }
            }
        }

        // class node loacter in the main treeview
        public void locateNode(String className) {
            if (rv == null || rv.getAdapter() == null) return;
            TreeAdapter adapter = (TreeAdapter) rv.getAdapter();
            TreeNode target = findNodeRecursive(adapter.getRootNodes(), className);
            if (target != null) {
                for (TreeNode node = target.getParent(); node != null; node = node.getParent()) {
                    node.setExpanded(true);
                }
                adapter.refreshVisibleNodes();
                int pos = adapter.getPosition(target);
                if (pos != -1) {
                    rv.scrollToPosition(pos);
                    adapter.setHighlightedFullName(className);
                    AppExecutors.mainHandler().postDelayed(() -> adapter.setHighlightedFullName(null), 2000);
                }
            }
        }

        private TreeNode findNodeRecursive(List<TreeNode> nodes, String fullName) {
            for (TreeNode node : nodes) {
                if (node.getFullName().equals(fullName)) return node;
                TreeNode found = findNodeRecursive(node.getChildren(), fullName);
                if (found != null) return found;
            }
            return null;
        }

        @SuppressLint("NotifyDataSetChanged")
        public void updateUI() {
            if (rv == null) return;
            DexEditorActivity activity = (DexEditorActivity) getActivity();
            if (activity == null) return;

            // Reuse existing adapters for all tabs to avoid frame drops
            if (currentAdapter != null && position != 1) {
                if (currentAdapter instanceof TreeAdapter) {
                    ((TreeAdapter) currentAdapter).refreshVisibleNodes();
                } else if (currentAdapter instanceof StringAdapter stringAdapter) {
                    if (lastStringsVersion != activity.stringsVersion) {
                        stringAdapter.refresh();
                        lastStringsVersion = activity.stringsVersion;
                    } else {
                        activity.updateTranslationCounter(stringAdapter.getTranslatedCount(), activity.stringList.size());
                    }
                } else if (currentAdapter instanceof ConcatAdapter) {
                    List<? extends RecyclerView.Adapter<?>> adapters = ((ConcatAdapter) currentAdapter).getAdapters();
                    if (adapters.size() > 1) {
                        RecyclerView.Adapter<?> adapter = adapters.get(1);
                        if (adapter instanceof StringAdapter stringAdapter) {
                            if (lastStringsVersion != activity.stringsVersion) {
                                stringAdapter.refresh();
                                lastStringsVersion = activity.stringsVersion;
                            } else {
                                activity.updateTranslationCounter(stringAdapter.getTranslatedCount(), activity.stringList.size());
                            }
                        }
                    }
                } else {
                    currentAdapter.notifyDataSetChanged();
                }
                if (position != 1) return;
            }

            switch (position) {
                case 0:
                    currentAdapter = new TreeAdapter(getContext(), activity.treeRoots, new TreeAdapter.OnNodeClickListener() {
                        @Override
                        public void onNodeClick(TreeNode node) {
                            activity.openClass(node.getFullName());
                        }

                        @SuppressLint("NotifyDataSetChanged")
                        @Override
                        public void onNodeDeleted(TreeNode node) {
                            activity.deleteTreeTargetsWithUndo(Collections.singletonList(node), false, null);
                        }

                        @Override
                        public void onSelectionChanged(int count) {
                            activity.showMultipleFabs(count > 0);
                            if (count > 0) activity.fabDelete.show();
                            else activity.fabDelete.hide();
                        }

                        @Override
                        public void onSearch(TreeNode node) {
                            activity.pendingSearchPath = node.getFullName() + "/";
                            activity.explorerViewPager.setCurrentItem(2);
                        }

                        @Override
                        public void onAddClass(TreeNode node) {
                            activity.showAddClassDialog(node);
                        }

                        @Override
                        public void onRename(TreeNode node) {
                            activity.showRenameDialog(node);
                        }
                    }, false);
                    break;
                case 1:
                    // For History/Modified, we use ConcatAdapter which is slightly harder to reuse,
                    // but we can at least avoid rebuilding if not needed.
                    ConcatAdapter concatAdapter = new ConcatAdapter();
                    boolean hasRecently = !activity.historyNodes.isEmpty();
                    boolean hasModified = !activity.modifiedNodes.isEmpty();

                    if (hasRecently) {
                        concatAdapter.addAdapter(new HeaderAdapter("Recently", view ->
                            PopupMenus.show(view, menu -> menu.add("Clear all"), item -> {
                                if ("Clear all".contentEquals(Objects.requireNonNull(item.getTitle()))) {
                                    activity.historyNodes.clear();
                                    activity.refreshExplorerPage(1);
                                    return true;
                                }
                                return false;
                            })));
                        concatAdapter.addAdapter(new TreeAdapter(getContext(), activity.historyNodes, new TreeAdapter.OnNodeClickListener() {
                            @Override
                            public void onNodeClick(TreeNode node) {
                                activity.openClass(node.getFullName());
                            }

                            @Override
                            public void onNodeDeleted(TreeNode node) {
                                activity.historyNodes.remove(node);
                                activity.refreshExplorerPage(1);
                            }

                            @Override
                            public void onSelectionChanged(int count) {
                            }

                            @Override
                            public void onLocate(TreeNode node) {
                                activity.locateClass(node.getFullName());
                            }

                            @Override
                            public void onSearch(TreeNode node) {
                                activity.pendingSearchPath = node.getFullName() + "/";
                                activity.explorerViewPager.setCurrentItem(2);
                            }
                        }, true));
                    }

                    if (hasModified) {
                        concatAdapter.addAdapter(new HeaderAdapter("Modified"));
                        concatAdapter.addAdapter(new TreeAdapter(requireContext(), activity.modifiedNodes, new TreeAdapter.OnNodeClickListener() {
                            @Override
                            public void onNodeClick(TreeNode node) {
                                activity.openClass(node.getFullName());
                            }

                            @Override
                            public void onNodeDeleted(TreeNode node) { /* Modified nodes are from the tree */ }

                            @Override
                            public void onSelectionChanged(int count) {
                            }

                            @Override
                            public void onLocate(TreeNode node) {
                                activity.locateClass(node.getFullName());
                            }

                            @Override
                            public void onSearch(TreeNode node) {
                                activity.pendingSearchPath = node.getFullName() + "/";
                                activity.explorerViewPager.setCurrentItem(2);
                            }
                        }, false, true));
                    }
                    currentAdapter = concatAdapter;
                    break;
                case 2:
                    currentAdapter = new TreeAdapter(getContext(), activity.searchNodes, new TreeAdapter.OnNodeClickListener() {
                        @Override
                        public void onNodeClick(TreeNode node) {
                            activity.openClass(node.getFullName());
                        }

                        @Override
                        public void onNodeDeleted(TreeNode node) {
                            activity.searchNodes.remove(node);
                        }

                        @Override
                        public void onSelectionChanged(int count) {
                        }

                        @Override
                        public void onLocate(TreeNode node) {
                            activity.locateClass(node.getFullName());
                        }
                    }, true);
                    break;
                case 3: {
                    View header = LayoutInflater.from(getContext()).inflate(R.layout.strings_header, rv, false);
                    TextView btnReload = header.findViewById(R.id.btn_strings_reload);
                    TextView btnFilter = header.findViewById(R.id.btn_strings_filter);
                    TextView btnReplace = header.findViewById(R.id.btn_strings_replace);
                    TextView btnApply = header.findViewById(R.id.btn_strings_apply);

                    // holder trick so the click listener can reference the adapter it belongs to
                    final StringAdapter[] holder = new StringAdapter[1];
                    int onSurface = activity.onSurfaceColor();

                    StringAdapter stringAdapter = new StringAdapter(activity.stringList, text -> activity.showStringEditDialog(holder[0], btnApply, text), onSurface);
                    holder[0] = stringAdapter;
                    // MT-style "translated/total" counter in the toolbar subtitle.
                    stringAdapter.setModifiedCountListener(activity::updateTranslationCounter);
                    stringAdapter.refresh();
                    lastStringsVersion = activity.stringsVersion;

                    btnReload.setOnClickListener(v -> {
                        stringAdapter.clearModifications();
                        stringAdapter.setFilter(null);
                        btnApply.setVisibility(View.GONE);
                        activity.loadStrings();
                    });
                    btnFilter.setOnClickListener(v -> activity.showStringFilterDialog(stringAdapter));
                    btnReplace.setOnClickListener(v -> activity.showStringReplaceAllDialog());
                    btnApply.setOnClickListener(v -> activity.applyStringChanges(stringAdapter, btnApply));

                    currentAdapter = new ConcatAdapter(new SearchFragment.HeaderViewAdapter(header), stringAdapter);
                    break;
                }
            }
            if (currentAdapter != null) {
                rv.setAdapter(currentAdapter);
            }
        }
    }
