package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMultiSelection;

/**
 * Multi-choice adapter rendered inside the exposed dropdown menus. Values not
 * present in the APK are never added here, so users can only pick real specs.
 */
final public class Aapt2MultiSelectAdapter extends BaseAdapter implements Filterable {
    private final Context context;
    private final ApkOptMultiSelection selection;
    private final List<String> visible = new ArrayList<>();

    public Aapt2MultiSelectAdapter(Context context, List<String> values) {
        this.context = context;
        this.selection = ServiceLocator.get().apkOptMultiSelectionFactory().create(values);
        this.visible.addAll(this.selection.getItems());
    }

    public void setSelected(List<String> values) {
        selection.setSelected(values);
        notifyDataSetChanged();
    }

    public List<String> getSelected() {
        return selection.getSelected();
    }

    public List<String> getItems() {
        return selection.getItems();
    }

    public String getValue() {
        return selection.getValue();
    }

    public void toggleAt(int position) {
        if (position < 0 || position >= visible.size()) return;
        selection.toggleAt(position);
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return visible.size();
    }

    @Override
    public String getItem(int position) {
        return visible.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.aapt2_dropdown_item, parent, false);
        }
        String value = getItem(position);
        CheckBox check = view.findViewById(R.id.aapt2_dropdown_check);
        TextView label = view.findViewById(R.id.aapt2_dropdown_label);
        label.setText(value);
        check.setChecked(selection.isSelected(value));
        return view;
    }

    /** AutoCompleteTextView applies a filter after setText; keep every row visible. */
    @Override
    public Filter getFilter() {
        return new Filter() {
            @Override
            protected FilterResults performFiltering(CharSequence constraint) {
                FilterResults results = new FilterResults();
                List<String> items = selection.getItems();
                results.values = new ArrayList<>(items);
                results.count = items.size();
                return results;
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void publishResults(CharSequence constraint, FilterResults results) {
                visible.clear();
                visible.addAll((List<String>) results.values);
                notifyDataSetChanged();
            }
        };
    }
}
