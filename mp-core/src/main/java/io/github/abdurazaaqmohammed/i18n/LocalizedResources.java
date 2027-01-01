package io.github.abdurazaaqmohammed.i18n;

import android.content.res.AssetFileDescriptor;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.content.res.XmlResourceParser;
import android.content.res.loader.ResourcesLoader;
import android.graphics.Movie;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.TypedValue;

import androidx.annotation.RequiresApi;

import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import io.github.abdurazaaqmohammed.util.misc.CorePortsHolder;

/**
 * Resources wrapper that serves translated strings from the active language
 * pack and delegates every other lookup to the base resources.
 */
public class LocalizedResources extends Resources {

    private static final String NO_KEY = "";

    private final Resources base;
    private final ConcurrentHashMap<Integer, String> keyCache = new ConcurrentHashMap<>();

    @SuppressWarnings("deprecation")
    public LocalizedResources(Resources base) {
        super(base.getAssets(), base.getDisplayMetrics(), base.getConfiguration());
        this.base = base;
    }

    public Resources getBase() {
        return base;
    }

    private String keyFor(int id, String expectedType) {
        String cached = keyCache.get(id);
        if (cached == null) {
            String key = NO_KEY;
            try {
                String pkg = appPackage();
                if (pkg != null && pkg.equals(base.getResourcePackageName(id))
                        && expectedType.equals(base.getResourceTypeName(id))) {
                    key = base.getResourceEntryName(id);
                }
            } catch (NotFoundException ignored) {
            }
            keyCache.put(id, key);
            cached = key;
        }
        return NO_KEY.equals(cached) ? null : cached;
    }

    private static String appPackage() {
        return CorePortsHolder.applicationId();
    }

    private static Locale formatLocale() {
        Locale locale = LanguagePacks.activeLocale();
        return locale == null ? Locale.getDefault() : locale;
    }

    private static String format(String pattern, Object... args) {
        try {
            return String.format(formatLocale(), pattern, args);
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public String getString(int id) throws NotFoundException {
        String key = keyFor(id, "string");
        if (key != null) {
            String translated = LanguagePacks.translateString(key);
            if (translated != null) return translated;
        }
        return base.getString(id);
    }

    @Override
    public String getString(int id, Object... formatArgs) throws NotFoundException {
        String key = keyFor(id, "string");
        if (key != null) {
            String translated = LanguagePacks.translateString(key);
            if (translated != null) {
                String formatted = format(translated, formatArgs);
                if (formatted != null) return formatted;
            }
        }
        return base.getString(id, formatArgs);
    }

    @Override
    public CharSequence getText(int id) throws NotFoundException {
        String key = keyFor(id, "string");
        if (key != null) {
            String translated = LanguagePacks.translateString(key);
            if (translated != null) return translated;
        }
        return base.getText(id);
    }

    @Override
    public CharSequence getText(int id, CharSequence def) {
        String key = keyFor(id, "string");
        if (key != null) {
            String translated = LanguagePacks.translateString(key);
            if (translated != null) return translated;
        }
        return base.getText(id, def);
    }

    @Override
    public String getQuantityString(int id, int quantity) throws NotFoundException {
        String key = keyFor(id, "plurals");
        if (key != null) {
            String translated = LanguagePacks.translatePlural(key, quantity);
            if (translated != null) return translated;
        }
        return base.getQuantityString(id, quantity);
    }

    @Override
    public String getQuantityString(int id, int quantity, Object... formatArgs)
            throws NotFoundException {
        String key = keyFor(id, "plurals");
        if (key != null) {
            String translated = LanguagePacks.translatePlural(key, quantity);
            if (translated != null) {
                String formatted = format(translated, formatArgs);
                if (formatted != null) return formatted;
            }
        }
        return base.getQuantityString(id, quantity, formatArgs);
    }

    @Override
    public CharSequence getQuantityText(int id, int quantity) throws NotFoundException {
        String key = keyFor(id, "plurals");
        if (key != null) {
            String translated = LanguagePacks.translatePlural(key, quantity);
            if (translated != null) return translated;
        }
        return base.getQuantityText(id, quantity);
    }

    @Override
    public String[] getStringArray(int id) throws NotFoundException {
        String key = keyFor(id, "array");
        if (key != null) {
            List<String> translated = LanguagePacks.translateArray(key);
            if (translated != null) return translated.toArray(new String[0]);
        }
        return base.getStringArray(id);
    }

    @Override
    public CharSequence[] getTextArray(int id) throws NotFoundException {
        String key = keyFor(id, "array");
        if (key != null) {
            List<String> translated = LanguagePacks.translateArray(key);
            if (translated != null) return translated.toArray(new CharSequence[0]);
        }
        return base.getTextArray(id);
    }

    @Override
    public int[] getIntArray(int id) throws NotFoundException {
        return base.getIntArray(id);
    }

    @Override
    public String getResourceEntryName(int resid) throws NotFoundException {
        return base.getResourceEntryName(resid);
    }

    @Override
    public String getResourceName(int resid) throws NotFoundException {
        return base.getResourceName(resid);
    }

    @Override
    public String getResourcePackageName(int resid) throws NotFoundException {
        return base.getResourcePackageName(resid);
    }

    @Override
    public String getResourceTypeName(int resid) throws NotFoundException {
        return base.getResourceTypeName(resid);
    }

    @Override
    public int getIdentifier(String name, String defType, String defPackage) {
        return base.getIdentifier(name, defType, defPackage);
    }

    @Override
    public Configuration getConfiguration() {
        return base.getConfiguration();
    }

    @Override
    public DisplayMetrics getDisplayMetrics() {
        return base.getDisplayMetrics();
    }

    @Override
    public boolean getBoolean(int id) throws NotFoundException {
        return base.getBoolean(id);
    }

    @Override
    public int getInteger(int id) throws NotFoundException {
        return base.getInteger(id);
    }

    @Override
    public float getFloat(int id) {
        return base.getFloat(id);
    }

    @Override
    public int getColor(int id) throws NotFoundException {
        return base.getColor(id);
    }

    @Override
    public int getColor(int id, Theme theme) throws NotFoundException {
        return base.getColor(id, theme);
    }

    @Override
    public ColorStateList getColorStateList(int id) throws NotFoundException {
        return base.getColorStateList(id);
    }

    @Override
    public ColorStateList getColorStateList(int id, Theme theme) throws NotFoundException {
        return base.getColorStateList(id, theme);
    }

    @Override
    public float getDimension(int id) throws NotFoundException {
        return base.getDimension(id);
    }

    @Override
    public int getDimensionPixelOffset(int id) throws NotFoundException {
        return base.getDimensionPixelOffset(id);
    }

    @Override
    public int getDimensionPixelSize(int id) throws NotFoundException {
        return base.getDimensionPixelSize(id);
    }

    @Override
    public float getFraction(int id, int baseWidth, int baseHeight) {
        return base.getFraction(id, baseWidth, baseHeight);
    }

    @Override
    public Drawable getDrawable(int id) throws NotFoundException {
        return base.getDrawable(id);
    }

    @Override
    public Drawable getDrawable(int id, Theme theme) throws NotFoundException {
        return base.getDrawable(id, theme);
    }

    @Override
    public Drawable getDrawableForDensity(int id, int density) throws NotFoundException {
        return base.getDrawableForDensity(id, density);
    }

    @Override
    public Drawable getDrawableForDensity(int id, int density, Theme theme) {
        return base.getDrawableForDensity(id, density, theme);
    }

    @Override
    public Typeface getFont(int id) throws NotFoundException {
        return base.getFont(id);
    }

    @Override
    public XmlResourceParser getLayout(int id) throws NotFoundException {
        return base.getLayout(id);
    }

    @Override
    public XmlResourceParser getAnimation(int id) throws NotFoundException {
        return base.getAnimation(id);
    }

    @Override
    public XmlResourceParser getXml(int id) throws NotFoundException {
        return base.getXml(id);
    }

    @Override
    public Movie getMovie(int id) throws NotFoundException {
        return base.getMovie(id);
    }

    @Override
    public void getValue(int id, TypedValue outValue, boolean resolveRefs)
            throws NotFoundException {
        base.getValue(id, outValue, resolveRefs);
    }

    @Override
    public void getValue(String name, TypedValue outValue, boolean resolveRefs)
            throws NotFoundException {
        base.getValue(name, outValue, resolveRefs);
    }

    @Override
    public void getValueForDensity(int id, int density, TypedValue outValue, boolean resolveRefs)
            throws NotFoundException {
        base.getValueForDensity(id, density, outValue, resolveRefs);
    }

    @Override
    public TypedArray obtainAttributes(AttributeSet set, int[] attrs) {
        return base.obtainAttributes(set, attrs);
    }

    @Override
    public TypedArray obtainTypedArray(int id) throws NotFoundException {
        return base.obtainTypedArray(id);
    }

    @Override
    public InputStream openRawResource(int id) throws NotFoundException {
        return base.openRawResource(id);
    }

    @Override
    public InputStream openRawResource(int id, TypedValue value) throws NotFoundException {
        return base.openRawResource(id, value);
    }

    @Override
    public AssetFileDescriptor openRawResourceFd(int id) throws NotFoundException {
        return base.openRawResourceFd(id);
    }

    @Override
    public void parseBundleExtra(String tagName, AttributeSet attrs, Bundle outBundle)
            throws XmlPullParserException {
        base.parseBundleExtra(tagName, attrs, outBundle);
    }

    @Override
    public void parseBundleExtras(XmlResourceParser parser, Bundle outBundle)
            throws XmlPullParserException, IOException {
        base.parseBundleExtras(parser, outBundle);
    }

    @Override
    public void updateConfiguration(Configuration config, DisplayMetrics metrics) {
        // The base resources own configuration updates.
    }

    @Override
    @RequiresApi(Build.VERSION_CODES.R)
    public void addLoaders(ResourcesLoader... loaders) {
        base.addLoaders(loaders);
    }

    @Override
    @RequiresApi(Build.VERSION_CODES.R)
    public void removeLoaders(ResourcesLoader... loaders) {
        base.removeLoaders(loaders);
    }
}
