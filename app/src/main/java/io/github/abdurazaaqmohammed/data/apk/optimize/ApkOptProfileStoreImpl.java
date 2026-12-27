package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfile;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProfileStore;

/** Profile persistence adapter wrapping the AAPT2 profile manager and profile values. */
public final class ApkOptProfileStoreImpl implements ApkOptProfileStore {
    private final Context context;
    private final Class<?> managerClass;
    private final Class<?> profileClass;
    private final Object manager;
    private final Constructor<?> profileCtor;

    public ApkOptProfileStoreImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        try {
            this.managerClass = ApkOptDataSupport.featureClass("Aapt2ProfileManager");
            this.profileClass = ApkOptDataSupport.featureClass("Aapt2Profile");
            Constructor<?> ctor = managerClass.getDeclaredConstructor(Context.class);
            ctor.setAccessible(true);
            this.manager = ctor.newInstance(this.context);
            this.profileCtor = profileClass.getDeclaredConstructor(
                    String.class, String.class, String.class, String.class, String.class,
                    String.class, boolean.class);
            this.profileCtor.setAccessible(true);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot initialize AAPT2 profile store", e);
        }
    }

    @Override
    public ApkOptProfile deviceProfile() {
        return toDomain(invokeManager("deviceProfile", new Class<?>[0]));
    }

    @Override
    public List<ApkOptProfile> getProfiles() {
        Object result = invokeManager("getProfiles", new Class<?>[0]);
        List<ApkOptProfile> out = new ArrayList<>();
        if (result instanceof List<?>) {
            for (Object item : (List<?>) result) {
                ApkOptProfile converted = toDomain(item);
                if (converted != null) out.add(converted);
            }
        }
        return out;
    }

    @Override
    public ApkOptProfile getProfile(int index) {
        return toDomain(invokeManager("getProfile", new Class<?>[]{int.class}, index));
    }

    @Override
    public void add(ApkOptProfile profile) {
        if (profile == null) return;
        invokeManager("add", new Class<?>[]{profileClass}, toLegacy(profile));
    }

    @Override
    public void update(int index, ApkOptProfile profile) {
        if (profile == null) return;
        invokeManager("update", new Class<?>[]{int.class, profileClass}, index, toLegacy(profile));
    }

    @Override
    public void delete(int index) {
        invokeManager("delete", new Class<?>[]{int.class}, index);
    }

    @Override
    public ApkOptProfile getLastUsed() {
        return toDomain(invokeManager("getLastUsed", new Class<?>[0]));
    }

    @Override
    public void setLastUsed(ApkOptProfile profile) {
        if (profile == null) return;
        invokeManager("setLastUsed", new Class<?>[]{profileClass}, toLegacy(profile));
    }

    @Override
    public int lastSelectedIndex() {
        Object result = invokeManager("lastSelectedIndex", new Class<?>[0]);
        return result instanceof Integer ? (Integer) result : 0;
    }

    @Override
    public void setLastSelectedIndex(int index) {
        invokeManager("setLastSelectedIndex", new Class<?>[]{int.class}, index);
    }

    @Override
    public String deviceLocaleQualifier() {
        try {
            Object result = ApkOptDataSupport.invokeStatic(managerClass, "localeQualifier",
                    new Class<?>[]{java.util.Locale.class}, java.util.Locale.getDefault());
            return result == null ? "" : String.valueOf(result);
        } catch (Exception e) {
            throw new IllegalStateException("localeQualifier failed", e);
        }
    }

    private Object invokeManager(String name, Class<?>[] types, Object... args) {
        try {
            java.lang.reflect.Method method = managerClass.getDeclaredMethod(name, types);
            method.setAccessible(true);
            return method.invoke(manager, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            throw new IllegalStateException("AAPT2 profile operation failed: " + name, cause);
        } catch (Exception e) {
            throw new IllegalStateException("AAPT2 profile operation failed: " + name, e);
        }
    }

    private Object toLegacy(ApkOptProfile profile) {
        try {
            return profileCtor.newInstance(profile.getName(), profile.getDensities(),
                    profile.getConfigurations(), profile.getAbis(), profile.getMinSdk(),
                    profile.getTargetSdk(), profile.isDeviceDefault());
        } catch (Exception e) {
            throw new IllegalStateException("Cannot convert AAPT2 profile", e);
        }
    }

    private ApkOptProfile toDomain(Object legacy) {
        if (legacy == null) return null;
        return new ApkOptProfile(
                strField(legacy, "getName"),
                strField(legacy, "getDensities"),
                strField(legacy, "getConfigurations"),
                strField(legacy, "getAbis"),
                strField(legacy, "getMinSdk"),
                strField(legacy, "getTargetSdk"),
                boolField(legacy, "isDeviceDefault"));
    }

    private static String strField(Object target, String getter) {
        try {
            java.lang.reflect.Method m = target.getClass().getDeclaredMethod(getter);
            m.setAccessible(true);
            Object value = m.invoke(target);
            return value == null ? "" : String.valueOf(value);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read profile field " + getter, e);
        }
    }

    private static boolean boolField(Object target, String getter) {
        try {
            java.lang.reflect.Method m = target.getClass().getDeclaredMethod(getter);
            m.setAccessible(true);
            return Boolean.TRUE.equals(m.invoke(target));
        } catch (Exception e) {
            throw new IllegalStateException("Cannot read profile flag " + getter, e);
        }
    }
}
