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


 *     Please contact Krushna by email mt.modder.hub@gmail.com if you need
 *     additional information or have any questions
 */


package io.github.abdu.ui.editor.dex.activity;

import android.os.Bundle;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Objects;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.plugins.ext.EditorAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.EditorAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.editor.dex.updateSoraMenu.ItemMoveCallback;
import io.github.abdu.ui.editor.dex.updateSoraMenu.RecyclerViewAdapter;
import io.github.abdu.ui.editor.dex.updateSoraMenu.StartDragListener;
import io.github.abdurazaaqmohammed.plugins.ext.EditorAction;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;

/*
Author @developer-krushna
Code fixed comments by ChatGPT
*/

/**
 * Extends BaseActivity (like AIOverViewActivity, which shares this exact
 * CoordinatorLayout/Toolbar layout) so ThemeRegistry.applySaved() applies the
 * app-selected theme and night mode before super.onCreate() inflation. Without
 * it the screen followed the OS only, ignoring Dark/Black chosen in-app while
 * the OS stays light.
 */
public class EditFloatingMenusActivity extends BaseActivity implements StartDragListener {

    private ItemTouchHelper touchHelper;

    private RecyclerView recyclerView;

    @Override
    protected void onCreate(Bundle _savedInstanceState) {
        super.onCreate(_savedInstanceState);
        setContentView(R.layout.floating_menus_customize);
        initialize(_savedInstanceState);
        initializeLogic();
    }


    private void initialize(Bundle _savedInstanceState) {
        Toolbar _toolbar = findViewById(R.id._toolbar);
        setSupportActionBar(_toolbar);
        Objects.requireNonNull(getSupportActionBar()).setDisplayHomeAsUpEnabled(true);
        getSupportActionBar().setHomeButtonEnabled(true);
        _toolbar.setNavigationOnClickListener(_v -> onBackPressed());

        recyclerView = findViewById(R.id.recyclerView);
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        io.github.abdu.ui.common.components.MpFeedback.show(
                this, message, null);
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void initializeLogic() {
        setTitle(getString(R.string.edit_floating_menus));
        feedback(R.string.menu_seq);
        _load_shortcut_keys();
    }


	@Override
	public void requestDrag(RecyclerView.ViewHolder viewHolder) {
		touchHelper.startDrag(viewHolder);

	}

	private boolean insertMissingButton(ArrayList<HashMap<String, Object>> items, String id, String title, String afterId) {
		for (HashMap<String, Object> item : items) {
			if (id.equals(item.get("id"))) return false;
		}
		int at = items.size();
		if (afterId != null) {
			int anchor = indexOfMenuId(items, afterId);
			if (anchor < 0) anchor = indexOfMenuId(items, "panel_btn_paste");
			at = anchor >= 0 ? anchor + 1 : Math.min(3, items.size());
		}
		if (at < 0) at = 0;
		if (at > items.size()) at = items.size();
		HashMap<String, Object> entry = new HashMap<>();
		entry.put("id", id);
		entry.put("title", title);
		entry.put("disabled", false);
		items.add(at, entry);
		return true;
	}

	private int indexOfMenuId(ArrayList<HashMap<String, Object>> items, String id) {
		for (int i = 0; i < items.size(); i++) {
			if (id.equals(items.get(i).get("id"))) return i;
		}
		return -1;
	}


	public void _load_shortcut_keys() {
        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("editor_prefs");
        String jsonConfig = prefs.getString("menu_order", null);
        ArrayList<HashMap<String, Object>> menu_items = new Gson().fromJson(jsonConfig, new TypeToken<ArrayList<HashMap<String, Object>>>() {
        }.getType());
        if (menu_items == null) menu_items = new ArrayList<>();
        boolean changed = insertMissingButton(menu_items, "id_btn", "ID", "panel_btn_paste");
        changed |= insertMissingButton(menu_items, "goto_id_btn", "Goto ID", "id_btn");
        // Third-party editor actions: appended once so users can reorder,
        // disable, or hide them in this editor like built-ins.
        try {
            for (EditorAction ext : ExtensionRegistry.editorActions()) {
                if (ext == null || ext.id() == null) continue;
                String title = ext.title() == null || ext.title().isEmpty() ? ext.id() : ext.title();
                changed |= insertMissingButton(menu_items, ext.id(), title, null);
            }
        } catch (Exception ignored) {
        }
        // External (out-of-process) editor actions, same treatment.
        try {
            for (ExternalActions.Entry e
                    : ExternalActions.editorEntries(EditFloatingMenusActivity.this)) {
                if (e == null || e.id == null) continue;
                String title = e.title == null || e.title.isEmpty() ? e.id : e.title;
                changed |= insertMissingButton(menu_items, e.id, title, null);
            }
        } catch (Exception ignored) {
        }
        if (changed) {
            prefs.edit().putString("menu_order", new Gson().toJson(menu_items)).apply();
        }
        try {
            RecyclerViewAdapter mAdapter = new RecyclerViewAdapter(menu_items, this, this);
            ItemTouchHelper.Callback callback = new ItemMoveCallback(mAdapter);
            touchHelper = new ItemTouchHelper(callback);
            touchHelper.attachToRecyclerView(recyclerView);
            recyclerView.setAdapter(mAdapter);
            recyclerView.setLayoutManager(new LinearLayoutManager(this));
        } catch (Exception ignored) {

        }
    }

}
