package io.github.abdurazaaqmohammed.data.apk.optimize;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMultiSelection;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMultiSelectionFactory;

/** Creates selection models equivalent to the AAPT2 multi-select adapter's state. */
public final class ApkOptMultiSelectionFactoryImpl implements ApkOptMultiSelectionFactory {
    public ApkOptMultiSelectionFactoryImpl() {
    }

    @Override
    public ApkOptMultiSelection create(List<String> values) {
        return new SelectionModel(values);
    }

    private static final class SelectionModel implements ApkOptMultiSelection {
        private final List<String> all;
        private final Set<String> selected = new LinkedHashSet<>();

        SelectionModel(List<String> values) {
            this.all = values == null ? new ArrayList<String>() : new ArrayList<>(values);
        }

        @Override
        public void setSelected(List<String> values) {
            selected.clear();
            if (values != null) {
                for (String value : values) {
                    String match = match(value);
                    if (match != null) selected.add(match);
                }
            }
        }

        @Override
        public List<String> getSelected() {
            return new ArrayList<>(selected);
        }

        @Override
        public List<String> getItems() {
            return new ArrayList<>(all);
        }

        @Override
        public String getValue() {
            StringBuilder sb = new StringBuilder();
            boolean first = true;
            for (String value : selected) {
                if (!first) sb.append(',');
                sb.append(value);
                first = false;
            }
            return sb.toString();
        }

        @Override
        public void toggleAt(int position) {
            if (position < 0 || position >= all.size()) return;
            String value = all.get(position);
            if (!selected.remove(value)) selected.add(value);
        }

        @Override
        public boolean isSelected(String value) {
            return selected.contains(value);
        }

        @Override
        public boolean allSelected() {
            return count() > 0 && selected.size() == count();
        }

        @Override
        public int count() {
            return all.size();
        }

        @Override
        public String itemAt(int position) {
            return all.get(position);
        }

        private String match(String value) {
            if (value == null) return null;
            for (String candidate : all) {
                if (candidate.equalsIgnoreCase(value)) return candidate;
            }
            return null;
        }
    }
}
