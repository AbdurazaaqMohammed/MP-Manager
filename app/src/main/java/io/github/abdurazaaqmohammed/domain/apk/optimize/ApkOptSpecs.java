package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** Immutable value object describing the density, language and ABI specs found in an APK. */
public final class ApkOptSpecs {
    private final List<String> densities;
    private final List<String> languages;
    private final List<String> abis;

    public ApkOptSpecs(Collection<String> densities, Collection<String> languages,
                       Collection<String> abis) {
        this.densities = immutableCopy(densities);
        this.languages = immutableCopy(languages);
        this.abis = immutableCopy(abis);
    }

    private static List<String> immutableCopy(Collection<String> values) {
        List<String> copy = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value != null) copy.add(value);
            }
        }
        return Collections.unmodifiableList(copy);
    }

    public List<String> getDensities() {
        return densities;
    }

    public List<String> getLanguages() {
        return languages;
    }

    public List<String> getAbis() {
        return abis;
    }

    public boolean isEmpty() {
        return densities.isEmpty() && languages.isEmpty() && abis.isEmpty();
    }

    public boolean containsIgnoreCase(List<String> values, String candidate) {
        if (values == null || candidate == null) return false;
        for (String value : values) {
            if (value != null && value.equalsIgnoreCase(candidate)) return true;
        }
        return false;
    }

    /** Values in {@code selected} that do not exist in {@code available} (case-insensitive). */
    public List<String> missing(List<String> selected, List<String> available) {
        List<String> result = new ArrayList<>();
        if (selected == null) return result;
        for (String value : selected) {
            if (value == null || value.isEmpty() || containsIgnoreCase(available, value)) continue;
            result.add(value);
        }
        return result;
    }
}
