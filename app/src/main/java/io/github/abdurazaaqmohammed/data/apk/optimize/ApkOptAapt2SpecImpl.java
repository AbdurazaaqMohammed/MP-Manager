package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2SpecPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptInitialProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileResolution;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecQueryPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecs;

/** Specs scanning via AAPT2 specs engine plus pure profile/filter matching rules. */
public final class ApkOptAapt2SpecImpl implements ApkOptAapt2SpecPort {
    private final ApkOptSpecQueryPort specQuery;

    public ApkOptAapt2SpecImpl(Context context, ApkOptSpecQueryPort specQuery) {
        this.specQuery = specQuery;
    }

    @Override
    public ApkOptSpecs scan(File apk) throws IOException {
        return specQuery.scanSpecs(apk);
    }

    @Override
    public String densityBucket(int dpi) {
        return specQuery.densityBucket(dpi);
    }

    @Override
    public List<String> split(String csv) {
        return specQuery.split(csv);
    }

    @Override
    public List<String> findMissingFilters(String densities, String configurations,
                                           List<String> abis, ApkOptSpecs specs) {
        List<String> missing = new ArrayList<>();
        if (specs != null) {
            missing.addAll(specs.missing(split(densities), specs.getDensities()));
            missing.addAll(specs.missing(split(configurations), specs.getLanguages()));
            missing.addAll(specs.missing(abis, specs.getAbis()));
        }
        return new ArrayList<>(new LinkedHashSet<>(missing));
    }

    @Override
    public ApkOptProfileResolution resolveProfile(ApkOptProfile profile, ApkOptSpecs specs) {
        if (profile == null || specs == null) {
            return new ApkOptProfileResolution(profile, new ArrayList<String>());
        }
        List<String> missing = new ArrayList<>();
        String density = profile.getDensities();
        String language = profile.getConfigurations();
        String abi = profile.getAbis();

        if (profile.isDeviceDefault()) {
            if (!density.isEmpty() && !specs.containsIgnoreCase(specs.getDensities(), density)) {
                missing.add(density);
                density = "";
            }
            if (!language.isEmpty()
                    && !specs.containsIgnoreCase(specs.getLanguages(), language)) {
                String base = baseLanguage(language);
                List<String> variants = new ArrayList<>();
                for (String candidate : specs.getLanguages()) {
                    if (baseLanguage(candidate).equalsIgnoreCase(base)) variants.add(candidate);
                }
                if (variants.isEmpty()) {
                    missing.add(language);
                    language = "";
                } else {
                    language = join(variants);
                }
            }
            if (!abi.isEmpty() && !specs.containsIgnoreCase(specs.getAbis(), abi)) {
                missing.add(abi);
                abi = "";
            }
        }

        density = filterValues(specs, specs.getDensities(), density, missing);
        language = filterValues(specs, specs.getLanguages(), language, missing);
        abi = filterValues(specs, specs.getAbis(), abi, missing);

        ApkOptProfile resolved = new ApkOptProfile(profile.getName(), density, language, abi,
                profile.getMinSdk(), profile.getTargetSdk(), profile.isDeviceDefault());
        return new ApkOptProfileResolution(resolved, new ArrayList<>(new LinkedHashSet<>(missing)));
    }

    private String filterValues(ApkOptSpecs specs, List<String> available, String csv,
                                List<String> missing) {
        List<String> kept = new ArrayList<>();
        for (String value : split(csv)) {
            if (specs.containsIgnoreCase(available, value)) kept.add(value);
            else missing.add(value);
        }
        return join(kept);
    }

    private static String baseLanguage(String qualifier) {
        if (qualifier.startsWith("b+")) {
            String[] parts = qualifier.split("\\+");
            return parts.length > 1 ? parts[1] : qualifier;
        }
        int dash = qualifier.indexOf("-r");
        return dash > 0 ? qualifier.substring(0, dash) : qualifier;
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(values.get(i));
        }
        return sb.toString();
    }

    @Override
    public ApkOptInitialProfile initialProfile(List<ApkOptProfile> profiles, int lastSelectedIndex,
                                               ApkOptProfile lastUsed,
                                               String lastUsedFallbackName) {
        List<ApkOptProfile> list = profiles == null ? new ArrayList<ApkOptProfile>() : profiles;
        int size = list.size();
        int selected = size == 0 ? 0 : Math.max(0, Math.min(lastSelectedIndex, size - 1));
        int lastMatch = -1;
        if (lastUsed != null) {
            for (int i = 0; i < size; i++) {
                if (list.get(i).sameValues(lastUsed)) {
                    lastMatch = i;
                    break;
                }
            }
        }
        if (lastMatch >= 0) {
            selected = lastMatch;
            ApkOptProfile p = list.get(selected);
            return new ApkOptInitialProfile(selected, p.getName(), p);
        }
        if (lastUsed != null) {
            String name = lastUsed.getName();
            if (name == null || name.isEmpty()) name = lastUsedFallbackName;
            return new ApkOptInitialProfile(selected, name, lastUsed);
        }
        if (size == 0) return new ApkOptInitialProfile(0, "", null);
        ApkOptProfile p = list.get(selected);
        return new ApkOptInitialProfile(selected, p.getName(), p);
    }
}
