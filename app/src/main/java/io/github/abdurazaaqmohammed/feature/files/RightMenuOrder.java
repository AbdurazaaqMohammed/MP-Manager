package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;

public final class RightMenuOrder {

    public static final String FILTER = "filter";
    public static final String SEARCH = "search";
    public static final String XML_SEARCH = "xml_search";
    public static final String BATCH_REPLACE = "batch_replace";
    public static final String AXML_REPLACE = "axml_replace";
    public static final String SEARCH_RESULTS = "search_results";
    public static final String CLEAR_SEARCH = "clear_search";
    public static final String MINIMIZED_PROCESSES = "minimized_processes";
    public static final String TASKS = "tasks";
    public static final String SELECT_ALL = "select_all";
    public static final String SORT = "sort";
    public static final String SHOW_SYSTEM_HIDDEN = "show_system_hidden";
    public static final String SHOW_MANUAL_HIDDEN = "show_manual_hidden";
    public static final String SHOW_FOLDER_SIZE = "show_folder_size";
    public static final String ADD_BOOKMARK = "add_bookmark";
    public static final String SET_AS_HOME = "set_as_home";
    public static final String SWAP_PANES = "swap_panes";
    public static final String RESIZE_PANES = "resize_panes";
    public static final String COMPARE_FOLDERS = "compare_folders";
    public static final String PREFERENCES = "preferences";
    public static final String EXIT = "exit";

    public static final String SECTION_SEARCH = "search";
    public static final String SECTION_VIEW = "view";
    public static final String SECTION_WORKSPACE = "workspace";
    public static final String SECTION_APP = "app";

    public static final String[] DEFAULT_SECTION_ORDER = {
            SECTION_SEARCH,
            SECTION_VIEW,
            SECTION_WORKSPACE,
            SECTION_APP
    };

    public static final String[] DEFAULT_ORDER = {
            FILTER,
            SEARCH,
            XML_SEARCH,
            BATCH_REPLACE,
            AXML_REPLACE,
            SEARCH_RESULTS,
            CLEAR_SEARCH,
            MINIMIZED_PROCESSES,
            TASKS,
            SELECT_ALL,
            SORT,
            COMPARE_FOLDERS,
            SHOW_SYSTEM_HIDDEN,
            SHOW_MANUAL_HIDDEN,
            SHOW_FOLDER_SIZE,
            ADD_BOOKMARK,
            SET_AS_HOME,
            SWAP_PANES,
            RESIZE_PANES,
            PREFERENCES,
            EXIT
    };

    public record MenuItem(String id, String label) {}

    private RightMenuOrder() {}

    private static AppSettingsPrefsPort appSettingsPrefs() {
        return ServiceLocator.get().appSettingsPrefs();
    }

    /**
     * Opens the default preference store by name for string-set keys. The name
     * matches the default settings file, so reads and writes stay byte-identical.
     */
    private static UiStorePort.Store defaultStore(Context context) {
        return ServiceLocator.get().uiStore().open(context.getPackageName() + "_preferences");
    }

    public static List<String> load(Context context) {
        List<String> order = new ArrayList<>();
        try {
            String saved = appSettingsPrefs().getString("right_menu_order", "");
            if (saved != null && !saved.isEmpty()) {
                for (String id : saved.split(",")) {
                    id = id.trim();
                    if (!id.isEmpty() && !order.contains(id)) order.add(id);
                }
            }
        } catch (Exception ignored) {}

        for (String id : DEFAULT_ORDER) {
            if (!order.contains(id)) order.add(id);
        }
        return order;
    }

    public static void save(Context context, List<String> order) {
        if (order == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        appSettingsPrefs().putString("right_menu_order", sb.toString());
    }

    public static Set<String> getHiddenIds(Context context) {
        try {
            Set<String> set = defaultStore(context).getStringSet("right_menu_hidden_ids", null);
            if (set != null) return new HashSet<>(set);
        } catch (Exception ignored) {}
        return new HashSet<>();
    }

    public static void setHiddenIds(Context context, Set<String> hiddenIds) {
        try {
            defaultStore(context).edit()
                    .putStringSet("right_menu_hidden_ids", hiddenIds == null ? new HashSet<>() : new HashSet<>(hiddenIds))
                    .apply();
        } catch (Exception ignored) {}
    }

    public static String sectionFor(String id) {
        if (id == null) return SECTION_APP;
        switch (id) {
            case FILTER:
            case SEARCH:
            case XML_SEARCH:
            case BATCH_REPLACE:
            case AXML_REPLACE:
            case SEARCH_RESULTS:
            case CLEAR_SEARCH:
                return SECTION_SEARCH;
            case SORT:
            case SELECT_ALL:
            case COMPARE_FOLDERS:
            case SHOW_FOLDER_SIZE:
            case SHOW_SYSTEM_HIDDEN:
            case SHOW_MANUAL_HIDDEN:
                return SECTION_VIEW;
            case MINIMIZED_PROCESSES:
            case TASKS:
            case ADD_BOOKMARK:
            case SET_AS_HOME:
            case SWAP_PANES:
            case RESIZE_PANES:
                return SECTION_WORKSPACE;
            case PREFERENCES:
            case EXIT:
            default:
                return SECTION_APP;
        }
    }

    public static String sectionLabelFor(Context context, String section) {
        if (section == null) return "";
        switch (section) {
            case SECTION_SEARCH:
                return context.getString(R.string.right_menu_section_search);
            case SECTION_VIEW:
                return context.getString(R.string.right_menu_section_view);
            case SECTION_WORKSPACE:
                return context.getString(R.string.right_menu_section_workspace);
            case SECTION_APP:
            default:
                return context.getString(R.string.right_menu_section_app);
        }
    }

    public static List<String> loadSectionOrder(Context context) {
        List<String> order = new ArrayList<>();
        try {
            String saved = appSettingsPrefs().getString("right_menu_section_order", "");
            if (saved != null && !saved.isEmpty()) {
                for (String section : saved.split(",")) {
                    section = section.trim();
                    if (!section.isEmpty() && isKnownSection(section) && !order.contains(section)) {
                        order.add(section);
                    }
                }
            }
        } catch (Exception ignored) {}
        for (String section : DEFAULT_SECTION_ORDER) {
            if (!order.contains(section)) order.add(section);
        }
        return order;
    }

    private static boolean isKnownSection(String section) {
        for (String s : DEFAULT_SECTION_ORDER) {
            if (s.equals(section)) return true;
        }
        return false;
    }

    public static void saveSectionOrder(Context context, List<String> order) {
        if (order == null) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        appSettingsPrefs().putString("right_menu_section_order", sb.toString());
    }

    public static Set<String> getCollapsedSections(Context context) {
        try {
            Set<String> set = defaultStore(context).getStringSet("right_menu_collapsed_sections", null);
            if (set != null) return new HashSet<>(set);
        } catch (Exception ignored) {}
        return new HashSet<>();
    }

    public static void setCollapsedSections(Context context, Set<String> collapsed) {
        try {
            defaultStore(context).edit()
                    .putStringSet("right_menu_collapsed_sections", collapsed == null ? new HashSet<>() : new HashSet<>(collapsed))
                    .apply();
        } catch (Exception ignored) {}
    }

    public static void resetAll(Context context) {
        save(context, new ArrayList<>(Arrays.asList(DEFAULT_ORDER)));
        setHiddenIds(context, new HashSet<>());
        saveSectionOrder(context, new ArrayList<>(Arrays.asList(DEFAULT_SECTION_ORDER)));
        setCollapsedSections(context, new HashSet<>());
    }

    public static String labelFor(Context context, String id) {
        if (id == null) return "";
        switch (id) {
            case FILTER: return context.getString(R.string.filter);
            case SEARCH: return context.getString(R.string.search);
            case XML_SEARCH: return context.getString(R.string.xml_search);
            case BATCH_REPLACE: return context.getString(R.string.batch_replace);
            case AXML_REPLACE: return context.getString(R.string.axml_replace);
            case SEARCH_RESULTS: return context.getString(R.string.search_results);
            case CLEAR_SEARCH: return context.getString(R.string.clear_search_results);
            case MINIMIZED_PROCESSES: return context.getString(R.string.minimized_processes);
            case TASKS: return context.getString(R.string.tasks);
            case SELECT_ALL: return context.getString(R.string.menu_select_all);
            case SORT: return context.getString(R.string.sort);
            case SHOW_SYSTEM_HIDDEN: return context.getString(R.string.menu_show_system_hidden);
            case SHOW_MANUAL_HIDDEN: return context.getString(R.string.menu_show_manual_hidden);
            case SHOW_FOLDER_SIZE: return context.getString(R.string.show_folder_size);
            case ADD_BOOKMARK: return context.getString(R.string.menu_add_bookmark);
            case SET_AS_HOME: return context.getString(R.string.set_as_home);
            case SWAP_PANES: return context.getString(R.string.menu_swap_panes);
            case RESIZE_PANES: return context.getString(R.string.resize_panes);
            case COMPARE_FOLDERS: return context.getString(R.string.compare_folders);
            case PREFERENCES: return context.getString(R.string.preferences);
            case EXIT: return context.getString(R.string.exit);
            default: return id;
        }
    }

    public static int iconFor(String id) {
        if (id == null) return R.drawable.baseline_info_24;
        switch (id) {
            case FILTER: return R.drawable.baseline_filter_list_24;
            case SEARCH:
            case XML_SEARCH: return R.drawable.baseline_search_24;
            case BATCH_REPLACE: return R.drawable.ic_search_replace;
            case AXML_REPLACE: return R.drawable.code_24px;
            case SEARCH_RESULTS: return R.drawable.ic_eye_mt;
            case CLEAR_SEARCH: return R.drawable.close_24px;
            case MINIMIZED_PROCESSES: return R.drawable.ic_arrow_up_mt;
            case TASKS: return R.drawable.baseline_task_24;
            case SELECT_ALL: return R.drawable.baseline_select_all_24;
            case SORT: return R.drawable.baseline_sort_24;
            case COMPARE_FOLDERS: return R.drawable.baseline_compare_24;
            case SHOW_SYSTEM_HIDDEN:
            case SHOW_MANUAL_HIDDEN: return R.drawable.visibility_off_24px;
            case SHOW_FOLDER_SIZE: return R.drawable.folder_24px;
            case ADD_BOOKMARK: return R.drawable.baseline_bookmark_24;
            case SET_AS_HOME: return R.drawable.baseline_home_24;
            case SWAP_PANES: return R.drawable.baseline_swap_horiz_24;
            case RESIZE_PANES: return R.drawable.ic_drag_vertical_24;
            case PREFERENCES: return R.drawable.baseline_settings_24;
            case EXIT: return R.drawable.baseline_exit_to_app_24;
            default: return R.drawable.baseline_info_24;
        }
    }
}
