package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.annotation.SuppressLint;
import android.content.res.ColorStateList;
import android.graphics.LightingColorFilter;
import android.os.Build;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.GraphFragment;
import androidx.core.view.GravityCompat;
import androidx.recyclerview.widget.RecyclerView;
import io.github.abdurazaaqmohammed.MPManager.R;

public class DexTabsAdapter extends RecyclerView.Adapter<DexTabsAdapter.ViewHolder> {
        private int swipedPosition = -1;
    private final DexEditorActivity activity;
    public DexTabsAdapter(DexEditorActivity activity) {
        this.activity = activity;
    }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.tab_item, parent, false);
            return new ViewHolder(view);
        }

        @SuppressLint("SetTextI18n")
        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, @SuppressLint("RecyclerView") int position) {
            int selectedColor = activity.themeColor(com.google.android.material.R.attr.colorPrimary, activity.onSurfaceColor());
            float swipeWidth = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 120, activity.getResources().getDisplayMetrics());

            // Reset sticky state
            holder.mainView.animate().cancel();
            holder.mainView.setTranslationX(position == swipedPosition ? swipeWidth : 0);

            DexEditorActivity.EditorTab tab = activity.tabs.get(position);
            boolean isSelected = (activity.viewPager.getVisibility() == View.VISIBLE && position == activity.currentTabIndex);
            holder.title.setText((tab.isModified ? "*" : "") + tab.title);
            int onSurface = activity.onSurfaceColor();
            holder.title.setTextColor(isSelected ? selectedColor : onSurface);

            holder.path.setVisibility(View.VISIBLE);
            holder.path.setText(tab.className);
            if (tab.type == 1) {
                holder.icon.setImageResource(R.drawable.ic_java_mt);
            } else if (tab.type == 2) {
                holder.icon.setImageResource(R.drawable.ic_flow_diagram);
            } else {
                holder.icon.setImageResource(R.drawable.ic_edit_mt);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                holder.icon.setImageTintList(ColorStateList.valueOf(isSelected ? selectedColor : onSurface));
            } else {
                holder.icon.setColorFilter(new LightingColorFilter(onSurface, isSelected ? selectedColor : onSurface));
            }

            holder.mainView.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos == RecyclerView.NO_POSITION) return;

                if (v.getTranslationX() != 0) {
                    v.animate().translationX(0).setDuration(150).start();
                    swipedPosition = -1;
                    return;
                }

                activity.searchOrigins.clear();
                activity.showEditor(currentPos);
                activity.drawerLayout.closeDrawer(GravityCompat.START);
            });

            holder.mainView.setOnTouchListener(new View.OnTouchListener() {
                private final int touchSlop = ViewConfiguration.get(activity.getApplicationContext()).getScaledTouchSlop();
                private float startX;
                private float initialX;
                private boolean isDragging = false;

                @SuppressLint("ClickableViewAccessibility")
                @Override
                public boolean onTouch(View v, MotionEvent event) {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            initialX = event.getRawX();
                            startX = v.getTranslationX();
                            isDragging = false;
                            break;
                        case MotionEvent.ACTION_MOVE:
                            float diff = event.getRawX() - initialX;
                            if (Math.abs(diff) > touchSlop || isDragging) {
                                isDragging = true;
                                v.setTranslationX(Math.max(0, Math.min(startX + diff, swipeWidth)));
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                                return true;
                            }
                            break;
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            if (isDragging) {
                                float target = v.getTranslationX() > swipeWidth / 3 ? swipeWidth : 0;
                                v.animate().translationX(target).setDuration(150).start();
                                int oldSwiped = swipedPosition;
                                swipedPosition = target > 0 ? holder.getBindingAdapterPosition() : -1;
                                if (oldSwiped != -1 && oldSwiped != swipedPosition) {
                                    notifyItemChanged(oldSwiped);
                                }
                                return true;
                            }
                            break;
                    }
                    return false;
                }
            });

            holder.menuView.setVisibility(View.VISIBLE);
            holder.menuClose.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION) {
                    swipedPosition = -1;
                    holder.mainView.setTranslationX(0);
                    activity.closeTab(currentPos);
                }
            });
            holder.menuLocate.setOnClickListener(v -> {
                int currentPos = holder.getBindingAdapterPosition();
                if (currentPos != RecyclerView.NO_POSITION) {
                    swipedPosition = -1;
                    holder.mainView.animate().translationX(0).setDuration(200).start();
                    activity.locateClass(activity.tabs.get(currentPos).className);
                    activity.drawerLayout.closeDrawers();
                }
            });

            // A soft material container tone instead of a hard-coded light blue, which
            // vanished against a light surface and glared against a dark one.
            holder.mainView.setBackgroundColor(isSelected
                    ? activity.themeColor(com.google.android.material.R.attr.colorSecondaryContainer, 0xFFD6E3F0)
                    : activity.surfaceColor());
        }

        public void closeOtherTabs(int index) {
            for (int i = activity.tabs.size() - 1; i >= 0; i--) {
                if (i != index) {
                    activity.closeTab(i);
                }
            }
            activity.updateDrawerMenuState();
        }

        public void closeAllTabs() {
            for (int i = activity.tabs.size() - 1; i >= 0; i--) {
                activity.closeTab(i);
            }
            activity.updateDrawerMenuState();
        }

        public void closeUnmodifiedTabs() {
            for (int i = activity.tabs.size() - 1; i >= 0; i--) {
                if (!activity.tabs.get(i).isModified) {
                    activity.closeTab(i);
                }
            }
            activity.updateDrawerMenuState();
        }

        public void closeTabsAbove(int index) {
            for (int i = index - 1; i >= 0; i--) {
                activity.closeTab(i);
            }
            activity.updateDrawerMenuState();
        }

        public void closeTabsBelow(int index) {
            for (int i = activity.tabs.size() - 1; i > index; i--) {
                activity.closeTab(i);
            }
            activity.updateDrawerMenuState();
        }

        @Override
        public int getItemCount() {
            return activity.tabs.size();
        }

        public static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView title;
            final TextView path;
            final ImageView icon;
            final View mainView;
            final View menuView;
            final ImageView menuClose;
            final ImageView menuLocate;

            public ViewHolder(View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.tab_title);
                path = itemView.findViewById(R.id.tab_path);
                icon = itemView.findViewById(R.id.tab_icon);
                mainView = itemView.findViewById(R.id.main_view);
                menuView = itemView.findViewById(R.id.menu_view);
                menuClose = itemView.findViewById(R.id.menu_close);
                menuLocate = itemView.findViewById(R.id.menu_locate);
            }
        }
    }

class TabAdapter extends FragmentStateAdapter {
    private final DexEditorActivity activity;
    public TabAdapter(@NonNull DexEditorActivity activity) {
        super(activity);
        this.activity = activity;
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        DexEditorActivity.EditorTab tab = activity.tabs.get(position);
        if (tab.type == 2) {
            return GraphFragment.newInstance(tab.className, tab.title, tab.subtitle, tab.content);
        }
        return UnifiedEditorFragment.newInstance(tab.className, tab.title, tab.content, tab.type);
    }

    @Override
    public int getItemCount() {
        return activity.tabs.size();
    }

    @Override
    public long getItemId(int position) {
        return activity.tabs.get(position).id;
    }

    @Override
    public boolean containsItem(long itemId) {
        for (DexEditorActivity.EditorTab tab : activity.tabs) {
            if (tab.id == itemId) return true;
        }
        return false;
    }
}
