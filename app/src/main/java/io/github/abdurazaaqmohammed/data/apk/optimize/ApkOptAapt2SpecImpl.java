package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2SpecPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptInitialProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileResolution;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSpecs;

/** Specs scanning via AAPT2 specs engine plus pure profile/filter matching rules. */
public final class ApkOptAapt2SpecImpl implements ApkOptAapt2SpecPort {

    public ApkOptAapt2SpecImpl(Context context) {
    }

    @Override
    public ApkOptSpecs scan(File apk) throws IOException {
        try {
            Class<?> specsClass = ApkOptDataSupport.featureClass("Aapt2ApkSpecs");
            Object scanned = ApkOptDataSupport.invokeStatic(specsClass, "scan",
                    new Class<?>[]{File.class}, apk);
            Collection<String> densities = castStrings(
                    ApkOptDataSupport.getField(scanned, "densities"));
            Collection<String> languages = castStrings(
                    ApkOptDataSupport.getField(scanned, "languages"));
            Collection<String> abis = castStrings(
                    ApkOptDataSupport.getField(scanned, "abis"));
            return new ApkOptSpecs(densities, languages, abis);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Cannot scan APK specs", e);
        }
    }

    private static Collection<String> castStrings(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof Collection<?>) {
            for (Object item : (Collection<?>) value) {
                if (item instanceof String) result.add((String) item);
            }
        }
        return result;
    }

    @Override
    public String densityBucket(int dpi) {
        try {
            Class<?> specsClass = ApkOptDataSupport.featureClass("Aapt2ApkSpecs");
            return (String) ApkOptDataSupport.invokeStatic(specsClass, "densityBucket",
                    new Class<?>[]{int.class}, dpi);
        } catch (Exception e) {
            throw new IllegalStateException("densityBucket failed", e);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> split(String csv) {
        try {
            Class<?> specsClass = ApkOptDataSupport.featureClass("Aapt2ApkSpecs");
            Object result = ApkOptDataSupport.invokeStatic(specsClass, "split",
                    new Class<?>[]{String.class}, csv);
            return new ArrayList<>((List<String>) result);
        } catch (Exception e) {
            throw new IllegalStateException("split failed", e);
        }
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
