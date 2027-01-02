/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024-26, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package io.github.abdurazaaqmohammed.ui.editor.dex.adapter;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;

import androidx.appcompat.app.AlertDialog;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.CompoundButtonCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import android.content.res.ColorStateList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.TreeHelper;

// Author ; @developer-krushna
// Code fixed and some commments and improvements are done by AI

/**
 * TreeAdapter: Manages the hierarchical display of classes and packages.
 * It transforms a nested TreeNode structure into a flat list for RecyclerView,
 * handling expansion, selection, and context menus.
 */
public class TreeAdapter extends RecyclerView.Adapter<TreeAdapter.ViewHolder> {

    // visibleNodes is the "flattened" version of the tree used by the adapter
    private final List<TreeNode> visibleNodes = new ArrayList<>();
    private final List<TreeNode> rootNodes;
    private final OnNodeClickListener listener;
    private final Context context;
    private final float density;

    private GradientDrawable classDrawable;

    // UI state flags
    private boolean isSelectionMode = false;
    private int initialLongPressPosition = -1; // Used for range selection
    private final boolean isHistory;
    private final boolean isModifiedList;
    private String highlightedFullName = null;
    private String searchQuery = null;
    private boolean isSearchList = false;

    // Caches for performance
    private final Map<String, Boolean> deletedStateCache = new HashMap<>();
    /** Rows the user already opened, rendered dimmed so the results read as visited. */
    private final Set<String> openedKeys = new LinkedHashSet<>();
    private int openedTextColor = 0;
    private final int defaultTextColor;
    private final int openedTextColorResolved;

    public TreeAdapter(Context context, List<TreeNode> rootNodes, OnNodeClickListener listener, boolean isHistory) {
        this(context, rootNodes, listener, isHistory, false);
    }

    private static final int TYPE_DIRECTORY = 0;
    private static final int TYPE_CLASS = 1;
    private static final int TYPE_SNIPPET = 2;

    public TreeAdapter(Context context, List<TreeNode> rootNodes, OnNodeClickListener listener, boolean isHistory, boolean isModifiedList) {
        this.context = context;
        this.listener = listener;
        this.rootNodes = rootNodes;
        this.visibleNodes.addAll(rootNodes);
        this.isHistory = isHistory;
        this.isModifiedList = isModifiedList;
        this.density = context.getResources().getDisplayMetrics().density;
        this.defaultTextColor = resolveAttrColor(android.R.attr.textColorPrimary, 0xFF000000);
        this.openedTextColorResolved = resolveAttrColor(com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF888888);

        classDrawable = new GradientDrawable();
        classDrawable.setCornerRadius(100 * density); // Fully circular for Class
        classDrawable.setColor(ContextCompat.getColor(context,
                isLightTheme() ? R.color.dex_class_badge_light : R.color.dex_class_badge_dark));
    }

    private boolean isLightTheme() {
        try {
            TypedValue value = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.isLightTheme, value, true)) {
                return value.data != 0;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private int resolveAttrColor(int attr, int fallback) {
        try {
            TypedValue value = new TypedValue();
            if (context.getTheme().resolveAttribute(attr, value, true) && value.resourceId != 0) {
                return ContextCompat.getColor(context, value.resourceId);
            }
            if (value.data != 0) return value.data;
        } catch (Exception ignored) {
        }
        return fallback;
    }

    @SuppressLint("NotifyDataSetChanged")
    public void setHighlightedFullName(String fullName) {
        this.highlightedFullName = fullName;
        notifyDataSetChanged();
    }

    public void setSearchList(boolean searchList, String query) {
        setSearchList(searchList, query, false);
    }

    public void setSearchList(boolean searchList, String query, boolean preserveOpened) {
        this.isSearchList = searchList;
        clearCachedSpannedNamesRecursive(rootNodes);
        if (!preserveOpened) openedKeys.clear();
        this.searchQuery = query;
        notifyDataSetChanged();
    }

    public Set<String> getOpenedKeysSnapshot() {
        return new LinkedHashSet<>(openedKeys);
    }

    public void restoreOpenedKeys(Set<String> keys) {
        openedKeys.clear();
        if (keys != null) openedKeys.addAll(keys);
    }

    private static String openedKey(TreeNode node) {
        if (node == null) return null;
        return node.isSnippet() ? node.getFullName() + "#" + node.getLineNumber() : node.getFullName();
    }

    /** Records the row as visited and dims it so it reads as already opened. */
    private void markOpened(TreeNode node, int position) {
        if (node != null) node.setVisited(true);
        String key = openedKey(node);
        if (key != null) openedKeys.add(key);
        if (position >= 0 && position < visibleNodes.size()) notifyItemChanged(position);
    }

    public boolean isOpened(TreeNode node) {
        if (node != null && node.isVisited()) return true;
        String key = openedKey(node);
        return key != null && openedKeys.contains(key);
    }

    private void clearCachedSpannedNamesRecursive(List<TreeNode> nodes) {
        for (TreeNode node : nodes) {
            node.setCachedSpannedName(null);
            if (!node.getChildren().isEmpty()) {
                clearCachedSpannedNamesRecursive(node.getChildren());
            }
        }
    }

    public List<TreeNode> getRootNodes() {
        return rootNodes;
    }

    /**
     * Flattens the current tree structure based on which nodes are expanded.
     * Call this whenever the tree structure changes significantly.
     */
    public void refreshVisibleNodes() {
        final List<TreeNode> oldList = new ArrayList<>(visibleNodes);
        visibleNodes.clear();
        addVisibleNodesRecursive(rootNodes, 0);

        DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldList.size();
            }

            @Override
            public int getNewListSize() {
                return visibleNodes.size();
            }

            @Override
            public boolean areItemsTheSame(int oldItemPosition, int newItemPosition) {
                return oldList.get(oldItemPosition).getFullName().equals(visibleNodes.get(newItemPosition).getFullName());
            }

            @Override
            public boolean areContentsTheSame(int oldItemPosition, int newItemPosition) {
                TreeNode oldNode = oldList.get(oldItemPosition);
                TreeNode newNode = visibleNodes.get(newItemPosition);
                return oldNode.isExpanded() == newNode.isExpanded() &&
                        oldNode.isChecked() == newNode.isChecked() &&
                        Objects.equals(oldNode.getName(), newNode.getName()) &&
                        oldNode.getDepth() == newNode.getDepth();
            }
        }).dispatchUpdatesTo(this);
    }

    private void addVisibleNodesRecursive(List<TreeNode> nodes, int depth) {
        if (nodes == null) return;
        for (TreeNode node : nodes) {
            node.setDepth(depth);
            visibleNodes.add(node);
            if (node.isExpanded() && node.getChildren() != null && !node.getChildren().isEmpty()) {
                addVisibleNodesRecursive(node.getChildren(), depth + 1);
            }
        }
    }

    public int getPosition(TreeNode node) {
        return visibleNodes.indexOf(node);
    }

    public List<TreeNode> getVisibleNodes() {
        return visibleNodes;
    }

    @Override
    public int getItemViewType(int position) {
        TreeNode node = visibleNodes.get(position);
        if (node.isDirectory()) return TYPE_DIRECTORY;
        if (node.isSnippet()) return TYPE_SNIPPET;
        return TYPE_CLASS;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.class_holder, parent, false);
        final ViewHolder holder = new ViewHolder(view);
        
        holder.arrow.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) toggleNode(visibleNodes.get(pos), pos);
        });

        holder.itemContent.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return;
            TreeNode node = visibleNodes.get(pos);
            if (node.isDirectory() && !isHistory) {
                toggleNode(node, pos);
            } else if (node.isSnippet()) {
                if (isSearchList) {
                    boolean isDeleted = ((DexEditorActivity) context).classTree != null && !((DexEditorActivity) context).classTree.getClassMap().containsKey(node.getFullName());
                    if (isDeleted) {
                        showDeletedPrompt(node, pos);
                        return;
                    }
                }
                markOpened(node, pos);
                if (listener != null) listener.onNodeClick(node);
            } else {
                if (!isSelectionMode) {
                    if ((isHistory || isSearchList) && !node.isDirectory()) {
                        boolean isDeleted = ((DexEditorActivity) context).classTree != null && !((DexEditorActivity) context).classTree.getClassMap().containsKey(node.getFullName());
                        if (isDeleted) {
                            showDeletedPrompt(node, pos);
                            return;
                        }
                    }

                    if (isSearchList && !node.getChildren().isEmpty()) {
                        // A search result that groups several hits expands instead.
                        toggleNode(node, pos);
                    } else {
                        // Leaf class results must open the editor. Swallowing the
                        // click into toggleNode() made tapping a "Class name"
                        // result look like nothing happened.
                        markOpened(node, pos);
                        if (listener != null) listener.onNodeClick(node);
                    }
                } else {
                    Haptics.perform(v, Haptics.Event.SELECTION);
                    toggleChecked(node);
                }
            }
        });

        holder.checkBox.setOnClickListener(v -> {
            Haptics.perform(v, Haptics.Event.SELECTION);
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION) toggleChecked(visibleNodes.get(pos));
        });

        holder.itemContent.setOnLongClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return true;
            handleLongClick(v, visibleNodes.get(pos), pos);
            return true;
        });

        return holder;
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        TreeNode node = visibleNodes.get(position);
        int type = getItemViewType(position);

        // 1. Icons and Fixed States based on type
        switch (type) {
            case TYPE_DIRECTORY:
                if (!isHistory) {
                    if (holder.arrow.getVisibility() != View.VISIBLE) {
                        holder.arrow.setVisibility(View.VISIBLE);
                    }
                    float targetRotation = node.isExpanded() ? 45 : 0;
                    if (holder.arrow.getRotation() != targetRotation) {
                        holder.arrow.setRotation(targetRotation);
                    }
                } else {
                    if (holder.arrow.getVisibility() != View.GONE) {
                        holder.arrow.setVisibility(View.GONE);
                    }
                }
                if (holder.icon.getVisibility() != View.VISIBLE) {
                    holder.icon.setVisibility(View.VISIBLE);
                }
                if (holder.smaliSymbol.getVisibility() != View.GONE) {
                    holder.smaliSymbol.setVisibility(View.GONE);
                }
                if (holder.iconBackground.getVisibility() != View.VISIBLE) {
                    holder.iconBackground.setVisibility(View.VISIBLE);
                }
                ViewGroup.LayoutParams iconLp = holder.icon.getLayoutParams();
                if (iconLp.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                    iconLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    iconLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                    holder.icon.setLayoutParams(iconLp);
                }
                holder.icon.setImageDrawable(FileIconSpec.FOLDER.drawable(context));
                if (holder.lastBackgroundType != TYPE_DIRECTORY) {
                    holder.iconBackground.setBackground(null);
                    holder.lastBackgroundType = TYPE_DIRECTORY;
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    holder.iconBackground.setElevation(0f);
                }
                break;
            case TYPE_SNIPPET:
                if (holder.arrow.getVisibility() != View.GONE) {
                    holder.arrow.setVisibility(View.GONE);
                }
                if (holder.icon.getVisibility() != View.GONE) {
                    holder.icon.setVisibility(View.GONE);
                }
                if (holder.smaliSymbol.getVisibility() != View.GONE) {
                    holder.smaliSymbol.setVisibility(View.GONE);
                }
                if (holder.iconBackground.getVisibility() != View.GONE) {
                    holder.iconBackground.setVisibility(View.GONE);
                }
                if (holder.lastBackgroundType != TYPE_SNIPPET) {
                    holder.iconBackground.setBackground(null);
                    holder.lastBackgroundType = TYPE_SNIPPET;
                }
                break;
            case TYPE_CLASS:
                if (holder.arrow.getVisibility() != View.GONE) {
                    holder.arrow.setVisibility(View.GONE);
                }
                if (holder.icon.getVisibility() != View.GONE) {
                    holder.icon.setVisibility(View.GONE);
                }
                if (holder.smaliSymbol.getVisibility() != View.VISIBLE) {
                    holder.smaliSymbol.setVisibility(View.VISIBLE);
                }
                if (holder.iconBackground.getVisibility() != View.VISIBLE) {
                    holder.iconBackground.setVisibility(View.VISIBLE);
                }
                holder.smaliSymbol.setText("C");
                holder.smaliSymbol.setTypeface(Typeface.MONOSPACE);
                holder.smaliSymbol.setTextColor(ContextCompat.getColor(context, R.color.dex_class_badge_text));
                if (holder.lastBackgroundType != TYPE_CLASS) {
                    holder.iconBackground.setBackground(classDrawable);
                    holder.lastBackgroundType = TYPE_CLASS;
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    holder.iconBackground.setElevation(5);
                }
                break;
        }

        // 2. Text
        if (type == TYPE_SNIPPET) {
            holder.name.setSingleLine(true);
            CharSequence cached = node.getCachedSpannedName();
            if (cached != null) {
                if (holder.lastName != cached) {
                    holder.name.setText(cached);
                    holder.lastName = cached;
                }
            } else {
                highlightSnippet(holder.name, node, searchQuery);
                holder.lastName = node.getCachedSpannedName();
            }
        } else {
            String nameText = node.getName();
            if (holder.lastName != nameText) {
                holder.name.setText(nameText);
                holder.lastName = nameText;
            }
            holder.name.setSingleLine(false);
        }

        // 3. Subtitle (History & Snippet Method Info)
        if (node.getSubtitle() != null && !node.getSubtitle().isEmpty()) {
            if (holder.subtitle.getVisibility() != View.VISIBLE) {
                holder.subtitle.setVisibility(View.VISIBLE);
            }
            holder.subtitle.setText(node.getSubtitle());
        } else if (isHistory && type == TYPE_CLASS) {
            if (holder.subtitle.getVisibility() != View.VISIBLE) {
                holder.subtitle.setVisibility(View.VISIBLE);
            }
            holder.subtitle.setText(node.getFullName());
        } else {
            if (holder.subtitle.getVisibility() != View.GONE) {
                holder.subtitle.setVisibility(View.GONE);
            }
        }

        // Apply strike-through for deleted classes in history and search
        if ((isHistory || isSearchList) && (type == TYPE_CLASS || type == TYPE_SNIPPET)) {
            boolean isDeleted = isNodeDeletedCached(node);
            if (isDeleted) {
                holder.name.setPaintFlags(holder.name.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                holder.subtitle.setPaintFlags(holder.subtitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            } else {
                holder.name.setPaintFlags(holder.name.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
                holder.subtitle.setPaintFlags(holder.subtitle.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
            }
        } else {
            holder.name.setPaintFlags(holder.name.getPaintFlags() & (~Paint.STRIKE_THRU_TEXT_FLAG));
        }

        // 4. Background
        if (type == TYPE_SNIPPET) {
            if (holder.lastBackgroundRes != R.drawable.item_background && Build.VERSION.SDK_INT > 20) {
                holder.itemContent.setBackgroundResource(R.drawable.item_background);
                holder.lastBackgroundRes = R.drawable.item_background;
            }
        } else {
            if (highlightedFullName != null && highlightedFullName.equals(node.getFullName())) {
                if (holder.lastHighlightedName == null) {
                    TypedValue outValue = new TypedValue();
                    if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
                        holder.itemContent.setBackgroundResource(outValue.resourceId);
                    }
                    holder.itemContent.setBackgroundTintList(ColorStateList.valueOf(
                            resolveAttrColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0)));
                    holder.lastHighlightedName = highlightedFullName;
                }
            } else {
                if (holder.lastHighlightedName != null) {
                    holder.itemContent.setBackgroundTintList(null);
                    holder.lastHighlightedName = null;
                    holder.lastBackgroundRes = -2;
                }
                if (holder.lastBackgroundRes != 0) {
                    TypedValue outValue = new TypedValue();
                    context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
                    holder.itemContent.setBackgroundResource(outValue.resourceId);
                    holder.lastBackgroundRes = 0;
                }
            }
        }

        // 4b. Visited results are dimmed so already-opened rows stand apart like hidden files (0.55f alpha).
        boolean visited = (isSearchList || isHistory) && isOpened(node);
        float wantedAlpha = visited ? 0.55f : 1.0f;
        holder.itemView.setAlpha(wantedAlpha);
        if (holder.itemContent != null) holder.itemContent.setAlpha(wantedAlpha);
        int wantedTextColor = visited ? openedTextColorResolved : defaultTextColor;
        if (holder.name != null) {
            holder.name.setAlpha(wantedAlpha);
            if (holder.name.getCurrentTextColor() != wantedTextColor) {
                holder.name.setTextColor(wantedTextColor);
            }
        }
        if (holder.subtitle != null) {
            holder.subtitle.setAlpha(wantedAlpha);
        }

        // 5. Indentation
        int arrowWidth = (int) (14 * density);
        int itemPaddingLeft = (int) (4 * density);
        int checkboxWidth = (isSelectionMode ? (int) (28 * density) : 0);
        int iconWidth = (int) (28 * density); // 20dp + 4dp margin each side
        int textPadding = (int) (6 * density);

        // Slightly reduced indent to balance alignment
        int indentPerLevel = (int) (24 * density);

        int depth = node.getDepth();
        int indent;

        if (isSearchList) {
            if (type == TYPE_CLASS) {
                // Indent search results by one full level to separate from root folders
                indent = indentPerLevel;
            } else if (type == TYPE_SNIPPET) {
                // Align Snippet text with Class text
                //  starts at: Indent(24) + Checkbox + IconWidth(28) + Padding(6)
                indent = indentPerLevel + checkboxWidth + iconWidth;
            } else {
                indent = 0;
            }
        } else if (isHistory) {
            indent = 0;
        } else {
            // Main Tree
            indent = depth * indentPerLevel;
            if (type != TYPE_DIRECTORY) {
                indent += arrowWidth;
            }
        }

        int topBottomPadding = (type == TYPE_SNIPPET) ? 4 : 2;
        if (holder.lastIndent != indent || holder.lastTopBottomPadding != topBottomPadding) {
            ViewGroup.LayoutParams lp = holder.indentSpacer.getLayoutParams();
            if (lp.width != indent) {
                lp.width = indent;
                holder.indentSpacer.setLayoutParams(lp);
            }

            holder.itemContent.setPadding(itemPaddingLeft, topBottomPadding, (int) (24 * density), topBottomPadding);
            holder.lastIndent = indent;
            holder.lastTopBottomPadding = topBottomPadding;
        }

        // Divider visibility logic
        boolean showDivider = false;
        if (isSearchList) {
            if (type == TYPE_CLASS || type == TYPE_SNIPPET) {
                showDivider = true;
                // If next node exists and is a directory, hide divider to avoid "divider before folder"
                if (position + 1 < visibleNodes.size()) {
                    if (visibleNodes.get(position + 1).isDirectory()) {
                        showDivider = false;
                    }
                }
            }
        }
        if (holder.divider.getVisibility() != (showDivider ? View.VISIBLE : View.GONE)) {
            holder.divider.setVisibility(showDivider ? View.VISIBLE : View.GONE);
        }

        // Align divider with text
        if (showDivider) {
             // Text starts after: checkbox + icon + textPadding
             int textStartOffset = checkboxWidth + (type != TYPE_SNIPPET ? iconWidth : 0) + textPadding + itemPaddingLeft;
             if (holder.lastDividerMargin != textStartOffset) {
                 LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) holder.divider.getLayoutParams();
                 dlp.leftMargin = textStartOffset;
                 dlp.rightMargin = (int) (16 * density);
                 holder.divider.setLayoutParams(dlp);
                 holder.lastDividerMargin = textStartOffset;
             }
        }

        // 6. Checkbox
        if (isSelectionMode) {
            if (holder.checkBox.getVisibility() != View.VISIBLE) holder.checkBox.setVisibility(View.VISIBLE);
            holder.checkBox.setOnCheckedChangeListener(null);
            if (type == TYPE_DIRECTORY) {
                CheckState state = getCheckState(node);
                if (state == CheckState.PARTIAL) {
                    holder.checkBox.setButtonDrawable(R.drawable.ic_checkbox_partial);
                    holder.checkBox.setChecked(true);
                } else {
                    holder.checkBox.setButtonDrawable(holder.defaultCheckBoxDrawable);
                    holder.checkBox.setChecked(state == CheckState.CHECKED);
                }
            } else {
                holder.checkBox.setButtonDrawable(holder.defaultCheckBoxDrawable);
                holder.checkBox.setChecked(node.isChecked());
            }
        } else {
            if (holder.checkBox.getVisibility() != View.GONE) holder.checkBox.setVisibility(View.GONE);
        }
    }

    private void highlightSnippet(TextView textView, TreeNode node, String query) {
        String text = node.getName();
        String lowerQuery = (query != null && !query.isEmpty()) ? query.toLowerCase() : null;
        int firstMatch = lowerQuery != null ? text.toLowerCase().indexOf(lowerQuery) : -1;

        if (firstMatch != -1) {
            // Priority to highlighted part: center it in the snippet
            int contextBefore = 40;
            int contextAfter = 60;
            int startLimit = Math.max(0, firstMatch - contextBefore);
            int endLimit = Math.min(text.length(), firstMatch + query.length() + contextAfter);

            String prefix = (startLimit > 0) ? "..." : "";
            String suffix = (endLimit < text.length()) ? "..." : "";
            String displayText = prefix + text.substring(startLimit, endLimit).replace("\n", " ").replace("\r", " ") + suffix;

            int matchColor = ContextCompat.getColor(context,
                    isLightTheme() ? R.color.dex_search_match_highlight_light : R.color.dex_search_match_highlight_dark);
            SpannableString spannable = new SpannableString(displayText);
            String lowerDisplay = displayText.toLowerCase();
            int s = 0;
            while ((s = lowerDisplay.indexOf(lowerQuery, s)) != -1) {
                spannable.setSpan(new BackgroundColorSpan(matchColor), s, s + query.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                s += query.length();
            }
            node.setCachedSpannedName(spannable);
            textView.setText(spannable);
        } else {
            String cleanText = text.replace("\n", " ").replace("\r", " ");
            node.setCachedSpannedName(cleanText);
            textView.setText(cleanText);
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private void handleLongClick(View v, TreeNode node, int pos) {
        Haptics.perform(v, isSelectionMode
                ? Haptics.Event.SELECTION
                : Haptics.Event.LONG_PRESS);
        if (isSelectionMode) {
            if (initialLongPressPosition == -1) {
                initialLongPressPosition = pos;
                TreeHelper.setCheckedRecursive(node, true);
                notifyDataSetChanged();
            } else {
                int start = Math.min(initialLongPressPosition, pos);
                int end = Math.max(initialLongPressPosition, pos);
                for (int i = start; i <= end; i++) {
                    TreeHelper.setCheckedRecursive(visibleNodes.get(i), true);
                }
                initialLongPressPosition = -1;
                notifyDataSetChanged();
            }
            if (listener != null) {
                listener.onSelectionChanged(getSelectedNodes().size());
            }
        } else {
            if (isHistory) {
                showHistoryPopupMenu(v, node, pos);
            } else if (isModifiedList) {
                if (!node.isDirectory()) showModifiedPopupMenu(v, node);
            } else if (isSearchList) {
                if (!node.isDirectory()) {
                    if (node.isSnippet()) {
                        showSnippetPopupMenu(v, node);
                    } else {
                        showSearchPopupMenu(v, node);
                    }
                }
            } else {
                showPopupMenu(v, node, pos);
            }
        }
    }

    private boolean isNodeDeleted(TreeNode node) {
        return ((DexEditorActivity) context).classTree != null && !((DexEditorActivity) context).classTree.getClassMap().containsKey(node.getFullName());
    }

    private boolean isNodeDeletedCached(TreeNode node) {
        String fullName = node.getFullName();
        Boolean deleted = deletedStateCache.get(fullName);
        if (deleted == null) {
            deleted = ((DexEditorActivity) context).classTree != null && !((DexEditorActivity) context).classTree.getClassMap().containsKey(fullName);
            deletedStateCache.put(fullName, deleted);
        }
        return deleted;
    }

    private void showSearchPopupMenu(View view, TreeNode node) {
        boolean isDeleted = isNodeDeleted(node);
        PopupMenus.show(view, menu -> {
            menu.add("Copy");
            if (!isDeleted) {
                menu.add("Locate");
            }
            menu.add("Remove from search result");
        }, item -> {
            switch (Objects.requireNonNull(item.getTitle()).toString()) {
                case "Copy":
                   showCopySubMenu(view, node);
                    break;
                case "Locate":
                    if (listener != null) listener.onLocate(node);
                    break;
                case "Remove from search result":
                    if (listener != null) listener.onNodeDeleted(node);
                    break;
            }
            return true;
        });
    }

    private void showSnippetPopupMenu(View view, TreeNode node) {
        if (!(context instanceof DexEditorActivity activity)) return;
        String encMethod = node.getEnclosingMethod();
        PopupMenus.show(view, menu -> {
            if (encMethod != null && !encMethod.isEmpty()) {
                menu.add(0, 1, 0, context.getString(R.string.trace_to_method) + " (" + encMethod + ")");
                menu.add(0, 2, 1, context.getString(R.string.trace_method_callers));
                menu.add(0, 3, 2, context.getString(R.string.decompile_method_java));
            }
            menu.add(0, 4, 3, context.getString(android.R.string.copy));
        }, item -> {
            switch (item.getItemId()) {
                case 1:
                    int targetLine = node.getMethodLineNumber() >= 0 ? node.getMethodLineNumber() : node.getLineNumber();
                    activity.openSearchResultAtLine(node.getFullName(), targetLine, -1, null);
                    break;
                case 2:
                    if (encMethod != null) {
                        activity.traceMethodCallers(node.getFullName(), encMethod);
                    }
                    break;
                case 3:
                    if (encMethod != null) {
                        activity.decompileMethodToJava(node.getFullName(), encMethod);
                    }
                    break;
                case 4:
                    CopyUtil.copyToClipboard(activity, node.getName());
                    break;
            }
            return true;
        });
    }

    private void showDeletedPrompt(TreeNode node, int position) {
        AlertDialog deletedDialog = DialogUtil.showHorizontal(BaseDialog.builder(context)
                .setTitle(R.string.class_deleted)
                .setMessage(context.getString(R.string.class_del, context.getString(isHistory ? R.string.history : R.string.search_results)))
                .setPositiveButton(context.getString(R.string.remove), (dialog, which) -> {
                    visibleNodes.remove(position);
                    rootNodes.remove(node);
                    notifyItemRemoved(position);
                    if (listener != null) listener.onNodeDeleted(node);
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(deletedDialog);
    }

    /**
     * Determines the check state of a node.
     * For folders, it looks at the children to decide if it's checked, unchecked, or partially checked.
     */
    private CheckState getCheckState(TreeNode node) {
        if (!node.isDirectory()) {
            return node.isChecked() ? CheckState.CHECKED : CheckState.UNCHECKED;
        }

        List<TreeNode> children = node.getChildren();
        if (children.isEmpty()) {
            return node.isChecked() ? CheckState.CHECKED : CheckState.UNCHECKED;
        }

        boolean hasChecked = false;
        boolean hasUnchecked = false;
        boolean hasPartial = false;

        for (TreeNode child : children) {
            CheckState state = getCheckState(child);
            if (state == CheckState.PARTIAL) {
                hasPartial = true;
                break;
            }
            if (state == CheckState.CHECKED) hasChecked = true;
            else if (state == CheckState.UNCHECKED) hasUnchecked = true;
        }

        if (hasPartial || (hasChecked && hasUnchecked)) {
            return CheckState.PARTIAL;
        }
        if (hasChecked) return CheckState.CHECKED;
        return CheckState.UNCHECKED;
    }

    @SuppressLint("NotifyDataSetChanged")
    private void toggleChecked(TreeNode node) {
        boolean newState;
        CheckState currentState = getCheckState(node);
        if (node.isDirectory()) {
            newState = currentState != CheckState.CHECKED;
        } else {
            newState = !node.isChecked();
        }
        TreeHelper.setCheckedRecursive(node, newState);

        // Update parent states if needed
        updateParentCheckState(node);

        notifyDataSetChanged();

        int selectedCount = getSelectedNodes().size();
        if (listener != null) {
            listener.onSelectionChanged(selectedCount);
        }

        // Auto-cancel selection mode if nothing is selected
        if (isSelectionMode && selectedCount == 0) {
            setSelectionMode(false);
        }
    }

    private void updateParentCheckState(TreeNode node) {
        TreeNode parent = node.getParent();
        if (parent == null) return;

        // Note: The UI check state for folders is calculated dynamically in onBindViewHolder
        // via getCheckState(), so we don't strictly need to set isChecked on folder nodes,
        // but it's good practice for consistency.
        updateParentCheckState(parent);
    }

    public List<TreeNode> getSelectedNodes() {
        List<TreeNode> selected = new ArrayList<>();
        findSelectedNodesRecursive(rootNodes, selected);
        return selected;
    }

    private void findSelectedNodesRecursive(List<TreeNode> nodes, List<TreeNode> result) {
        for (TreeNode node : nodes) {
            CheckState state = getCheckState(node);
            if (state == CheckState.CHECKED) {
                result.add(node);
            } else if (state == CheckState.PARTIAL) {
                findSelectedNodesRecursive(node.getChildren(), result);
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void invertSelection() {
        invertSelectionRecursive(rootNodes);
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged(getSelectedNodes().size());
        }
    }

    private void invertSelectionRecursive(List<TreeNode> nodes) {
        for (TreeNode node : nodes) {
            node.setChecked(!node.isChecked());
            if (!node.getChildren().isEmpty()) {
                invertSelectionRecursive(node.getChildren());
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void clearAllSelection() {
        TreeHelper.clearSelectionRecursive(rootNodes);
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged(0);
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private void showModifiedPopupMenu(View view, TreeNode node) {
        boolean isDeleted = isNodeDeleted(node);
        PopupMenus.show(view, menu -> {
            menu.add(0, 0, 0, "Copy");
            if (!isDeleted) {
                menu.add(0, 1, 0, "Locate");
            }
        }, item -> {
            int id = item.getItemId();
            if (id == 0) {
                showCopySubMenu(view, node);
            } else if (id == 1) {
                if (listener != null) listener.onLocate(node);
            }
            return true;
        });
    }

    @SuppressLint("NotifyDataSetChanged")
    private void showHistoryPopupMenu(View view, TreeNode node, int position) {
        boolean isDeleted = isNodeDeleted(node);
        PopupMenus.show(view, menu -> {
            menu.add(0, 0, 0, "Copy").setActionView(null);
            if (!isDeleted) {
                menu.add(0, 1, 0, "Locate");
            }
            menu.add(0, 2, 0, "Delete");
        }, item -> {
            int id = item.getItemId();
            if (id == 0) {
                showCopySubMenu(view, node);
            } else if (id == 1) {
                if (listener != null) listener.onLocate(node);
            } else if (id == 2) {
                visibleNodes.remove(position);
                rootNodes.remove(node);
                notifyItemRemoved(position);
                if (listener != null) listener.onNodeDeleted(node);
            }
            return true;
        });
    }

    private void showCopySubMenu(View view, TreeNode node) {
        String full = node.getFullName(); // com/hello/MainActivity
        String name = node.getName(); // MainActivity
        PopupMenus.show(view, menu -> {
            menu.add(name);
            menu.add(full.replace("/", "."));
            menu.add(full);
            menu.add("L" + full + ";");
        }, item -> {
            String text = Objects.requireNonNull(item.getTitle()).toString();
            CopyUtil.copyToClipboard((Activity) context, text);
            return true;
        });
    }

    private static final int MENU_SEARCH = 1;
    private static final int MENU_COPY = 2;
    private static final int MENU_ADD = 3;
    private static final int MENU_DELETE = 4;
    private static final int MENU_RENAME = 5;
    private static final int MENU_BATCH = 6;

    @SuppressLint("NotifyDataSetChanged")
    private void showPopupMenu(View view, TreeNode node, int position) {
        // Localized titles dispatched by item id (never by title text).
        PopupMenus.show(view, menu -> {
            if (node.isDirectory()) {
                menu.add(Menu.NONE, MENU_SEARCH, 0, R.string.search);
            } else {
                menu.add(Menu.NONE, MENU_COPY, 0, R.string.copy);
            }
            menu.add(Menu.NONE, MENU_ADD, 0, R.string.add);
            menu.add(Menu.NONE, MENU_DELETE, 0, R.string.delete);
            menu.add(Menu.NONE, MENU_RENAME, 0, R.string.rename);
            menu.add(Menu.NONE, MENU_BATCH, 0, R.string.batch_operations);
        }, item -> {
            switch (item.getItemId()) {
                case MENU_SEARCH:
                    if (listener != null) listener.onSearch(node);
                    break;
                case MENU_COPY:
                    showCopySubMenu(view, node);
                    break;
                case MENU_DELETE:
                    showDeleteDialog(node, position);
                    break;
                case MENU_RENAME:
                    if (listener != null) listener.onRename(node);
                    break;
                case MENU_ADD:
                    if (listener != null) listener.onAddClass(node);
                    break;
                case MENU_BATCH:
                    isSelectionMode = true;
                    TreeHelper.setCheckedRecursive(node, true);
                    notifyDataSetChanged();
                    if (listener != null) {
                        listener.onSelectionChanged(getSelectedNodes().size());
                    }
                    break;
                default:
                    break;
            }
            return true;
        });
    }

    private void showDeleteDialog(TreeNode node, int position) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        builder.setTitle(R.string.delete);


        builder.setMessage(context.getString(R.string.confirm_delete_f, context.getString(node.isDirectory() ? R.string.folder : R.string.class_label) + ": " + node.getName()));
        builder.setPositiveButton(R.string.delete, (dialog, which) -> {
            if (listener != null) {
                listener.onNodeDeleted(node);
                removeItem(node, position);
            }
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        DialogUtil.applyAppFont(DialogUtil.showHorizontal(builder));
    }


    private void removeItem(TreeNode node, int position) {
        deletedStateCache.remove(node.getFullName());
        TreeNode parent = node.getParent();
        if (parent != null) {
            parent.getChildren().remove(node);
            removeEmptyParentsRecursive(parent);
        } else {
            rootNodes.remove(node);
        }
        refreshVisibleNodes();
    }

    private void removeEmptyParentsRecursive(TreeNode node) {
        deletedStateCache.remove(node.getFullName());
        if (node.isDirectory() && node.getChildren().isEmpty()) {
            TreeNode parent = node.getParent();
            if (parent != null) {
                parent.getChildren().remove(node);
                removeEmptyParentsRecursive(parent);
            } else {
                rootNodes.remove(node);
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    public void removeSelectedNodes() {
        // Remove from rootNodes recursively
        deletedStateCache.clear();
        removeSelectedRecursive(rootNodes);
        refreshVisibleNodes();
    }

    private void removeSelectedRecursive(List<TreeNode> nodes) {
        Iterator<TreeNode> it = nodes.iterator();
        while (it.hasNext()) {
            TreeNode node = it.next();
            CheckState state = getCheckState(node);
            if (state == CheckState.CHECKED) {
                it.remove();
            } else if (state == CheckState.PARTIAL) {
                if (!node.getChildren().isEmpty()) {
                    removeSelectedRecursive(node.getChildren());
                    // After cleaning children, if directory is empty, remove it
                    if (node.getChildren().isEmpty()) {
                        it.remove();
                    }
                }
            }
        }
    }

    public boolean isSelectionMode() {
        return isSelectionMode;
    }

    @SuppressLint("NotifyDataSetChanged")
    public void setSelectionMode(boolean selectionMode) {
        isSelectionMode = selectionMode;
        initialLongPressPosition = -1;
        if (!selectionMode) {
            TreeHelper.clearSelectionRecursive(rootNodes);
        }
        notifyDataSetChanged();
    }

    private void toggleNode(TreeNode node, int position) {
        if (node.isExpanded()) {
            collapseNode(node, position);
        } else {
            expandNode(node, position);
        }
        notifyItemChanged(position);
    }

    /**
     * Expands a node and inserts its children into the visible list.
     */
    private void expandNode(TreeNode node, int position) {
        node.setExpanded(true);
        List<TreeNode> toAdd = new ArrayList<>();
        getChildrenRecursive(node, toAdd, node.getDepth() + 1);
        if (!toAdd.isEmpty()) {
            visibleNodes.addAll(position + 1, toAdd);
            notifyItemRangeInserted(position + 1, toAdd.size());
        }
    }

    private void getChildrenRecursive(TreeNode parent, List<TreeNode> result, int currentDepth) {
        if (parent.getChildren() == null) return;
        for (TreeNode child : parent.getChildren()) {
            child.setDepth(currentDepth);
            result.add(child);
            if (child.isExpanded()) {
                getChildrenRecursive(child, result, currentDepth + 1);
            }
        }
    }

    /**
     * Collapses a node and removes all its descendants from the visible list.
     */
    private void collapseNode(TreeNode node, int position) {
        node.setExpanded(false);
        int nextPos = position + 1;
        int count = 0;
        while (nextPos < visibleNodes.size() && isDescendant(node, visibleNodes.get(nextPos))) {
            visibleNodes.remove(nextPos);
            count++;
        }

        if (count > 0) {
            notifyItemRangeRemoved(position + 1, count);
        }
    }

    private boolean isDescendant(TreeNode parent, TreeNode node) {
        TreeNode p = node.getParent();
        while (p != null) {
            if (p == parent) return true;
            p = p.getParent();
        }
        return false;
    }

    @Override
    public int getItemCount() {
        return visibleNodes.size();
    }

    private enum CheckState {
        CHECKED, UNCHECKED, PARTIAL
    }

    public interface OnNodeClickListener {
        void onNodeClick(TreeNode node);

        void onNodeDeleted(TreeNode node);

        void onSelectionChanged(int count);

        default void onLocate(TreeNode node) {
        }

        default void onCopyName(TreeNode node) {
        }

        default void onSearch(TreeNode node) {
        }

        default void onAddClass(TreeNode node) {
        }

        default void onRename(TreeNode node) {
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView subtitle;
        final TextView smaliSymbol;
        final ImageView icon;
        final ImageView arrow;
        final CheckBox checkBox;
        final FrameLayout iconBackground;
        final LinearLayout itemContent;
        final View divider;
        final View indentSpacer;
        final Drawable defaultCheckBoxDrawable;

        // Cache last values to avoid redundant layout triggers
        int lastIndent = -1;
        int lastTopBottomPadding = -1;
        int lastDividerMargin = -1;
        int lastBackgroundType = -1;
        int lastBackgroundRes = -2;
        CharSequence lastName = null;
        String lastHighlightedName = null;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            itemContent = itemView.findViewById(R.id.item_content);
            name = itemView.findViewById(R.id.name);
            subtitle = itemView.findViewById(R.id.subtitle);
            smaliSymbol = itemView.findViewById(R.id.smaliSymbol);
            icon = itemView.findViewById(R.id.imageview1);
            arrow = itemView.findViewById(R.id.arrow);
            checkBox = itemView.findViewById(R.id.checkbox);
            iconBackground = itemView.findViewById(R.id.icon_background);
            divider = itemView.findViewById(R.id.divider);
            indentSpacer = itemView.findViewById(R.id.indent_spacer);
            defaultCheckBoxDrawable = CompoundButtonCompat.getButtonDrawable(checkBox);
        }
    }
}
